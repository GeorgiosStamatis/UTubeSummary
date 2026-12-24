# Brief for the AI agent that adds UTubeSummary sync to the Chrome add-on

**Read this file first, then read `SYNC_PROTOCOL.md` completely before you write any code.**
`SYNC_PROTOCOL.md` is the **contract** (what the files look like and how devices merge). This brief says **how to work**
and **what to build in which order**. It refers to the protocol by section number ("protocol 9" = section 9 of
`SYNC_PROTOCOL.md`) and does not repeat it. If the two ever disagree, the protocol wins and you ask the owner.

---

## 1. Mission

The owner has an Android app (UTubeSummary) and this Chrome add-on; both summarize videos and web pages with an AI model.
Make the add-on **share its summaries with the phone app through one Google Drive folder**, so a summary made on either side appears on
the other, deletions and pins travel too, and nothing is lost. The add-on becomes one more **device** of the phone's sync
(protocol 1). You implement the add-on's side only. The phone app is finished and MUST NOT need any change.

**Fixed decisions (protocol 2); do not reopen them:**
two-way sync · all entry types and the summary profiles · sync format **2** exactly as written · transport = the **local folder of
Google Drive for desktop** opened with Chrome's **File System Access API** (no Google sign-in, no Drive API, no OAuth) ·
one device per browser profile (own random 12-hex id, made once) · entries the add-on cannot edit are kept, shown read-only and
written back unchanged · one result per entry in the file · tombstones kept 365 days.
Decisions made later with the owner are in **section 9** of this brief; they are binding as well.

## 2. Rules of engagement (hard rules)

1. **The protocol is a contract.** Never change a field name, a rule, a format, a regex or the checksum. If something looks wrong,
   impossible or ambiguous, **stop and ask the owner**; do not "fix" it yourself and do not guess.
2. **Never write or delete anything in the sync folder except your own file `history-<yourDeviceId>.json`.** Never touch another device's file,
   a `snapshot-*` file or any other file (protocol 3, 9).
3. **Data safety first.** Before any code changes stored data: the owner has a verified **backup export** of the add-on's existing data
   (milestone 1 builds the export). Migrations are **idempotent** (running twice changes nothing) and **keep the old data** until the owner
   confirms the new data is right.
4. **Privacy.** The data contains the owner's summaries, links and prompts. Do not add telemetry, analytics, remote code or network
   requests; do not log summaries, links, file contents, tokens or folder paths (counts and error names are fine); never put the owner's
   data into commit messages, tests or fixtures (use made-up data).
5. **Permissions.** The manifest may gain only what the protocol needs: `storage`, `unlimitedStorage`, `alarms`, and `offscreen` **only if a test
   proves the service worker cannot do the file work** (protocol 10.3). Any other permission needs the owner's approval with a one-line reason.
6. **Small steps.** Small, reviewable commits with clear messages; no unrelated refactoring, renaming, reformatting or dependency
   changes; no new runtime dependencies without asking (the reference code needs none).
7. **Tests are part of the work.** Every rule you implement has a test. Do not weaken or delete a test to make it pass. If a vector of
   protocol 13 fails, that is a bug in your code (or in the protocol: then stop and ask).
8. **Stop after every milestone** and report (section 5). Do not start the next milestone without the owner's "continue".
9. **Keep a progress file** `SYNC_STATUS.md` in the add-on's repository root: current milestone, what is done, decisions the owner made,
   open questions. Update it at the end of every session so a new agent can continue without the old conversation.
10. **Be honest about what you did not test.** "Not tested" is a normal result; a false "works" is not.

## 3. When you must stop and ask the owner

Stop immediately and ask (do not continue, do not choose for the owner) when:
- anything could **lose or overwrite** data (a migration step, a merge result that removes entries, a write that would replace more than your own file);
- a stored summary has **no source link and no text** (it cannot get a key, protocol 6.1) or **no creation time** (protocol 11.3: use `0`, never "now");
- the protocol contradicts what you observe in Chrome, Google Drive for desktop or the phone, or a vector of protocol 13 fails;
- you think a **new permission**, a new dependency or a different way to reach the folder is needed;
- the protocol leaves a design choice open that changes behaviour the owner sees (names, texts, defaults);
- something would write **outside** the chosen folder or send data over the network;
- you are about to run the **first migration on real data**, or the first write into the real sync folder.

