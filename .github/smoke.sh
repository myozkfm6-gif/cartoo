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
adb logcat -d > smoke/logcat.txt
if grep -qE "Process: $pkg|>>> $pkg <<<|ANR in $pkg" smoke/logcat.txt; then
  grep -B 5 -A 25 -E "Process: $pkg|>>> $pkg <<<|ANR in $pkg" smoke/logcat.txt | head -80
  exit 1
fi
echo "VELRO opened and every bottom-bar position was tapped without a crash"
