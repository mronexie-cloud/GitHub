#!/bin/bash
# Runs inside the Android emulator: opens 耳机翻译's web and native screens, light and dark, and takes pictures.
set -x
OUT=earbuds-shots; mkdir -p $OUT; PKG=com.zlc.earbuds
adb wait-for-device; for i in 1 2 3 4 5; do adb install -r earbuds.apk && break; sleep 15; done
for p in RECORD_AUDIO BLUETOOTH_CONNECT POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell wm size 1080x2280; adb shell wm density 440; sleep 5
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
tap() { # the page's texts can take a few looks to show up in the dump
  for n in 1 2 3 4 5; do tap1 "$1" && return; sleep 3; done; echo "UI: '$1' not found"
}
tap1() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull -q /sdcard/ui.xml $OUT/tap.xml >/dev/null 2>&1
  local xy; xy=$(python3 - "$1" $OUT/tap.xml <<'PY'
import re,sys
hits=[m for m in re.findall(r'<node[^>]*>', open(sys.argv[2],encoding='utf-8').read()) if re.search(r'(text|content-desc)="(%s)"'%sys.argv[1], m)]
if hits:
    a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',hits[-1]).groups()); print((a+c)//2,(b+d)//2)
PY
)
  if [ -n "$xy" ]; then adb shell input tap $xy; else return 1; fi
}
adb logcat -c
for T in light dark; do
  # the first switch happens while the app is open: colours must follow without a restart
  [ $T = light ] && { adb shell cmd uimode night no; adb shell am start -n $PKG/.MainActivity; sleep 12; } || { adb shell cmd uimode night yes; sleep 4; }
  shot app-$T
  adb shell am start -n $PKG/.VoiceCommandActivity; sleep 1; shot app-voice-$T; sleep 9
done
# a fresh emulator updates Play services in its first minutes, which closes every app that uses it
adb shell am force-stop $PKG; sleep 60; adb shell am start -W -n $PKG/.MainActivity; sleep 10; shot app-darkstart
adb shell am start -n $PKG/.MainActivity; sleep 3
tap "翻译"; sleep 2; shot app-translate
tap "视频同传.*"; sleep 2; adb shell input swipe 540 1700 540 500 300; sleep 2; shot app-moviesheet
tap "开始"; sleep 4; shot app-consent
tap "Start|Start now|Start recording"; sleep 3; shot app-subtitles
adb logcat -d | grep -E "FATAL EXCEPTION|chromium.*(Uncaught|Error)" -A12 | head -60
# why did the app leave the screen, if it did?
adb logcat -d | grep -iE "Killing|has died|obituary|Fatal signal|tombstone|DEBUG  *:|lowmemory|render.*(gone|crash)|ANR in|moveTaskToBack|KEYCODE_HOME|user_leave|wm_|START u0" | grep -vi "com.google.android.apps" | tail -80
adb shell dumpsys activity exit-info $PKG | head -60
rm -f $OUT/tap.xml
