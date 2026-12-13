#!/usr/bin/env bash
# Runs inside the emulator job. Opens each screen and saves a screenshot.
set -x
APK=android/app/build/outputs/apk/debug/app-debug.apk
PKG=com.shaketheroomband.app
OUT=android-screenshots
mkdir -p "$OUT"
adb install -r "$APK"
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
shot() {
  name=$1; shift
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity "$@"
  sleep 15
  adb exec-out screencap -p > "$OUT/$name.png"
}
shot 1-shows
shot 2-show-detail --ez openFirstShow true
shot 3-the-band --es startTab band
shot 4-alerts --es startTab alerts
shot 5-requests --es startTab requests --ez requestsAlwaysOpen true
ls -la "$OUT"
