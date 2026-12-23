#!/usr/bin/env bash
# Runs on a foldable emulator: starts a battle, folds and unfolds, closes the app, and continues the battle.
# Uses the debug build, whose page can be asked for its state. Fails on a crash or a wrong state.
set -u
APP=com.imtrinity94.rubbleguard
mkdir -p shots
adb install -r dist/*-debug.apk
adb logcat -c
shot() { timeout 30 adb exec-out screencap -p > "shots/$1.png"; }
fail() { echo "FAILED: $1"; timeout 10 adb devices; timeout 20 adb shell "uptime; dumpsys meminfo $APP | head -40"; shot failed; timeout 30 adb logcat -d > shots/logcat.txt; grep -E ' [EWIF] (RubbleGuard|lowmemorykiller|DEBUG|libc|chromium|cr_|AndroidRuntime|WebView)' shots/logcat.txt | tail -40; exit 1; }
ask() { python3 android/test/ask.py "$1"; }
# the emulator is slow, so an answer gets a few tries
expect() {
  local got; for _ in 1 2 3 4 5 6; do got=$(ask "$2"); [ "$got" = "$3" ] && break; sleep 2; done
  echo "$(date +%T) $1: $got"; [ "$got" = "$3" ] || fail "$1: wanted $3, got $got"
}
# opens the app and waits until the game answers
start() {
  adb shell am start -W -n $APP/.MainActivity
  for _ in $(seq 30); do sleep 2; [ "$(ask 'typeof rubble' 2>/dev/null)" = object ] && { sleep 3; return; }; done
  ask "document.readyState+' '+location.href+' '+document.body.innerText.slice(0,200)"; fail "the game did not load"
}

adb shell device_state print-states 2>/dev/null || adb shell cmd device_state print-states
adb shell settings put secure immersive_mode_confirmations confirmed
start; shot 1-title
expect "game is on its title screen" "rubble.G.mode" title
expect "fonts are in the app" "document.fonts.load('700 16px \"Saira Semi Condensed\"').then(f=>f.length)" 1
echo "screen: $(ask "[innerWidth,innerHeight,devicePixelRatio].join()")"

ask "rubble.store().storySeen=true;document.getElementById('mGo').click()"; sleep 4; shot 2-playing
expect "battle started" "rubble.G.mode" play
A=$(ask "rubble.size().join('x')+' on '+innerWidth+'x'+innerHeight")

adb emu fold; sleep 6
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 3; shot 3-folded
adb shell am start -n $APP/.MainActivity; sleep 3; shot 4-folded-app
B=$(ask "rubble.size().join('x')+' on '+innerWidth+'x'+innerHeight")
echo "unfolded: $A; folded: $B"; [ "$A" != "$B" ] || fail "the field did not change when folding"
expect "battle is waiting" "rubble.G.mode" pause
expect "field suits the folded screen" "rubble.misfit()" false
ask "document.getElementById('mGo').click()"; sleep 3; shot 5-folded-playing
adb emu unfold; sleep 6; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 2; shot 6-unfolded
expect "field suits the unfolded screen" "rubble.misfit()" false

ask "rubble.G.score=4321;document.getElementById('mGo').click()"; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 1
expect "back pauses" "rubble.G.mode" pause
adb shell am force-stop $APP; sleep 1; start; shot 7-reopened
expect "battle offered after closing the app" "document.getElementById('mCont').hidden" false
ask "document.getElementById('mCont').click()"; sleep 3; shot 8-continued
expect "same battle" "rubble.G.score>=4321" true

adb shell input gamepad keyevent KEYCODE_BUTTON_START; sleep 1
expect "controller Start pauses" "rubble.G.mode" pause
adb shell input gamepad keyevent KEYCODE_BUTTON_START; sleep 1; shot 9-controller
expect "controller hides the touch buttons" "document.body.classList.contains('pad')" true

echo "app screens created:"; adb logcat -b events -d | grep -E "wm_(on_create|on_destroy|relaunch|restart).*rubbleguard" | cut -c1-200
adb shell run-as $APP cat shared_prefs/progress.xml | head -c 300; echo
timeout 30 adb logcat -d > shots/logcat.txt
grep -q "FATAL EXCEPTION" shots/logcat.txt && fail "the app crashed"
grep -E " E RubbleGuard" shots/logcat.txt && fail "the game reported an error"
# the release APK opens too
adb uninstall $APP >/dev/null; adb install "$(ls dist/*.apk | grep -v debug)"; adb shell am start -W -n $APP/.MainActivity; sleep 8; shot 10-release
adb shell pidof $APP || fail "the release build is not running"
echo "All checks passed"