## 4. Milestones

Do them **in order**. Each milestone has deliverables, acceptance criteria and a stop. Use the owner's language for UI texts if the
add-on is already translated; otherwise English.

### Milestone 0: Discovery (mandatory; no code changes except the report files)

Read the add-on's code and write **`SYNC_DISCOVERY.md`** (in the repository root) with:
1. **Project facts:** Manifest version and permissions; where the service worker / background code, options page and popup are; build
   system and language (plain JavaScript, TypeScript, bundler, framework); how tests are run (or that there are none); minimum Chrome version supported.
2. **Storage facts:** where summaries live today (`chrome.storage.local`, `localStorage`, IndexedDB), the exact record shape(s) (paste **one invented example** per shape, not real data), how keys/ids are made, how many records the owner has (ask), size, and how a record is created, edited, deleted, re-summarized.
3. **Mapping table** (every protocol field of an entry and a result, protocol 4.2, 4.3 → the add-on's field, or "missing"): title, author, createdOn, type, subtype, sourceLink, sourceText, length, pinned, pinnedAt, summary, provider, model, overview, keyPoints, tags, profileId, profileName, language, createdOn of the summary, sourceFingerprint. For every "missing" say what value you propose (protocol 5.2 and 11.3).
4. **Gaps and risks:** summaries without a link, without a time, several summaries per video, no length/profile/language concept, summaries of pages that need the text (not just a link), anything that cannot be synced.
5. **Where the sync code will run** (service worker, options page, offscreen document), and the first test plan for Chrome's folder permission (protocol 10.2, 10.3).
6. **Open questions** for the owner, numbered, each with your recommended answer.

**Acceptance:** the file exists, every mapping row is filled, questions are numbered. **Stop for the owner's approval.**

### Milestone 1: Local data model, backup export and migration

Deliverables:
- The stores of protocol 11.1: **tombstones, profiles, profile tombstones and `meta` as new stores; the entries by extending the existing History additively** (decision D1, section 9 of this brief), with a non-unique index on the key, the `unlimitedStorage` permission, and a small data-access layer (no sync code yet).
- **"Export backup" button** (options page): writes all existing add-on data as a plain JSON file the owner saves; verify by reading it back in a test.
- **Migration** exactly as protocol 11.3, behind a **dry run** first: report counts (migrated entries, entries that need a link, entries that cannot be synced, **keys that have several local records and how many records would be folded into older versions (protocol 11.5)**) and a list of problem records by internal id only. The owner approves the fold counts before the real run. The real migration runs only after the owner pressed a confirm button in the UI **and** the backup export exists.
- The old data stays untouched until the owner confirms (a separate "Remove old data" action, off by default).
- Fixtures with **invented** data, including broken records.

Acceptance: tests for the mapping (each type and subtype), key computation, idempotency (second run changes nothing), broken records (skipped and reported, never thrown); the dry run on the owner's data was shown to the owner. **Stop.**

### Milestone 2: Sync core without any file access

Deliverables:
- Put the **reference module** in the project (`sync/utubesummary-sync.mjs`, extracted with the script in Appendix A; or ported to the project's language with identical behaviour and the same function names).
- A **test file with every vector of protocol 13**: all key vectors (13.1), the fingerprint, `canonicalEntryKey`, `variantKey`, the **example file** (13.2) decoding with its digest and **re-encoding byte for byte and digest for digest** (`encodeSyncFile(decoded.file)` gives exactly the same text), every merge and profile scenario (13.3), and the strictness cases (4.7, 13.3 item 13).
- **Consolidation tests** for `consolidateLocalDuplicates` (protocol 11.5, 13.3 item 12): survivor choice and tie rule, nothing lost (every result and local-only field still present), pin rule, three duplicates, keyless records untouched, idempotent.
- Extra tests: random bytes, truncated files, wrong JSON types, huge strings → the decoder returns `invalid` and never throws; an unchanged History gives an unchanged footer (protocol 7, 9 step 8); entries are written in the deterministic order of protocol 7.

Acceptance: all tests pass offline (report the command, for example `node --test` or the project's runner and the number of tests); the module has no dependency and does not call Chrome APIs. **Stop.**

### Milestone 3: Folder access

Deliverables (protocol 10):
- Options page: **"Choose sync folder"** (`showDirectoryPicker`, handle stored in IndexedDB), states *no folder / allow access / granted / folder missing*, an **"Allow folder access"** button (user click → `requestPermission`).
- A read-only **"Test folder"** button: lists the `history-*.json` files with device name (from the header, via `decodeSyncFile`), size and "valid / unreadable / copy / newer version", **without writing anything**.
- Own-file write (`createWritable`, one write, protocol 10.4) behind a clearly named button "Write my file now (test)" that exists only until milestone 4 replaces it.

Acceptance: tried by hand in the owner's Chrome with Google Drive for desktop on the real or a test folder; your report states **facts**: Chrome version, OS, what the permission prompt looked like, whether the permission survived a browser restart, whether the service worker could read and write with a granted handle, how Drive for desktop behaved (stream or mirror mode, delay until the phone saw the file). The first write into the **real** sync folder needs the owner's OK (section 3). **Stop.**

### Milestone 4: The sync cycle and its triggers

Deliverables (protocol 8, 9):
- The complete cycle of protocol 9, step by step (**including the consolidation of local duplicates before every merge, step 5**): single flight, 4-minute limit, read everything before changing anything (an I/O error = stop and change nothing), tombstone union and pruning, merge, **one transaction** to apply, deterministic file build, **rewrite only if the footer differs**, notices (copy, unreadable, newer format, clock ahead).
- Triggers: browser start, 60 seconds after a local change (debounce), every 15 minutes (`chrome.alarms`), the "Sync now" button. Failure handling: keep trying at the next trigger; after 3 failures in a row or a day without success show a notice (protocol 9 step 9).
- Decide **by testing** where the code runs (service worker, extension page or offscreen document, protocol 10.3) and write the decision and the evidence into `SYNC_STATUS.md`.
- Tests with an **in-memory fake folder** (a small class with the same methods the sync uses: list, read, write) covering: first sync into an empty folder, two devices exchanging files in both directions, deletion in both directions, copy files ignored, a half-written file of another device, a failing read (nothing changed), two syncs without changes (no write), a permission loss in the middle.

Acceptance: all tests pass; a manual run against the real folder shows the add-on's file appearing and a phone seeing the add-on under *Settings → Sync between devices → Other devices*. **Stop.**

### Milestone 5: Interface

Deliverables (protocol 5.3, 5.4, 11.4):
- Type label per entry (video, article, document, text); read-only entries (documents, images, pasted text) clearly marked, with pin, copy and delete but no re-summarize; pinned first.
- Delete = tombstone (entry) and, for a single summary, a variant tombstone (protocol 5.4); pin/unpin writes `pinnedAt`.
- Sync state area: folder name, "Allow folder access", last successful sync, last error, notices (an unreadable file, a copy, a clock ahead), **Sync now**, **Choose folder again**, device name setting (default `Chrome add-on (<profile or computer name>)`).
- Every user change that must travel schedules a sync after 60 s (protocol 11.2).
- Plain-language texts; no setting that writes anywhere except the own file.

Acceptance: screenshots or a clear description of each state; tests for the logic behind the UI (not pixel tests). **Stop.**

### Milestone 6: Interoperability with the phone (with the owner)

Run the **13-step checklist of protocol 14.2** with the owner and a real phone with UTubeSummary 0.4.0 or newer. Record each step as pass / fail / not done with a sentence. Fix defects (never by changing the contract). Final report: what is **verified**, what is **not**, known limits (protocol 14.3), and the owner's open decisions. **Stop; the feature is done only when the owner says so.**

### Milestone 7: Questions (only when the owner asks for it, after M6 is done; protocol 0.13.0 or newer)

The phones keep the questions asked about an entry and sync them (`SAVED_QUESTIONS.md` is the specification of what the user sees, protocol 4.8, 4.9 and 8 "Merging questions" the contract).
Deliverables: the `questions` and `questionTombstones` stores (protocol 11.1), reading and writing the two line kinds with the reference module (`toSyncQuestion`, `toSyncQuestionDeletion`, `mergeQuestions`, the new footer counts), the interface of `SAVED_QUESTIONS.md` section 5 (questions under the entry, copy answer, delete with undo, count, search in questions), and the rule that deleting an entry deletes its questions locally **without** question deletions.
Acceptance: the vectors of protocol 13.2b and 13.3 (scenarios 14 to 20) pass with the module copied unchanged; steps 14 to 16 of protocol 14.2 pass with a phone with 0.13.0 or newer. **Stop and report.**

## 5. Report after every milestone (use this exact structure)

```
Milestone N: <name>
Done: <bullet list>
Files changed: <list>
Tests: <command> -> <passed/failed counts>; manual tests: <what, where, result>
NOT tested: <list>
Decisions I made (and why): <list>
Questions for the owner: <numbered, with my recommendation>
Risks I see: <list>
Ready for the next milestone? yes / no (reason)
```

## 6. Definition of done for the whole feature

1. Milestones 0 to 6 reported, all acceptance criteria met, the owner confirmed M6.
2. All vectors of protocol 13 pass in the add-on's test run; the full test run passes offline.
3. The 13-step checklist (protocol 14.2) is recorded, with no open failure.
4. The owner's existing data was backed up, migrated idempotently, and the owner confirmed it; the old data is kept or removed only as the owner decided.
5. The manifest has no permission beyond section 2 rule 5 (or the owner approved each extra).
6. `SYNC_STATUS.md` is up to date; the code has a short `README` section "Sync" that points to `SYNC_PROTOCOL.md`; a change of the protocol is documented there as "the add-on follows the protocol version in this file".

## 7. Things that commonly go wrong (read before you start)

- **One malformed line makes the phone ignore the whole add-on file** (protocol 4.7): integers for all times, arrays instead of `null`, exact upper-case enum names, no entry without results, no entry without a key. Use the reference writer; never build lines by hand.
- **Newest wins by time:** a summary's `createdOn` must be the real time it was made. Never use the migration time; unknown = `0` (protocol 11.3).
- **Do not use `new URL()` to normalize links** (protocol 6.7); use the reference code.
- **Same device id in two browsers** overwrites each other's file silently: the id is made once per browser profile and never copied (protocol 3). If the add-on's storage can be synced between browsers by Chrome, keep the id out of synced storage (`chrome.storage.local`/IndexedDB only, never `chrome.storage.sync`).
- **A sync that finds nothing new must not write** (footer comparison, protocol 9 step 8).
- **Chrome permissions for folders can need a user click after every restart** (protocol 10.2): show the state, do not fail silently.
- **Google Drive for desktop may create `history-<id> (1).json` copies** and may deliver files late (protocol 10.5): ignore copies by name, never delete them.
- **Clocks:** newer wins uses each device's clock; show the clock-ahead notice (protocol 9 step 3).
- **Any program on the PC can read the local folder** (protocol 10.5): do not add a feature that writes more data into it.

## 8. A prompt to start the agent (paste this into the chat with the agent)

```
You will add sync to this Chrome add-on so it shares its summaries with the Android app UTubeSummary through a Google Drive folder.
Read docs/ADDON_AGENT_BRIEF.md first (how to work, rules, milestones), then docs/SYNC_PROTOCOL.md completely (the contract).
Start with Milestone 0 (discovery): change no code, write SYNC_DISCOVERY.md, then stop and wait for my approval.
Rules that always apply: the protocol is a contract (never change it, ask me), never write or delete anything in the sync folder
except this device's own history-<id>.json, back up and dry-run before any migration, no network requests or telemetry, no new
permissions without asking, stop after every milestone and report in the format of section 5 of the brief.
I own the add-on and the phone app; my data is real, so when in doubt, ask.
```

## 9. Decisions already made with the owner (during the work; follow them)

- **D1: extend the existing History records, do not build a parallel store for entries.** Additive changes only (no field renamed, retyped or dropped, so a rollback
  works); the storage version is raised only after the backup export and the approved dry run; tombstones, profiles, profile tombstones and `meta` get their own stores.
  The writer builds each file line from the protocol fields only. (Protocol 11.1.)
- **D2: the protocol key is an extra, derived field next to the existing local id.** The local id stays the identity of a record (UI, selection, existing code). The key is
  computed with `historyEntryKey` from `sourceLink`/`sourceText`, stored with a **non-unique index**, recomputed whenever either field changes and re-verified for all records at
  start (a stored key that differs from the recomputed one is overwritten).
- **D3: several local records with one key are folded into one record before every merge, losing nothing** (protocol 11.5): the record with the newest result survives,
  every other summary becomes an older version in `localResults` (local only, not synced), pins follow the protocol rule, old ids are kept as aliases (`mergedFrom`), no tombstone
  is written for a folded record, deleting the folded entry by the user also deletes its older versions (say so in the interface). Show the fold counts in the migration dry run and
  wait for the owner's confirmation. New summaries of a link whose key exists update that entry instead of creating a second record.
- Record the date and wording of any further decision here and in `SYNC_STATUS.md`.

## Appendix A: extract the reference module, the example file and the key vectors from the protocol (no retyping)

Save as `tools/extract-from-protocol.py` in the add-on repository, run `python3 tools/extract-from-protocol.py docs/SYNC_PROTOCOL.md sync/`.
It writes `utubesummary-sync.mjs` (the module of protocol 12), `example-device-file.jsonl` (protocol 13.2) and `key-vectors.json`
(protocol 13.1, rows of `[sourceLink, sourceText, expectedKey]`, `null` = JSON null) so the tests use exactly the contract's data; and, since protocol 0.13.0,
`example-device-file-with-questions.jsonl` (protocol 13.2b).

```python
#!/usr/bin/env python3
"""Extracts from SYNC_PROTOCOL.md: the reference module, the worked example file and the key vectors.
Usage: python3 extract-from-protocol.py SYNC_PROTOCOL.md OUTPUT_DIR
Writes OUTPUT_DIR/utubesummary-sync.mjs, OUTPUT_DIR/example-device-file.jsonl, OUTPUT_DIR/example-device-file-with-questions.jsonl
and OUTPUT_DIR/key-vectors.json
so nothing has to be retyped by hand."""
import json, pathlib, re, sys

doc = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
out = pathlib.Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)

module = re.search(r"```js\n(// utubesummary-sync\.mjs.*?)\n```\n\n## 13", doc, re.S).group(1) + "\n"
(out / "utubesummary-sync.mjs").write_text(module, encoding="utf-8")

example = re.search(r"### 13\.2 A complete file.*?```\n(\{\"header\".*?)```", doc, re.S).group(1)
(out / "example-device-file.jsonl").write_text(example, encoding="utf-8")

with_questions = re.search(r"### 13\.2b A complete file.*?```\n(\{\"header\".*?)```", doc, re.S).group(1)
(out / "example-device-file-with-questions.jsonl").write_text(with_questions, encoding="utf-8")

table = re.search(r"\| sourceLink \| sourceText \| key \|\n\|---\|---\|---\|\n(.*?)\n\n", doc, re.S).group(1)
def cell(text):
    text = text.strip()
    if text == "`null`":
        return None
    return text[1:-1].replace("\\|", "|")
vectors = []
for row in table.splitlines():
    parts = re.split(r"(?<!\\)\|", row.strip().strip("|"))
    vectors.append([cell(parts[0]), cell(parts[1]), cell(parts[2])])
(out / "key-vectors.json").write_text(json.dumps(vectors, indent=1, ensure_ascii=False), encoding="utf-8")
print(f"module {len(module.splitlines())} lines, example {len(example.splitlines())} lines, {len(vectors)} key vectors")
```
