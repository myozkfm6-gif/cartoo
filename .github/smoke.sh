#!/usr/bin/env bash
# Installs the x86_64 APK on the running emulator, opens VELRO, taps each bottom-bar position and fails
# if the app process dies or Android logs a crash for it.
set -u
pkg=com.velro.studio
mkdir -p smoke
apk=$(ls android/app/build/outputs/apk/release/*.apk | head -1)
adb install -r "$apk" || exit 1
adb logcat -c
adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 25
alive() { adb shell pidof $pkg >/dev/null; }
shot() { adb exec-out screencap -p > "smoke/$1.png"; }
alive || { echo "the app closed right after launch"; adb logcat -d > smoke/logcat.txt; exit 1; }
shot 01-launch
size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${size%x*}; h=${size#*x}
# the bottom bar has five sections spread over the width
for i in 1 2 3 4 5; do
  x=$(( w * (2 * i - 1) / 10 )); y=$(( h - h / 30 ))
  adb shell input tap $x $y; sleep 6
  alive || { echo "the app closed after tapping section $i"; adb logcat -d > smoke/logcat.txt; exit 1; }
  shot "0$((i + 1))-section-$i"
done
# Adomi draws without any AI provider: open its section, type a request, send it, and wait for the
# engine to report the finished drawing (strokes and fills really laid on the canvas).
find_node() { # $1: attribute=value regex; prints the centre "x y" of the lowest matching node
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > smoke/ui.xml
  python3 - "$1" <<'PY'
import re, sys
xml = open("smoke/ui.xml", encoding="utf-8").read()
best = None
for node in re.findall(r"<node [^>]*>", xml):
    if not re.search(sys.argv[1], node):
        continue
    m = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if not m:
        continue
    x0, y0, x1, y1 = map(int, m.groups())
    c = ((x0 + x1) // 2, (y0 + y1) // 2)
    if best is None or c[1] > best[1]:
        best = c
print("" if best is None else f"{best[0]} {best[1]}")
PY
}
adb logcat -d > smoke/logcat-sections.txt
adb logcat -c
nav=$(find_node 'text="أدومي"')
if [ -z "$nav" ]; then echo "could not find the Adomi section"; shot 10-no-adomi; exit 1; fi
adb shell input tap $nav; sleep 4
field=$(find_node 'class="android.widget.EditText"')
if [ -z "$field" ]; then echo "could not find Adomi's text field"; shot 11-no-field; exit 1; fi
adb shell input tap $field; sleep 1
adb shell input text "draw%sa%scat%sand%sa%shouse%sin%sa%sgarden%sat%ssunset"; sleep 1
send=$(find_node 'content-desc="إرسال"')
if [ -z "$send" ]; then echo "could not find the send button"; shot 12-no-send; exit 1; fi
adb shell input tap $send
# بلا بطاقة: أدومي يفهم الطلب ويبدأ الرسم مباشرة (البطاقة لا تظهر إلا إذا طُلبت)
sleep 3
if [ -n "$(find_node 'content-desc="ابدأ الرسم"')" ]; then echo "the options card showed without being asked for"; shot 12-card-forced; exit 1; fi
shot 12-drawing-started
done_line=""
for i in $(seq 1 120); do
  sleep 5
  alive || { echo "the app closed while Adomi was drawing"; adb logcat -d > smoke/logcat.txt; exit 1; }
  done_line=$(adb logcat -d -s VELRO:I | grep -E "art (done|failed)" | tail -1)
  [ -n "$done_line" ] && break
done
shot 13-adomi-drawing
echo "Adomi offline drawing: ${done_line:-no result after 10 minutes}"
if [ -z "$done_line" ]; then
  # تشخيص في سجل المهمة نفسه (الملفات المرفقة لا تُقرأ دائماً): سطور أدومي، ونصوص الشاشة، والأخطاء
  echo "--- VELRO log lines ---"; adb logcat -d -s VELRO:V | tail -40
  echo "--- text on screen ---"; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -o 'text="[^"]*"' | grep -v 'text=""' | tail -30
  echo "--- errors ---"; adb logcat -d '*:E' | grep -iE "velro|tooncraft|AndroidRuntime|FATAL" | tail -30
fi
echo "$done_line" | grep -q "art done" || { adb logcat -d > smoke/logcat.txt; exit 1; }
echo "$done_line" | grep -qE "strokes=[1-9][0-9]* " || { echo "no strokes were laid"; exit 1; }
echo "$done_line" | grep -qE "fills=[1-9]" || { echo "no fills were laid"; exit 1; }

# تحريك إطاراً بإطار من الجملة نفسها: «أدومي يرقص فريم باي فريم» ← رقصة بـ8 إطارات، كل إطار وضعية مرسومة من جديد
adb logcat -d > smoke/logcat-still.txt
field=$(find_node 'class="android.widget.EditText"')
adb shell input tap $field; sleep 1
adb shell input text "draw%sadomi%sdancing%sframe%sby%sframe"; sleep 1
send=$(find_node 'content-desc="إرسال"'); adb shell input tap $send
sleep 3; shot 14-dance-started
anim_line=""
for i in $(seq 1 150); do
  sleep 5
  alive || { echo "the app closed while Adomi was animating"; adb logcat -d > smoke/logcat.txt; exit 1; }
  anim_line=$(adb logcat -d -s VELRO:I | grep -E "anim done|art failed" | tail -1)
  [ -n "$anim_line" ] && break
done
shot 15-adomi-animation
echo "Adomi frame-by-frame animation: ${anim_line:-no result after 12 minutes}"
if [ -z "$anim_line" ]; then echo "--- VELRO log lines ---"; adb logcat -d -s VELRO:V | tail -40; fi
echo "$anim_line" | grep -qE "anim done: frames=8 " || { adb logcat -d > smoke/logcat.txt; echo "the dance did not make 8 frames"; exit 1; }

adb logcat -d > smoke/logcat.txt
if cat smoke/logcat-sections.txt smoke/logcat.txt | grep -qE "Process: $pkg|>>> $pkg <<<|ANR in $pkg"; then
  cat smoke/logcat-sections.txt smoke/logcat.txt | grep -B 5 -A 25 -E "Process: $pkg|>>> $pkg <<<|ANR in $pkg" | head -80
  exit 1
fi
echo "VELRO opened, every bottom-bar position was tapped, and Adomi drew and animated offline without a crash"
