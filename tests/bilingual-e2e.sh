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
# 必应翻译：把设置改成必应再划词翻译一次
adb shell input keyevent 4; sleep 2
adb shell am force-stop com.zlc.bilingual
printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n    <string name="engine">BING</string>\n</map>\n' > $OUT/settings.xml
adb push $OUT/settings.xml /data/local/tmp/settings.xml
adb shell run-as com.zlc.bilingual mkdir -p shared_prefs
adb shell run-as com.zlc.bilingual cp /data/local/tmp/settings.xml shared_prefs/settings.xml
adb logcat -c
adb shell am start -a android.intent.action.PROCESS_TEXT -t text/plain --es android.intent.extra.PROCESS_TEXT "'The weather is lovely today, let us go to the beach.'" -n com.zlc.bilingual/.QuickTranslateActivity
sleep 12
adb exec-out screencap -p > $OUT/6-bing.png
adb logcat -d | grep -E " BT " | head -20

# 界面截图：手机尺寸下，每个页面浅色、深色各一张
PKG=com.zlc.bilingual
adb shell am force-stop $PKG
adb shell wm size 1080x2280; adb shell wm density 440; sleep 3
shot() { adb exec-out screencap -p > "$OUT/ui-$1.png"; }
tap() { # 点屏幕上写着这几个字（或按钮说明）的地方
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull -q /sdcard/ui.xml $OUT/tap.xml >/dev/null 2>&1
  local xy; xy=$(python3 - "$1" $OUT/tap.xml <<'PY'
import re,sys
hits=[m for m in re.findall(r'<node[^>]*>', open(sys.argv[2],encoding='utf-8').read()) if f'text="{sys.argv[1]}"' in m or f'content-desc="{sys.argv[1]}"' in m]
if hits:
    a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',hits[-1]).groups()); print((a+c)//2,(b+d)//2)
PY
)
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "UI: '$1' not found"; fi
}
for T in light dark; do
  [ $T = dark ] && adb shell cmd uimode night yes || adb shell cmd uimode night no
  sleep 2; adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity; sleep 8; shot home-$T
  tap "文本翻译"; sleep 2; shot text-empty-$T
  tap "输入或粘贴要翻译的文字"; adb shell input tap 540 700; sleep 2; adb shell input text "Good%smorning,%show%sare%syou%stoday?"; sleep 6; adb shell input keyevent 111; sleep 2; shot text-$T
  tap "自动检测"; sleep 2; shot langs-$T; adb shell input keyevent 4; sleep 2
  tap "设置"; sleep 2; shot settings-$T
  adb shell input swipe 540 1500 540 300 300; sleep 2; shot settings2-$T
  tap "网页翻译"; sleep 2
  adb shell am start -a android.intent.action.VIEW -d "https://en.wikipedia.org/wiki/Malaysia" -n $PKG/.MainActivity; sleep 25; shot page-$T
  tap "显示原文"; sleep 3; shot page-off-$T
  adb shell am start -a android.intent.action.PROCESS_TEXT -t text/plain --es android.intent.extra.PROCESS_TEXT "'Good morning, how are you today?'" --ez android.intent.extra.PROCESS_TEXT_READONLY false -n $PKG/.QuickTranslateActivity; sleep 8; shot quick-$T
  adb shell input keyevent 4; sleep 1
done
adb logcat -d | grep -E "FATAL EXCEPTION" -A12 | head -60
adb shell cmd uimode night no; adb shell wm size reset; adb shell wm density reset
rm -f $OUT/tap.xml
