#!/usr/bin/env bash
# Takes Play Store screenshots of every main tool on an emulator (see store-screens.yml).
# Sample fields come from a backup made by store-demo-data.py, restored through Settings.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.himoralabs.fieldmate
S=.github/scripts
OUT=store-raw
mkdir -p $OUT
LNG0=${STORE_LNG:-75.6300}; LAT0=${STORE_LAT:-30.6900}

$ANDROID_HOME/emulator/emulator -webcam-list || true
ls -la /dev/video* || true
adb install -r "$APK"
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION CAMERA POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p || true; done
adb shell settings put secure location_mode 3 || true
adb emu geo fix $LNG0 $LAT0 || true
# Indian time on the photo stamps.
adb shell settings put global auto_time_zone 0
adb shell service call alarm 3 s16 Asia/Kolkata || adb shell setprop persist.sys.timezone Asia/Kolkata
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

python3 $S/store-demo-data.py /tmp/sample.fmbackup $LAT0 $LNG0
adb push /tmp/sample.fmbackup /sdcard/Download/sample.fmbackup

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
start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.fieldmate.app.MainActivity; sleep 12; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }

tab() { start; tap "$1"; sleep 2; }

# Scout candidate spots for nice farmland (map centred on "my location").
i=0
for c in ${SCOUT:-}; do
  i=$((i+1)); adb emu geo fix ${c#*,} ${c%,*}; sleep 2
  start; tap "My location"; sleep 6; shot scout_${i}_near
  tap "Zoom out"; tap "Zoom out"; sleep 5; shot scout_${i}_far
done
adb emu geo fix $LNG0 $LAT0

# Restore the sample fields (tries again if the file picker doesn't open).
for attempt in 1 2 3; do
  tab "Settings"
  adb shell input swipe 540 1800 540 600 300; sleep 1; adb shell input swipe 540 1800 540 600 300; sleep 2
  tap "Restore from backup" || continue
  sleep 3; shot picker
  tap "sample.fmbackup" || { tap "Show roots" && tap "Downloads" && tap "sample.fmbackup"; } || continue
  sleep 5; shot restored
  tab "My files"; python3 $S/ui-find.py $D "Home field" >/dev/null && break
done

# Plot areas from a map PDF (a made-up village map).
python3 $S/store-map-pdf.py /tmp/village-map.pdf $LAT0 $LNG0
adb push /tmp/village-map.pdf /sdcard/Download/village-map.pdf
tab "My files"; tap "Open map PDF"; sleep 3; shot 30_pdf_picker
tap "village-map.pdf" || { tap "Show roots" && tap "Downloads" && tap "village-map.pdf"; }
sleep 8; shot 31_pdf_map
xy=$(find_xy "Plot number") && { adb shell input tap $xy; sleep 1; adb shell input text 24; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2; shot 32_pdf_plot; }
tap "Save" && { sleep 3; shot 33_pdf_saved; }
start; sleep 3; shot 34_map_after_pdf
if [ "${STORE_ONLY:-}" = pdf ]; then
  tab "Settings"; shot 35_settings_top
  ls -la $OUT; exit 0
fi

# Map with all fields.
start; tap "Show all my fields"; sleep 6; shot 01_overview
start; tap "My location"; sleep 6; shot 01b_near

# A field's card, opened from My files.
tab "My files"; shot 02_files
fieldcard() { tab "My files"; tap "Home field"; sleep 7; }
fieldcard; shot 03_field_card
tap "Share"; sleep 2; shot 04_share
fieldcard; tap "Value"; sleep 3; shot 05_value
fieldcard; tap "Details"; sleep 2; shot 06_details
fieldcard; tap "Coordinates"; sleep 2; shot 07_corner_coords
fieldcard; tap "Placemarks"; sleep 3; shot 07b_placemarks
fieldcard; tap "More"; sleep 2; shot 07c_more
# Press and hold on the map for the coordinates of any spot.
start; adb shell input swipe 540 1000 540 1000 1500; sleep 3; shot 08_point_coords

# Units.
tab "Settings"; shot 09_settings
tap "Area converter"; sleep 2; shot 10_converter
tab "Settings"; tap "Area unit" contains; sleep 2; shot 11_area_units
tab "My files"; tap "My land value"; sleep 3; shot 11b_portfolio

# Measure by tapping corners.
newm() { adb shell input tap 540 2011; sleep 2; }
start; newm; shot 12_create_menu
tap "Field"; sleep 1; shot 13_choose_how
tap "Tap on the map"; sleep 2
for xy in "540 654" "734 654" "734 970" "540 960"; do adb shell input tap $xy; sleep 1.2; done
sleep 2; shot 14_tap_measure

# Walk with GPS: the emulator walks round a field.
start; newm; tap "Field"; tap "Walk with GPS"; sleep 3; shot 15a_walk_start
python3 - "$LAT0" "$LNG0" <<'PY' > /tmp/walk.txt
import math, sys
LAT0, LNG0 = float(sys.argv[1]), float(sys.argv[2])
mlat = 111320.0; mlng = 111320.0 * math.cos(math.radians(LAT0))
px = lambda x, y: ((x - 450) * 0.2243, -(y - 886) * 0.2243)
path = [px(135, 540), px(435, 540), px(437, 770), px(140, 770), px(135, 540)]
out = []
for (x1, y1), (x2, y2) in zip(path, path[1:]):
    n = max(2, int(math.hypot(x2 - x1, y2 - y1) / 6))
    for k in range(n):
        x = x1 + (x2 - x1) * k / n; y = y1 + (y2 - y1) * k / n
        out.append(f"{LNG0 + x / mlng:.7f} {LAT0 + y / mlat:.7f}")
print("\n".join(out[:-4]))
PY
while read lng lat; do adb emu geo fix $lng $lat; sleep 0.8; done < /tmp/walk.txt
sleep 2; shot 15_walk_gps
adb emu geo fix $LNG0 $LAT0

# GPS camera.
start; tap "GPS camera"; sleep 8; shot 16_camera
tap "Take photo"; sleep 10; shot 17_camera_saved
start; sleep 3; shot 17b_photo_pin

# Guided tour.
tab "Settings"; tap "Guided tour"; sleep 6; shot 18_tour
for k in 2 3 4 5 6 7 8; do tap "Next"; sleep 4; shot 18_tour_$k; done

# Dark theme field card.
adb shell am force-stop $PKG
write_prefs ""
adb shell "run-as $PKG sed -i 's/>LIGHT</>DARK</' shared_prefs/settings.xml"
fieldcard; shot 21_dark_card

# Hindi.
adb shell am force-stop $PKG
write_prefs "hi"
start; adb shell input tap 540 2280; sleep 3; shot 20_hindi_files
python3 $S/ui-find.py $D "Home field" >/dev/null && { tap "Home field"; sleep 7; shot 19_hindi_card; }
ls -la $OUT
