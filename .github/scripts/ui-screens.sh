#!/usr/bin/env bash
# Runs the practice-field lesson on an emulator (see ui-screens.yml): takes screenshots of every step
# and checks that the app doesn't crash, each step's card shows, and tapping Undo moves the lesson on.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.himoralabs.fieldmate
mkdir -p shots
fail=0
adb install -r "$APK"
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION || true
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb emu geo fix 79.6643 29.6073 || true

# What the screen says, as text (Compose text is in the accessibility tree).
# uiautomator sometimes can't read a busy screen and leaves no file (or an old one), so remove it first and try again.
screen_text() {
  local t; for t in 1 2 3 4; do
    adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb shell ls /sdcard/ui.xml >/dev/null 2>&1 && break; sleep 2
  done
  adb shell cat /sdcard/ui.xml
}
# Centre of the element whose content-desc is $1, as "x y".
centre_of() { screen_text | tr '>' '\n' | grep "content-desc=\"$1\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
# Why the app or the emulator's Android stopped: crashes, native signals, low memory kills.
why_died() { adb logcat -d -b main,system,crash,events | grep -E "am_proc_died|am_kill|am_crash|am_anr|Fatal signal|FATAL EXCEPTION|lowmemorykiller|lmkd|DeadSystem|has died|Force stopping|backtrace:|  #0[0-9] pc" | tail -40 | sed 's/^/WHY /'; }
check() { # step, expected title
  if screen_text | grep -q "$2"; then echo "PASS step $1: \"$2\" shown"; else echo "FAIL step $1: \"$2\" not shown"; fail=1; fi
  if ! adb shell pidof $PKG >/dev/null; then echo "FAIL step $1: app is not running (crash?)"; fail=1; why_died; fi
}

titles=("Your practice field" "Tap corners 2 to 9" "Read the area" "Bend a side" "Move a corner" "Undo or delete" "Save, or throw away")
for step in 0 1 2 3 4 5 6; do
  adb logcat -c
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step $step
  sleep 14
  for f in 1 2 3; do adb exec-out screencap -p > shots/step${step}_${f}.png; sleep 0.6; done
  check $step "${titles[$step]}"
  if adb logcat -d | grep -q "FATAL EXCEPTION"; then echo "FAIL step $step: crash in log"; adb logcat -d | grep -A20 "FATAL EXCEPTION" | head -40; fail=1; fi
done

# Opening a lesson step again and again must never stop the app.
for n in 1 2 3 4 5 6 7 8; do
  adb logcat -c
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 3
  sleep 12
  if adb shell pidof $PKG >/dev/null; then echo "PASS reopen $n"; else echo "FAIL reopen $n: app is not running"; fail=1; why_died; fi
done

# Real gestures: at step 5, drag a corner then tap Undo; the lesson should move on to the last step by itself.
adb shell am force-stop $PKG
adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 1
sleep 14
# Tap the map twice: corners are added and the "Corners: n / 9" counter follows. (A tap that lands on
# an existing corner or in-between dot selects it instead, so at least one new corner is expected.)
corners() { screen_text | grep -o 'Corners: [0-9]*' | head -1 | grep -o '[0-9]*$'; }
before=$(corners)
adb shell input tap 540 900; sleep 1; adb shell input tap 300 1100; sleep 2
after=$(corners)
echo "corners before=$before after=$after"
if [ -n "$after" ] && [ "$after" -gt "${before:-99}" ]; then echo "PASS taps add corners and the counter follows"; else echo "FAIL taps did not add corners"; fail=1; fi
xy=$(centre_of "Undo")
if [ -n "$xy" ]; then
  adb shell input tap $xy; sleep 2
  undone=$(corners)
  echo "corners after Undo=$undone"
  if [ -n "$undone" ] && [ "$undone" -eq $((after - 1)) ]; then echo "PASS Undo removes the last corner"; else echo "FAIL Undo did not remove a corner"; fail=1; fi
else echo "FAIL Undo button not found"; fail=1; fi
adb exec-out screencap -p > shots/gestures.png

# Corners close together, without zooming. Distances are in dp from the last corner, which is selected.
adb shell am force-stop $PKG
adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 1
sleep 14
density=$(adb shell wm density | grep -o '[0-9]*' | tail -1)
px() { echo $(( $1 * density / 160 )); }
# Coordinates of the selected corner, from the top panel.
place() { screen_text | grep -oE 'Corner [0-9]+: [-0-9.]+, [-0-9.]+' | head -1 | sed 's/^[^:]*: //'; }
tap_adds() { # what, x, y, corners expected to be added
  local b a p q; b=$(corners); p=$(place); adb shell input tap $2 $3; sleep 2; a=$(corners)
  adb exec-out screencap -p > "shots/near_$1.png"
  echo "near $1: corners before=$b after=$a"
  if [ -n "$a" ] && [ "$a" -eq $((${b:-99} + $4)) ]; then echo "PASS near $1"; else echo "FAIL near $1"; fail=1; fi
  # A new corner must be somewhere new, not stacked on the one before it.
  q=$(place); echo "place $1: before=$p after=$q"
  if [ "$4" -gt 0 ] && { [ -z "$q" ] || [ "$p" = "$q" ]; }; then echo "FAIL place $1: stacked or unknown"; fail=1; fi
}
x=300; y=1100
tap_adds first $x $y 1
x=$((x - $(px 20))); tap_adds beside_corner $x $y 1
x=$((x + $(px 24))); y=$((y + $(px 24))); tap_adds handle_line $x $y 1
x=$((x + $(px 48))); y=$((y + $(px 48))); tap_adds on_handle $x $y 1
tap_adds same_corner $((x + $(px 4))) $y 0
if screen_text | grep -q "zoom in first"; then echo "PASS zoom hint shown"; else echo "FAIL zoom hint not shown"; fail=1; fi

# Touch sensitivity, picked from the measuring screen. 11dp from a corner: High adds, Normal picks. 20dp: Low picks.
restart_lesson() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 1; sleep 14; }
centre_of_text() { screen_text | tr '>' '\n' | grep " text=\"$1\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
pick_level() {
  local xy; xy=$(centre_of "Touch sensitivity"); [ -n "$xy" ] && adb shell input tap $xy; sleep 2
  adb exec-out screencap -p > "shots/level_menu_$1.png"
  xy=$(centre_of_text "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; else echo "FAIL level $1 not in the menu"; fail=1; fi
  sleep 2
}
restart_lesson
x=300; y=1100
tap_adds level_start $x $y 1
tap_adds normal_11dp $((x - $(px 11))) $y 0
pick_level High
x=$((x - $(px 11))); tap_adds high_11dp $x $y 1
restart_lesson
x=300; tap_adds level_restart $x $y 1
x=$((x - $(px 11))); tap_adds high_remembered $x $y 1
pick_level Low
tap_adds low_20dp $((x - $(px 20))) $y 0

# Just missing the middle dot between corners 5 and 6 adds the corner to that side, as corner 6, not at the end.
pick_level Normal
restart_lesson
x=300; y=1150
tap_adds side_start $x $y 1
tap_adds side_end $((x + $(px 60))) $y 1
tap_adds side_next $x $((y + $(px 80))) 1
tap_adds near_miss $((x + $(px 30))) $((y - $(px 17))) 1
n=$(screen_text | grep -oE 'Corner [0-9]+: ' | head -1 | grep -o '[0-9]*')
if [ "$n" = 6 ]; then echo "PASS near miss went into the side"; else echo "FAIL near miss became corner $n"; fail=1; fi

adb shell am force-stop $PKG
adb shell am start -n $PKG/com.fieldmate.app.MainActivity --ei demo_lesson_step 5
sleep 14
xy=$(centre_of "Undo")
[ -n "$xy" ] && adb shell input tap $xy; sleep 2
check "5 → 6 after Undo" "Save, or throw away"
adb exec-out screencap -p > shots/after_undo.png

ls -la shots
exit $fail
