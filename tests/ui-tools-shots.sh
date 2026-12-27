#!/bin/bash
# Pictures of the five redesigned tools on an emulator, light and dark.
set -x
O=ui-shots; mkdir -p $O
shot() { adb exec-out screencap -p > $O/$1.png; }
for m in subs wallet music pdfeditor; do adb install -r -g $m/build/outputs/apk/debug/$m-debug.apk; done
adb install -r -g downloader/build/outputs/apk/debug/downloader-x86_64-debug.apk
for p in subs wallet vdl music pdfeditor; do adb shell cmd locale set-app-locales com.zlc.$p --locales zh-TW; done
adb logcat -c
for n in no yes; do
  adb shell cmd uimode night $n; sleep 2
  for p in subs wallet music pdfeditor vdl; do
    adb shell am force-stop com.zlc.$p
    adb shell am start -W -n com.zlc.$p/.MainActivity; sleep 9; shot $p-$n
    if [ $p = wallet ]; then
      adb shell am start -W -n com.zlc.wallet/.UnlockActivity; sleep 4; shot unlock-$n; adb shell input keyevent 4; adb shell input keyevent 4
      adb shell am start -W -n com.zlc.wallet/.PreviewActivity; sleep 2; shot autofill-$n
    fi
    if [ $p = vdl ]; then
      adb shell am start -W -n com.zlc.vdl/.GrabActivity --es reqId r --es id 7300000000000000000 --es url https://www.douyin.com/video/7300000000000000000; sleep 3; shot grab-$n; adb shell input keyevent 4; sleep 1
      adb shell am start -W -n com.zlc.vdl/.LoginActivity --es platform bili; sleep 8; shot login-$n
    fi
    adb shell input keyevent 3
  done
done
adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime|chromium.*(Uncaught|ERROR:CONSOLE)" -A3 > $O/log.txt || true
exit 0
