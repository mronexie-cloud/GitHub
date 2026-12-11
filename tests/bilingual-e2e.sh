#!/bin/bash
# Runs inside the Android emulator job: open a foreign page in 双语翻译 and check that translations appear; then try 划词翻译.
set -x
OUT=bilingual-e2e; mkdir -p $OUT
APK=bilingual/build/outputs/apk/debug/bilingual-debug.apk
adb wait-for-device; for i in 1 2 3 4 5; do adb install -r "$APK" && break; sleep 15; done
sleep 15
adb logcat -c
adb shell am start -a android.intent.action.VIEW -d "https://en.wikipedia.org/wiki/Malaysia" -n com.zlc.bilingual/.MainActivity
sleep 35
adb exec-out screencap -p > $OUT/1-page.png
for i in 2 3 4 5; do adb shell input swipe 100 450 100 150 300; sleep 6; adb exec-out screencap -p > $OUT/$i-scrolled.png; done
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > $OUT/ui.xml
echo "CJK characters on screen: $(python3 -c "import re;print(len(re.findall(r'[一-鿿]', open('$OUT/ui.xml',encoding='utf-8').read())))")"
grep -o 'text="[^"]*[一-龥][^"]*"' $OUT/ui.xml | head -15
adb shell am start -a android.intent.action.PROCESS_TEXT -t text/plain --es android.intent.extra.PROCESS_TEXT "'Good morning, how are you today?'" -n com.zlc.bilingual/.QuickTranslateActivity
sleep 10
adb exec-out screencap -p > $OUT/3-quick.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > $OUT/ui-quick.xml
grep -o 'text="[^"]*"' $OUT/ui-quick.xml | head -15
adb logcat -d > $OUT/logcat.txt
grep -E " BT |BTJS|AndroidRuntime: FATAL|FATAL EXCEPTION" -A2 $OUT/logcat.txt | head -80
