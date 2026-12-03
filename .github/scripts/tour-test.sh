#!/usr/bin/env bash
# Screen tour: the app is already installed and running on the emulator (smoke-test.sh). Leaves the onboarding,
# opens History, Settings, Sync and Storage by tapping, and fails (printing the screen texts, the crash log and
# the log) when a screen does not appear or the app crashed. It finds buttons by their visible text or content
# description (emulator language: English), so a changed UI text means a one-line change here.
# Needs an emulator, adb and python3. Usage: tour-test.sh [package]
set -uo pipefail

package="${1:-io.github.utubesummary}"

# Prints every text and content description that is on the screen right now (for the log).
screen_texts() {
  dump | python3 -I -c '
import sys, xml.etree.ElementTree as ET
try:
    root = ET.fromstring(sys.stdin.read())
except ET.ParseError:
    print("(no screen)"); sys.exit(0)
seen = []
for n in root.iter("node"):
    for key in ("text", "content-desc"):
        v = n.get(key)
        if v and v not in seen:
            seen.append(v)
print(" | ".join(seen))
'
}

# The UI hierarchy as XML (empty while the screen is changing).
dump() {
  adb shell uiautomator dump /sdcard/tour.xml > /dev/null 2>&1 && adb shell cat /sdcard/tour.xml 2>/dev/null
}

# Prints "x y" (the center) of the first node whose text or content description is exactly $1; nothing if none.
find_node() {
  dump | python3 -I -c '
import re, sys, xml.etree.ElementTree as ET
label = sys.argv[1]
try:
    root = ET.fromstring(sys.stdin.read())
except ET.ParseError:
    sys.exit(0)
for n in root.iter("node"):
    if label in (n.get("text"), n.get("content-desc")):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if m:
            l, t, r, b = map(int, m.groups())
            print((l + r) // 2, (t + b) // 2)
            break
' "$1"
}

# Fails with the crash log when the app crashed or is not running.
check_running() {
  local what="$1" crash
  crash="$(adb logcat -d -b crash)"
  if [ -n "$crash" ] || [ -z "$(adb shell pidof "$package")" ]; then
    echo "::error::The app crashed or is not running ($what)"
    echo "----- crash log -----"
    echo "$crash"
    echo "----- last 300 lines of the log -----"
    adb logcat -d | tail -n 300
    exit 1
  fi
}

fail() {
  echo "::error::$1"
  echo "----- on the screen now -----"
  screen_texts
  check_running "after: $1"
  exit 1
}

# Waits up to $2 seconds (default 12) for a node with the text $1; prints its center.
wait_for() {
  local label="$1" tries="${2:-12}" at
  for _ in $(seq "$tries"); do
    at="$(find_node "$label")"
    [ -n "$at" ] && { echo "$at"; return 0; }
    sleep 1
  done
  return 1
}

tap() {
  local label="$1" at
  at="$(wait_for "$label")" || fail "The button \"$label\" did not appear"
  # shellcheck disable=SC2086
  adb shell input tap $at
}

# Scrolls down (up to 8 times) until the text $1 is on the screen.
scroll_to() {
  local label="$1" size w h
  size="$(adb shell wm size | tr -d '\r' | sed -n 's/.*: *\([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)"
  w="${size% *}"; h="${size#* }"
  for _ in $(seq 8); do
    [ -n "$(find_node "$label")" ] && return 0
    adb shell input swipe $((w / 2)) $((h * 7 / 10)) $((w / 2)) $((h * 3 / 10)) 300
    sleep 1
  done
  fail "\"$label\" was not found when scrolling"
}

# A screen is shown when a node with the text $1 is there and none with the text $2 (what the screen before showed).
wait_screen() {
  local present="$1" absent="${2:-}" tries=15
  for _ in $(seq "$tries"); do
    if [ -n "$(find_node "$present")" ] && { [ -z "$absent" ] || [ -z "$(find_node "$absent")" ]; }; then
      return 0
    fi
    sleep 1
  done
  fail "The screen \"$present\" did not appear"
}

back() { adb shell input keyevent KEYCODE_BACK; sleep 2; }

echo "== Screen tour =="
adb logcat -c
adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
sleep 3
echo "Start: $(screen_texts)"

# The onboarding of a fresh install: Skip leaves it (nothing to do when it is not shown).
if [ -n "$(wait_for "Skip" 5)" ]; then
  tap "Skip"
  echo "Onboarding left"
fi
wait_for "Settings" 20 > /dev/null || fail "The Home screen did not appear"
check_running "Home"
echo "Home: $(screen_texts)"

# History: the Home button is a content description; the screen has its title as text, and no Settings button.
tap "History"
wait_screen "History" "Settings"
check_running "History"
echo "History opened"
back

# Settings, with Sync and Storage inside it.
wait_for "Settings" 20 > /dev/null || fail "Back from History did not show the Home screen"
tap "Settings"
wait_screen "Settings" "History"
check_running "Settings"
echo "Settings opened"

scroll_to "Sync between devices"
tap "Sync between devices"
wait_screen "Sync between devices" "Storage"
check_running "Sync"
echo "Sync opened"
back

scroll_to "Storage"
tap "Storage"
wait_screen "Storage" "Sync between devices"
check_running "Storage"
echo "Storage opened"
back
back

wait_for "History" 20 > /dev/null || fail "Back from Settings did not show the Home screen"
check_running "end of the tour"
echo "Screen tour OK: History, Settings, Sync and Storage opened and the app is still running."
