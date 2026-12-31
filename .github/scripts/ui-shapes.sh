#!/usr/bin/env bash
# Checks the ready-made shapes, drawing with a finger and hiding other fields on an emulator (see ui-screens.yml).
PKG=com.himoralabs.fieldmate
mkdir -p shots
fail=0
adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION CAMERA; do adb shell pm grant $PKG android.permission.$p || true; done
adb logcat -G 16M || true
adb emu geo fix 79.6643 29.6073 || true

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

# Says why when the app is no longer running, then opens it again so the other checks still tell something.
alive() {
  [ -n "$(adb shell pidof $PKG)" ] && return
  echo "FAIL the app stopped before: $1"; fail=1
  adb logcat -d -b main,system,crash,events | grep -E "$PKG|FATAL|ANR in|am_kill|am_crash|am_proc_died|am_anr|DEBUG  *:|lowmemory|Killing" | tail -60 | cut -c1-260 | sed 's/^/WHY /'
  adb shell am start -n $PKG/com.fieldmate.app.MainActivity >/dev/null; sleep 14
}
new_shape() { alive "$1";  tap "New measurement"; tap "Field\""; tap "Ready-made shape"; tap "$1\""; }
readout() { screen_text | grep -oE 'text="[^"]*(Area|Total) [^"]*"' | head -1; }
close_card() { tap "Close"; }

# Rectangle: 30 x 40 ft is 1,200 sq ft, 0.028 ac (this phone shows acres).
new_shape "Rectangle"; tap "Feet"; shot size_form
adb shell input tap $(centre_of "9\""); adb shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL; adb shell input text 30
xy=$(centre_of "12\""); adb shell input tap $xy; adb shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL; adb shell input text 40
sleep 1; shot size_typed; tap "Place on the map"; sleep 4; shot rectangle; texts
sees "rectangle area" "Area 0.028 ac"; sees "rectangle size" "Width 30 ft"
for n in 1 2 3; do tap "Turn right"; done; sees "turning" "Turn 3°"; sees "area kept when turned" "Area 0.028 ac"
adb shell input swipe 540 1000 300 800 800; sleep 2; shot rectangle_dragged; sees "area kept when moved" "Area 0.028 ac"
adb shell input tap 800 700; sleep 2; shot rectangle_tapped
tap "Save\""; shot rectangle_save; tap "Save\""; sleep 4; shot rectangle_saved; sees "saved rectangle" "Area  0.028 ac"
# A saved shape is an ordinary field: it opens for editing with its corners.
tap "Edit\""; sleep 3; shot rectangle_edit; sees "rectangle opens for editing" "Edit: "
if [ -n "$(centre_of "Hide my other fields")" ]; then echo "FAIL eye button without other fields"; fail=1; else echo "PASS no eye button without other fields"; fi
adb shell input keyevent BACK; sleep 2; screen_text | grep -q "Discard" && tap "Discard\""; close_card

# Circle, then its corners, undo, and leaving.
# The unit picked last time is remembered; the numbers stay as typed when it changes.
new_shape "Circle"; sees "unit remembered" "\"17\""; tap "Metres"; adb shell input tap $(centre_of "17\""); adb shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL; adb shell input text 5; sleep 1; tap "Place on the map"; sleep 4; shot circle; sees "circle area" "Area 0.019 ac"
tap "Hide my other fields"; shot others_hidden; sees "eye button" "Show my other fields"
tap "Edit corners"; sleep 2; shot circle_corners; sees "circle corners" "Area 0.019 ac"
tap "Undo"; sleep 1; sees "undo goes back to the start" "Shapes"
adb shell input keyevent BACK; sleep 1

# Every other shape can be placed; back leaves it.
for s in Square Ellipse Sector Polygon Star Arrow; do
  new_shape "$s"; tap "Place on the map"; sleep 3; shot "shape_$s"; echo "SHAPE $s $(readout)"; sees "$s" "Area 0\.0[0-9]*[1-9]"
  adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
done

# Plots are saved together.
new_shape "Plots"; shot plots_form; tap "Place on the map"; sleep 4; shot plots; sees "eight plots" "8 × "
tap "Save\""; shot plots_save; tap "Save\""; sleep 5; shot plots_saved
tap "My files"; sleep 4; shot files; texts; sees "plots in My files" "Plot"; tap "Measure"; sleep 6

# Words on the map.
new_shape "Text"; adb shell input tap $(centre_of "Words to show"); adb shell input text Well; sleep 1; tap "Place on the map"; sleep 2; shot text; sees "text title" "Text: Well"
tap "Save\""; sees "text name kept" "\"Well\""; tap "Save\""; sleep 4; shot text_saved; sees "saved text" "\"Well\""; close_card

# Drawing with a finger.
alive "Draw"; tap "New measurement"; tap "Field\""; tap "Draw with a finger"; sleep 1; shot draw_start
m() { adb shell input motionevent "$1" "$2" "$3"; }
m DOWN 300 900; for p in "450 890" "600 900" "750 905" "760 1050" "750 1200" "600 1210" "450 1200" "300 1195" "305 1050" "302 915"; do m MOVE $p; done; m UP 302 915
sleep 2; shot drawn; sees "drawn field" "Area [0-9]"
# Tapping still adds a corner, as before.
tap "Undo"; sees "drawing undone" "Shapes"; adb shell input tap 300 900; sleep 1; adb shell input tap 750 900; sleep 1; adb shell input tap 600 1250; sleep 2; shot tapped
sees "tapping corners" "Area [0-9.,]*[1-9]"; if [ -n "$(centre_of "Shapes")" ]; then echo "FAIL Shapes button still there"; fail=1; fi
adb shell input keyevent BACK; sleep 1; tap "Discard\""

# One small picture of every screen in the job log, for places where the artifact can't be downloaded.
pip install -q pillow >/dev/null 2>&1 && python3 - <<'PY'
import base64, glob, io, math, textwrap
from PIL import Image, ImageDraw
files = sorted(glob.glob("shots/new_*.png"))
sheet = Image.new("RGB", (8 * 330, math.ceil(len(files) / 8) * 740), "white")
for i, f in enumerate(files):
    im = Image.open(f).convert("RGB").resize((324, 720))
    x, y = i % 8 * 330, i // 8 * 740
    sheet.paste(im, (x, y + 16)); ImageDraw.Draw(sheet).text((x + 4, y + 2), f[10:-4], fill="black")
b = io.BytesIO(); sheet.save(b, "JPEG", quality=62)
for line in textwrap.wrap(base64.b64encode(b.getvalue()).decode(), 4000): print("SHEET " + line)
PY

alive "the end"
adb logcat -d | grep -A20 "FATAL EXCEPTION" | grep -A20 "$PKG" && fail=1
exit $fail
