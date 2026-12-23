#!/usr/bin/env bash
# Runs on a foldable emulator: opens the game, starts a battle, folds and unfolds, closes the app, and continues the battle.
# Uses the debug build, which writes its state to the log every second. Fails on a crash or a wrong state.
set -u
APP=com.imtrinity94.rubbleguard
mkdir -p shots
adb install -r dist/*-debug.apk
adb logcat -G 8M; adb logcat -c
# screencap writes a warning about the second display in front of the picture
shot() { timeout 30 adb exec-out screencap -p | python3 -c "import sys;d=sys.stdin.buffer.read();sys.stdout.buffer.write(d[max(0,d.find(b'\\x89PNG')):])" > "shots/$1.png"; }
state() { timeout 20 adb logcat -d -s RubbleGuard:I | grep ' state ' | tail -1 | sed 's/.* state //'; }
fail() { echo "FAILED: $1"; echo "state: $(state)"; shot failed; timeout 30 adb logcat -d > shots/logcat.txt; grep -E ' [EWIF] (RubbleGuard|AndroidRuntime|DEBUG|libc|lowmemorykiller|ActivityTaskManager)' shots/logcat.txt | grep -v ' state ' | tail -50; exit 1; }
# waits until the state matches a pattern; the emulator is slow
expect() {
  local got; for _ in $(seq "${3:-20}"); do got=$(state); echo "$got" | grep -qE "$2" && { echo "$(date +%T) $1: $got"; return; }; sleep 2; done
  fail "$1: wanted $2, got $got"
}
tell() { adb shell am start -n $APP/.MainActivity "$@" >/dev/null; }
awake() { adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 1; }
# opening the app again from outside pauses the battle, as it should, so this only goes on with a paused one
goon() { sleep 4; state | grep -q '^PAUSE' && tell --ez go true; }
restarts() { timeout 20 adb logcat -d -s RubbleGuard:I | grep -c 'Restarting for'; }

adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n $APP/.MainActivity
expect "startup animation" "^INTRO"; shot 1-intro; sleep 2; shot 1-intro-later
expect "title screen" "^TITLE"; sleep 2; shot 2-title
# full screen: the game's surface covers the whole display
SIZE=$(state | grep -oE 'screen=[0-9x]+' | cut -d= -f2); DISPLAY_SIZE=$(python3 -c "import struct;d=open('shots/2-title.png','rb').read(24);print('%dx%d'%struct.unpack('>II',d[16:24]))")
echo "game $SIZE, display $DISPLAY_SIZE"; [ "$SIZE" = "$DISPLAY_SIZE" ] || fail "not full screen"

tell --ei map 3
expect "battle started" "^PLAY"; tell --ei score 4321 --ez go true; expect "score set" "^PLAY.*score=4[3-9]"; sleep 4; shot 3-battle
A=$(state | grep -oE '[0-9]+x[0-9]+' | head -1)

adb emu fold; sleep 5; awake
for _ in $(seq 10); do [ "$(restarts)" -ge 1 ] && break; sleep 2; done; [ "$(restarts)" -ge 1 ] || fail "folding did not restart the game"
goon; expect "map 3 starts again on the cover screen" "^PLAY.*score=[0-9]{1,3} .*map=3"; shot 4-folded
B=$(state | grep -oE '[0-9]+x[0-9]+' | head -1); echo "unfolded: $A; folded: $B"; [ "$A" != "$B" ] || fail "the field did not change when folding"

adb emu unfold; sleep 5; awake
for _ in $(seq 10); do [ "$(restarts)" -ge 2 ] && break; sleep 2; done; [ "$(restarts)" -ge 2 ] || fail "unfolding did not restart the game"
goon; expect "map 3 starts again unfolded" "^PLAY $A .*map=3"; shot 5-unfolded
sleep 5; [ "$(restarts)" -eq 2 ] || fail "restarted $(restarts) times for two changes"

tell --ei score 4321 --ez go true; expect "score set again" "^PLAY.*score=4[3-9].*doors=false"
adb shell input keyevent KEYCODE_BACK; expect "back pauses" "^PAUSE"; shot 6-paused
adb shell am force-stop $APP; adb logcat -c; adb shell am start -W -n $APP/.MainActivity
expect "reopened" "^TITLE"; sleep 2; shot 7-reopened
tell --ez go true; expect "same battle after closing the app" "^PLAY.*score=4[3-9]"

adb shell input gamepad keyevent KEYCODE_BUTTON_START; expect "controller Start pauses" "^PAUSE.*pad=true"; sleep 1; shot 8-controller
adb shell input gamepad keyevent KEYCODE_BUTTON_START; expect "controller Start goes on" "^PLAY.*pad=true"; sleep 4; shot 9-no-buttons
echo "speed on this emulator:"; adb logcat -d -s RubbleGuard:I | grep -oE '(TITLE|PLAY).*fps=.*' | awk '{print $1, $NF}' | sort | uniq -c | sort -rn | head -5

timeout 30 adb logcat -d > shots/logcat.txt
grep -q "FATAL EXCEPTION" shots/logcat.txt && fail "the app crashed"
# the release APK opens too
adb uninstall $APP >/dev/null; adb install "$(ls dist/*.apk | grep -v debug)"; adb shell am start -W -n $APP/.MainActivity; sleep 12; shot 10-release
adb shell pidof $APP || fail "the release build is not running"
echo "All checks passed"
