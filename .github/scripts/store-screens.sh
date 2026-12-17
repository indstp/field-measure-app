#!/usr/bin/env bash
# Takes Play Store screenshots of every main tool on an emulator (see store-screens.yml).
# Sample fields come from a backup made by store-demo-data.py, restored through Settings.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.fieldmate.app
S=.github/scripts
OUT=store-raw
mkdir -p $OUT
LNG0=75.6000; LAT0=30.6500

adb install -r "$APK"
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION CAMERA POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p || true; done
adb shell settings put secure location_mode 3 || true
adb emu geo fix $LNG0 $LAT0 || true
# Hide the debug clutter in the status bar: demo mode with a full battery and a fixed time.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype lte
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false

# First-run screens off, sample settings (price per acre in rupees).
prefs() { # name, xml body
  printf "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n%s\n</map>\n" "$2" > /tmp/$1.xml
  adb push /tmp/$1.xml /data/local/tmp/$1.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/$1.xml shared_prefs/$1.xml'"
}
write_prefs() { # language
  prefs intro '<boolean name="done" value="true" />'
  prefs tour '<boolean name="seen" value="true" />'
  prefs whats_new '<int name="seenVersion" value="999" />'
  prefs measure_lesson '<boolean name="seen" value="true" />'
  prefs feedback '<boolean name="rateAsked" value="true" />'
  prefs settings "<string name=\"areaUnit\">ACRE</string>
<string name=\"distanceUnit\">METRE</string>
<int name=\"layerDefaultsVersion\" value=\"1\" />
<string name=\"mapLayer\">HYBRID</string>
<float name=\"rate\" value=\"2600000.0\" />
<string name=\"rateUnit\">ACRE</string>
<string name=\"currency\">₹</string>
<string name=\"currencyCode\">INR</string>
<string name=\"theme\">LIGHT</string>
<string name=\"language\">$1</string>"
}
write_prefs ""

python3 $S/store-demo-data.py /tmp/FieldMate-sample-backup.zip
adb push /tmp/FieldMate-sample-backup.zip /sdcard/Download/FieldMate-sample-backup.zip

D=/tmp/ui.xml
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml $D >/dev/null 2>&1; }
find_xy() { dump; python3 $S/ui-find.py $D "$@"; }
tap() { # text [mode] [index]: tap the element, scrolling down a few times if needed
  for try in 1 2 3 4 5 6; do
    xy=$(find_xy "$@") && { adb shell input tap $xy; sleep 2; return 0; }
    sleep 1.5
    [ $try -ge 3 ] && adb shell input swipe 540 1700 540 900 400
  done
  echo "MISSING: $*"; shot "missing_$(echo "$1" | tr -cd 'A-Za-z0-9')"; return 1
}
shot() { sleep 1; adb exec-out screencap -p > $OUT/$1.png; dump; cp $D $OUT/$1.xml; echo "shot $1"; }
start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 12; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }

# Restore the sample fields.
start
tap "Settings"
tap "Restore from backup"
sleep 3; shot picker
tap "FieldMate-sample-backup.zip" || { tap "Show roots" && tap "Downloads" && tap "FieldMate-sample-backup.zip"; }
sleep 4; shot restored

# Map with all fields.
tap "Measure"
sleep 3
tap "Show all my fields"; sleep 6; shot 01_overview

# A field's card, opened from My files.
tap "My files"; sleep 2; shot 02_files
tap "Home field"; sleep 7; shot 03_field_card
tap "Share"; sleep 2; shot 04_share; back
tap "Value"; sleep 3; shot 05_value; back
tap "Details"; sleep 2; shot 06_details; back
tap "Coordinates"; sleep 2; shot 07_corner_coords; back
# Press and hold on the map for the coordinates of any spot.
adb shell input swipe 700 700 700 700 1200; sleep 3; shot 08_point_coords; back

# Units.
tap "Settings"; sleep 2; shot 09_settings
tap "Area converter"; sleep 2; shot 10_converter; back
tap "Area unit" contains; sleep 2; shot 11_area_units; back

# Measure by tapping corners.
tap "Measure"; sleep 2
tap "New measurement"; sleep 1; shot 12_create_menu
tap "Field"; sleep 1; shot 13_choose_how
tap "Tap on the map"; sleep 2
for xy in "300 800" "780 760" "820 1250" "520 1400" "260 1200"; do adb shell input tap $xy; sleep 1.2; done
sleep 2; shot 14_tap_measure
back; sleep 1; shot 14b_after_back; tap "Discard" || true

# Walk with GPS: the emulator walks a loop round a field.
tap "New measurement"; tap "Field"; tap "Walk with GPS"; sleep 3
python3 - <<'PY' > /tmp/walk.txt
import math
LAT0, LNG0 = 30.6500, 75.6000
mlat = 111320.0; mlng = 111320.0 * math.cos(math.radians(LAT0))
path = [(-130, 200), (40, 215), (60, 140), (-120, 125), (-130, 200)]
out = []
for (x1, y1), (x2, y2) in zip(path, path[1:]):
    n = max(2, int(math.hypot(x2 - x1, y2 - y1) / 6))
    for k in range(n):
        x = x1 + (x2 - x1) * k / n; y = y1 + (y2 - y1) * k / n
        out.append(f"{LNG0 + x / mlng:.7f} {LAT0 + y / mlat:.7f}")
print("\n".join(out[:-6]))
PY
while read lng lat; do adb emu geo fix $lng $lat; sleep 0.7; done < /tmp/walk.txt
sleep 2; shot 15_walk_gps
tap "Pause" || true; back; tap "Discard" || true
adb emu geo fix $LNG0 $LAT0

# GPS camera.
start
tap "GPS camera"; sleep 8; shot 16_camera
tap "Take photo"; sleep 10; shot 17_camera_saved
back; back

# Guided tour.
tap "Settings"; tap "Guided tour"; sleep 6; shot 18_tour
back

# Hindi.
adb shell am force-stop $PKG
write_prefs "hi"
start
tap "Show all my fields" || true; sleep 3; shot 19_hindi_map
adb shell input tap 540 2280; sleep 3; shot 20_hindi_files
ls -la $OUT
