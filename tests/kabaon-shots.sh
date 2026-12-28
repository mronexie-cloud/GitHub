#!/bin/bash
# Opens each screen of the native 卡包 test build in the emulator and takes a screenshot.
set -x
adb wait-for-device
adb shell wm size 1264x2780
adb shell wm density 492
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
APK=$(ls kabaon/build/outputs/apk/preview/debug/*.apk | head -1)
adb install -r "$APK" || { echo "install failed"; exit 1; }
mkdir -p kabaon-shots
adb shell wm size > kabaon-shots/screen.txt; adb shell wm density >> kabaon-shots/screen.txt
for th in dark light; do
  for s in home cards wall pile detail ledger record addcard settings add; do
    if [ "$th" = light ]; then case $s in home|cards|detail|record) ;; *) continue ;; esac; fi
    adb shell am force-stop com.zlc.kabao.preview
    adb shell am start -W -n com.zlc.kabao.preview/com.zlc.kabao.nat.MainActivity --es shot "$s" --es theme "$th"
    sleep 6
    adb exec-out screencap -p > "kabaon-shots/${th}-${s}.png"
    if [ "$s" = detail ] || [ "$s" = home ] || [ "$s" = ledger ]; then
      adb shell input swipe 630 1500 630 400 400; sleep 2
      adb exec-out screencap -p > "kabaon-shots/${th}-${s}-down.png"
    fi
  done
done
for s in longhome longcards; do
  adb shell am force-stop com.zlc.kabao.preview
  adb shell am start -W -n com.zlc.kabao.preview/com.zlc.kabao.nat.MainActivity --es shot "$s" --es theme dark
  sleep 6
  adb exec-out screencap -p > "kabaon-shots/dark-${s}.png"
  adb shell input swipe 630 1500 630 400 400; sleep 2
  adb exec-out screencap -p > "kabaon-shots/dark-${s}-down.png"
done
adb logcat -d -t 400 > kabaon-shots/logcat.txt || true
ls -l kabaon-shots
