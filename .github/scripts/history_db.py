#!/usr/bin/env python3
"""Helpers of the upgrade smoke test (see upgrade-test.sh).

  history_db.py previous-release <releases.json> <current-tag> [from-tag]
      Prints "<tag> <download-url>" of the release to upgrade from (its gms APK).
  history_db.py seed <database>
      Puts three History entries into the database of the OLD app and prints "OLD_VERSION=<user_version>".
  history_db.py check <database> <expected-version> <expected-rows>
      Fails (exit 1) when the upgraded database lost the entries or is not at the expected version.

Only the standard library is used.
"""
import json
import os
import sqlite3
import sys

# The entries of the old app's History. Only the columns that exist in the old table are written, so the same
# seed works for every release; enums are stored by name (see the Room converters).
SEEDS = [
    {
        "id": "seed-video",
        "title": "Η Ελλάδα από ψηλά (video)",
        "summary": "Η περίληψη του βίντεο.",
        "author": "José",
        "createdOn": 1700000000000,
        "length": "MEDIUM",
        "type": "VIDEO",
        "subtype": "YOUTUBE",
        "sourceLink": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        "lengthResults": json.dumps(
            {"MEDIUM": {"length": "MEDIUM", "summary": "Η περίληψη του βίντεο.", "createdOn": 1700000000000}},
            ensure_ascii=False,
        ),
        "pinned": 1,
        "pinnedAt": 1700000001000,
        "variantKeys": " default ",
    },
    {
        "id": "seed-article",
        "title": "An article about café culture",
        "summary": "A short summary of the article.",
        "author": "Someone",
        "createdOn": 1700000100000,
        "length": "SHORT",
        "type": "ARTICLE",
        "sourceLink": "https://example.com/articles/cafe-culture",
        "variantKeys": " default ",
    },
    {
        "id": "seed-text",
        "title": "Pasted text",
        "summary": "A summary of pasted text.",
        "author": "",
        "createdOn": 1700000200000,
        "length": "LONG",
        "type": "TEXT",
        "sourceText": "Some text that was pasted into the app.",
        "variantKeys": " default ",
    },
]


def fail(message):
    print(f"::error::{message}")
    sys.exit(1)


def previous_release(releases_file, current_tag, from_tag=None):
    with open(releases_file, encoding="utf-8") as handle:
        releases = json.load(handle)
    for release in releases:
        tag = release.get("tag_name", "")
        if release.get("draft") or release.get("prerelease"):
            continue
        if from_tag:
            if tag != from_tag:
                continue
        elif tag == current_tag:
            continue
        for asset in release.get("assets", []):
            name = asset.get("name", "")
            if "-gms-" in name and name.endswith(".apk"):
                print(tag, asset["browser_download_url"])
                return
        if from_tag:
            fail(f"The release {tag} has no gms APK")
    if from_tag:
        fail(f"The release {from_tag} was not found")
    # Nothing to upgrade from: the caller skips the upgrade test.
    sys.exit(3)


def seed(database):
    connection = sqlite3.connect(database)
    old_version = connection.execute("PRAGMA user_version").fetchone()[0]
    # table_info rows: (cid, name, type, notnull, default, pk)
    columns = {row[1]: row for row in connection.execute("PRAGMA table_info(history)")}
    if not columns:
        fail("The old database has no history table")
    for entry in SEEDS:
        values = {name: value for name, value in entry.items() if name in columns}
        for name, (_, _, kind, notnull, default, primary_key) in columns.items():
            if name not in values and notnull and default is None and not primary_key:
                values[name] = 0 if "INT" in (kind or "").upper() else ""
        names = ", ".join(f'"{name}"' for name in values)
        marks = ", ".join("?" for _ in values)
        connection.execute(f"INSERT INTO history ({names}) VALUES ({marks})", list(values.values()))
    connection.commit()
    # Everything into the one file: only the database file is pushed back to the phone.
    connection.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    count = connection.execute("SELECT COUNT(*) FROM history").fetchone()[0]
    connection.close()
    for suffix in ("-wal", "-shm"):
        if os.path.exists(database + suffix):
            os.remove(database + suffix)
    print(f"Seeded the old database (version {old_version}); it holds {count} entries.")
    print(f"OLD_VERSION={old_version}")


def check(database, expected_version, expected_rows):
    connection = sqlite3.connect(database)
    version = connection.execute("PRAGMA user_version").fetchone()[0]
    if version != expected_version:
        fail(f"The database is at version {version}, expected {expected_version}: the upgrade did not run")
    result = connection.execute("PRAGMA integrity_check").fetchone()[0]
    if result != "ok":
        fail(f"The database is damaged after the upgrade: {result}")
    rows = dict(connection.execute("SELECT id, title FROM history"))
    for entry in SEEDS:
        if entry["id"] not in rows:
            fail(f"The entry {entry['id']} is gone after the upgrade")
        if rows[entry["id"]] != entry["title"]:
            fail(f"The title of {entry['id']} changed: {rows[entry['id']]!r}")
    if len(rows) != expected_rows:
        fail(f"{len(rows)} entries after the upgrade, expected {expected_rows}")
    columns = {row[1] for row in connection.execute("PRAGMA table_info(history)")}
    # 0.4.0 (database version 5) added the search column; add a line here for each later column.
    if expected_version >= 5 and "searchText" not in columns:
        fail("The column searchText is missing after the upgrade")
    connection.close()
    print(f"The upgraded database is at version {version}, intact, with {len(rows)} entries.")


if __name__ == "__main__":
    command = sys.argv[1] if len(sys.argv) > 1 else ""
    if command == "previous-release":
        previous_release(sys.argv[2], sys.argv[3], sys.argv[4] if len(sys.argv) > 4 and sys.argv[4] else None)
    elif command == "seed":
        seed(sys.argv[2])
    elif command == "check":
        check(sys.argv[2], int(sys.argv[3]), int(sys.argv[4]))
    else:
        print(__doc__)
        sys.exit(2)
