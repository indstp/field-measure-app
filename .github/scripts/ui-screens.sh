#!/usr/bin/env bash
# Takes screenshots of every practice-field lesson step on an emulator (see ui-screens.yml).
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.fieldmate.app
mkdir -p shots
adb install -r "$APK"
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION || true
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb emu geo fix 79.6643 29.6073 || true
for step in 0 1 2 3 4 5 6; do
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity --ei demo_lesson_step $step
  sleep 14
  for f in 1 2 3; do
    adb exec-out screencap -p > shots/step${step}_${f}.png
    sleep 0.6
  done
done
adb logcat -d -t 400 '*:E' > shots/logcat-errors.txt || true
ls -la shots
