#!/usr/bin/env bash
# Upgrade test: installs the previous release on the running emulator, starts it, puts three entries into its
# History database, installs the new APK over it (a real update, the data stays) and fails (printing the log)
# when the new app crashes, when the database is not at the new version, or when an entry got lost.
# Needs an emulator image that allows `adb root` (target google_apis), curl and python3.
# Usage: upgrade-test.sh <new-apk> [package]
# Environment: FROM_TAG=v0.2.1 upgrades from that release instead of the newest earlier one;
#              GITHUB_TOKEN (optional) is used for the GitHub API; GITHUB_REPOSITORY names the repository.
set -uo pipefail

new_apk="${1:?usage: upgrade-test.sh <new-apk> [package]}"
package="${2:-io.github.utubesummary}"
repo="${GITHUB_REPOSITORY:-}"
here="$(cd "$(dirname "$0")" && pwd)"
db="/data/data/$package/databases/utubesummary_db"
work="$(mktemp -d)"

fail() { echo "::error::$1"; exit 1; }

# Downloads $1 to $2, three tries with a pause (a rate limit or a network hiccup is often gone after a few seconds).
# On failure sets $fetch_error to the HTTP status and the first line of the answer (e.g. "API rate limit exceeded").
fetch_error=""
fetch() {
  local url="$1" out="$2" try status accept=()
  case "$url" in https://api.github.com/*) accept=(-H "Accept: application/vnd.github+json") ;; esac
  for try in 1 2 3; do
    status="$(curl -sSL "${auth[@]}" "${accept[@]}" -o "$out" -w '%{http_code}' "$url" 2>&1)" || status="0"
    [ "$status" = "200" ] && return 0
    fetch_error="HTTP $status: $(head -c 300 "$out" 2>/dev/null | head -n 1)"
    echo "Attempt $try of 3 failed: $fetch_error"
    [ "$try" -lt 3 ] && sleep 10
  done
  return 1
}

# Fails with the crash log when the app crashed or is not running.
check_running() {
  local what="$1" crash
  crash="$(adb logcat -d -b crash)"
  if [ -n "$crash" ] || [ -z "$(adb shell pidof "$package")" ]; then
    echo "::error::$what crashed or is not running"
    echo "----- crash log -----"
    echo "$crash"
    echo "----- last 300 lines of the log -----"
    adb logcat -d | tail -n 300
    exit 1
  fi
}

# Copies the database (and its write-ahead log) of the app to $1.
pull_database() {
  mkdir -p "$1"
  rm -f "$1"/utubesummary_db*
  adb pull "$db" "$1/utubesummary_db" > /dev/null || fail "The database of the app cannot be read ($db)"
  adb pull "$db-wal" "$1/utubesummary_db-wal" > /dev/null 2>&1 || true
}

[ -n "$repo" ] || fail "GITHUB_REPOSITORY is not set"
current_name="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)"
expected_version="$(sed -n 's/^ *version = \([0-9][0-9]*\),.*/\1/p' app/src/main/kotlin/io/github/utubesummary/data/AppDatabase.kt | head -1)"
[ -n "$current_name" ] && [ -n "$expected_version" ] || fail "The version could not be read from the sources"

# 1. The release to upgrade from.
auth=()
[ -n "${GITHUB_TOKEN:-}" ] && auth=(-H "Authorization: Bearer $GITHUB_TOKEN")
fetch "https://api.github.com/repos/$repo/releases?per_page=30" "$work/releases.json" \
  || fail "The list of releases could not be fetched (${fetch_error}). $([ -n "${GITHUB_TOKEN:-}" ] || echo 'No GITHUB_TOKEN was given, so the anonymous rate limit of GitHub applies: pass GITHUB_TOKEN in the workflow.')"
found="$(python3 "$here/history_db.py" previous-release "$work/releases.json" "v$current_name" "${FROM_TAG:-}")"
status=$?
if [ "$status" -eq 3 ]; then
  echo "::notice::There is no earlier release to upgrade from; the upgrade test is skipped."
  exit 0
fi
[ "$status" -eq 0 ] || exit 1
old_tag="${found%% *}"
old_url="${found#* }"
echo "Upgrading from $old_tag to $current_name (database version $expected_version)"
fetch "$old_url" "$work/old.apk" || fail "The APK of $old_tag could not be downloaded (${fetch_error})"

# 2. The old app, started once so that it creates its database.
adb uninstall "$package" > /dev/null 2>&1 || true
adb logcat -c
adb install "$work/old.apk" || fail "The APK of $old_tag could not be installed"
adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1
sleep 20
check_running "The previous release $old_tag"
adb shell am force-stop "$package"
sleep 2

# 3. Three entries into its database (needs root: a release APK cannot be opened with run-as).
adb root > /dev/null || fail "adb root is not allowed on this emulator image (use target google_apis)"
adb wait-for-device
sleep 2
pull_database "$work/old"
seed_output="$(python3 "$here/history_db.py" seed "$work/old/utubesummary_db")" || { echo "$seed_output"; exit 1; }
echo "$seed_output"
old_version="$(echo "$seed_output" | sed -n 's/^OLD_VERSION=//p')"
uid="$(adb shell stat -c %u "/data/data/$package" | tr -d '\r')"
adb shell rm -f "$db" "$db-wal" "$db-shm"
adb push "$work/old/utubesummary_db" "$db" > /dev/null || fail "The seeded database could not be written"
adb shell "chown $uid:$uid $db && chmod 660 $db && restorecon -R /data/data/$package/databases" \
  || fail "The seeded database could not be given to the app"

# 4. The update: the new APK over the old app, the data stays.
adb logcat -c
adb install -r "$new_apk" || fail "The new APK could not be installed over $old_tag (a different signing key?)"
adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1
sleep 30
check_running "The new app after the upgrade from $old_tag"
adb shell am force-stop "$package"
sleep 2

# 5. What is left of the data.
pull_database "$work/new"
python3 "$here/history_db.py" check "$work/new/utubesummary_db" "$expected_version" 3 || exit 1
if [ "${old_version:-0}" -lt 5 ] && [ "$expected_version" -ge 5 ]; then
  # The copy of the old database that the app makes before the upgrade (a safety net).
  adb shell ls "/data/data/$package/no_backup/db_backup/utubesummary_db.before-upgrade" > /dev/null 2>&1 \
    || fail "The copy of the old database that is made before the upgrade is missing"
fi
echo "Upgrade OK: $old_tag (database version ${old_version:-?}) -> $current_name (database version $expected_version), 3 entries kept."
