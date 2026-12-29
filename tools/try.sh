#!/usr/bin/env bash
# Runs on the emulator during a build: installs the app, makes it act, takes pictures, and fails if anything crashed.
set -eu
P=com.kyopo929.saxoboom
mkdir -p shots
shot() { adb exec-out screencap -p > "shots/$1.png"; }
act() { adb shell am broadcast -n $P/.TestReceiver --es do "$1" >/dev/null; }
state() { adb shell am broadcast -n $P/.TestReceiver --es do state | grep -o 'data="[a-z ]*"' || echo none; }
need() { S=$(state); echo "$2: $S"; [ "$S" = "data=\"$1\"" ] || { echo "::error::$2: expected $1, got $S"; exit 1; }; }
crashed() { adb logcat -d -b crash > shots/crash.txt || true; if grep -q "$P" shots/crash.txt; then echo "::error::It crashed:"; cat shots/crash.txt; exit 1; fi; }

adb install -r test.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 5; shot 1-setup
act feed; adb shell input keyevent HOME; sleep 3; shot 2-asleep
sleep 7; shot 3-reminder; need "shown bubble" "Reminds by itself"          # due 5 seconds after "feed": hops to the middle by itself
sleep 24; shot 4-ignored; need "shown asleep" "Ignored for 20 seconds"          # ignored for 20 seconds: back to sleep with a "!"
act today; sleep 3; shot 5-today
adb shell input tap 500 2000; sleep 3
act solo; sleep 2; shot 6-solo; sleep 5
act away; sleep 2; shot 7-away
adb shell input tap 500 2000; sleep 3
need "shown asleep" "Napping after a tap elsewhere"
adb shell am start -W -n $P/.FullScreenActivity; sleep 4; shot 8-full-screen
need "hidden asleep" "Hides in full-screen apps"
adb shell input keyevent HOME; sleep 4; shot 9-back
need "shown asleep" "Back after a full-screen app"
adb shell settings put system user_rotation 1; adb shell settings put system accelerometer_rotation 0; sleep 3
adb shell settings put system user_rotation 0; sleep 2
crashed
adb shell pidof $P

# The version that gets published: installs, opens and stays up
adb uninstall $P
adb install saxoboom.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell am start -W -n $P/.MainActivity; sleep 15; shot 10-published
crashed
adb shell pidof $P
adb shell dumpsys activity services $P | grep -q "isForeground=true" || { echo "::error::It doesn't stay on"; exit 1; }
