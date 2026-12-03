#!/usr/bin/env bash
# Installs an APK on the running emulator, starts the app, waits, and fails (printing the crash log)
# when the app crashed or is no longer running. Then runs upgrade-test.sh (the same APK as an update of the
# previous release, with data in the database); SKIP_UPGRADE_TEST=1 leaves that out.
# Usage: smoke-test.sh <apk> [package]
set -uo pipefail

apk="${1:?usage: smoke-test.sh <apk> [package]}"
package="${2:-io.github.utubesummary}"

adb logcat -c
adb install -r "$apk" || { echo "::error::The APK could not be installed"; exit 1; }
adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1
sleep 30

crash="$(adb logcat -d -b crash)"
if [ -n "$crash" ] || [ -z "$(adb shell pidof "$package")" ]; then
  echo "::error::The app crashed or is not running"
  echo "----- crash log -----"
  echo "$crash"
  echo "----- last 300 lines of the log -----"
  adb logcat -d | tail -n 300
  exit 1
fi
echo "The app started and is still running after 30 seconds."

# The main screens, opened by tapping (see tour-test.sh); SKIP_TOUR=1 leaves that out.
if [ "${SKIP_TOUR:-0}" != "1" ]; then
  bash "$(dirname "$0")/tour-test.sh" "$package" || exit 1
fi

# The same APK as an update of the previous release, with data in its database (see upgrade-test.sh).
if [ "${SKIP_UPGRADE_TEST:-0}" != "1" ]; then
  bash "$(dirname "$0")/upgrade-test.sh" "$apk" "$package"
fi
