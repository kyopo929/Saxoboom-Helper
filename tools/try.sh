#!/usr/bin/env bash
# Runs on the emulator during a build: installs the app, makes it act, takes pictures, and fails if anything crashed.
set -eu
P=com.kyopo929.saxoboom
mkdir -p shots
shot() { adb exec-out screencap -p > "shots/$1.png"; }
act() { adb shell am broadcast -n $P/.TestReceiver --es do "$1" >/dev/null; }
hidden() { adb shell dumpsys window windows | grep -A40 "$P" | grep -c "mViewVisibility=0x8" || true; }
crashed() { adb logcat -d -b crash > shots/crash.txt || true; if grep -q "$P" shots/crash.txt; then echo "::error::It crashed:"; cat shots/crash.txt; exit 1; fi; }

adb install -r test.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 5; shot 1-setup
act feed; adb shell input keyevent HOME; sleep 3; shot 2-asleep
sleep 7; shot 3-reminder          # due 5 seconds after "feed": hops to the middle by itself
sleep 24; shot 4-ignored          # ignored for 20 seconds: back to sleep with a "!"
act today; sleep 3; shot 5-today
adb shell input tap 500 2000; sleep 3
act solo; sleep 2; shot 6-solo; sleep 5
act away; sleep 2; shot 7-away
adb shell input tap 500 2000; sleep 3
[ "$(hidden)" = 0 ] || { echo "::error::It isn't on the screen when it should be"; exit 1; }
adb shell am start -W -n $P/.FullScreenActivity; sleep 4; shot 8-full-screen
[ "$(hidden)" != 0 ] || { echo "::error::It doesn't hide in full-screen apps"; exit 1; }
adb shell input keyevent HOME; sleep 4; shot 9-back
[ "$(hidden)" = 0 ] || { echo "::error::It didn't come back after a full-screen app"; exit 1; }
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
