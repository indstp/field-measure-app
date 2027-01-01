#!/usr/bin/env bash
# Checks the 0.9.0 features on an emulator (see ui-screens.yml): reads sample papers with the real text
# recognition, then opens the new screens and saves a screenshot of each.
PKG=com.himoralabs.fieldmate
mkdir -p shots
fail=0
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee shots/scan-tests.txt
if grep -q "^OK (" shots/scan-tests.txt; then echo "PASS photo reading"; else echo "FAIL photo reading"; fail=1; fi

for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION CAMERA; do adb shell pm grant $PKG android.permission.$p || true; done
adb emu geo fix 79.6643 29.6073 || true
adb push app/src/androidTest/assets/decimal.jpg /sdcard/Pictures/paper.jpg
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/paper.jpg >/dev/null

screen_text() {
  local t; for t in 1 2 3 4; do
    adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb shell ls /sdcard/ui.xml >/dev/null 2>&1 && break; sleep 2
  done
  adb shell cat /sdcard/ui.xml
}
# Centre of the first element whose text or content-desc starts with $1.
centre_of() { screen_text | tr '>' '\n' | grep -E "(text|content-desc)=\"$1" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
# Everything written on the screen, for the log.
texts() { screen_text | grep -oE '(text|content-desc)="[^"]+"' | sort -u | tr '\n' ' ' | sed 's/^/SCREEN /'; echo; }
tap() { local xy; xy=$(centre_of "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; else echo "FAIL \"$1\" is not on the screen"; fail=1; texts; fi; }
shot() { adb exec-out screencap -p > "shots/new_$1.png"; }
sees() { if screen_text | grep -qE "$2"; then echo "PASS $1"; else echo "FAIL $1: \"$2\" not shown"; fail=1; texts; fi; }

# Skips the first-run screens, then leaves the practice lesson.
# The emulator's own launcher sometimes hangs; its message must not cover the app.
adb shell settings put global hide_error_dialogs 1
screen_text | grep -q "responding" && tap "Wait"
for n in 1 2 3; do
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 0; sleep 16
  screen_text | grep -q "Practice field" && break
done
if ! screen_text | grep -q "Practice field"; then texts; echo "FAIL the app did not open"; exit 1; fi
 tap "Cancel"; screen_text | grep -q "Discard" && tap "Discard\""

# Guided tour: the skip button and its note.
tap "Guided tour"; tap "App tour"; sleep 5; shot tour
tap "Skip for now"; shot tour_skipped
if screen_text | grep -q "FieldMate guide"; then echo "FAIL the tour is still open"; fail=1; else echo "PASS tour skipped"; fi

# A line between two points shows its heading.
tap "New measurement"; tap "Distance"; tap "Tap on the map"
adb shell input tap 300 1300; sleep 1; adb shell input tap 800 900; sleep 3; shot heading
sees "heading of a line" "Heading [0-9.]+° (N|NE|E)"
adb shell input keyevent BACK; sleep 1; tap "Discard\""

# Scan a paper picked from the gallery.
tap "New measurement"; tap "Field"; shot methods; tap "Scan from a photo"; shot scan_start
tap "Gallery"; sleep 5; shot picker; texts
xy=$(centre_of "Photo taken"); [ -z "$xy" ] && xy="180 1500"
adb shell input tap $xy
# Reading takes a second on a phone but can take a minute on this emulator, which has no graphics chip.
for n in $(seq 1 30); do sleep 4; screen_text | grep -q "Reading the photo" || break; done
shot scan_review; texts
sees "scanned latitude" "29.607312"; sees "scanned longitude" "79.664312"
tap "Add \\(5\\)"; sleep 4; shot scan_on_map
sees "field from the scan" "Area [0-9]"
tap "Save"; shot save_form; tap "Save\""; sleep 4; shot saved; texts

# Settings, the Remove ads screen and My files.
adb shell am force-stop $PKG; adb shell am start -n $PKG/com.fieldmate.app.MainActivity; sleep 14
tap "Settings"; sleep 2; shot settings; tap "Remove ads"; sleep 4; shot pro; texts; sees "all free" "Everything in FieldMate is free for everyone"; tap "Close"
for n in 1 2 3; do screen_text | grep -q "Suggest a feature" && break; adb shell input swipe 540 1500 540 1000; sleep 1; done
sees "suggest button" "Suggest a feature"; shot suggest
if screen_text | grep -q "More apps by"; then echo "FAIL More apps is visible"; fail=1; fi
tap "Suggest a feature"; sleep 4; shot suggest_tapped
adb shell am start -n $PKG/com.fieldmate.app.MainActivity; sleep 2
tap "My files"; sleep 6; shot files

adb logcat -d | grep -A20 "FATAL EXCEPTION" | grep -A20 "$PKG" && fail=1
exit $fail
