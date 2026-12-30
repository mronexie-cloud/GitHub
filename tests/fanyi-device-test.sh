#!/bin/bash
# Runs the Burmese reading test on the emulator: fanyi-device-test.sh <app.apk> <test.apk>
adb install -r -g "$1"
adb install -r -g "$2"
adb logcat -c
timeout 2400 adb shell am instrument -w -e class com.gameocr.app.ocr.MyanmarOcrDeviceTest \
  com.zlc.fanyi.debug.test/androidx.test.runner.AndroidJUnitRunner | tee device-test.txt
adb pull /sdcard/Android/data/com.zlc.fanyi.debug/files/burmese-ocr.txt . || true
adb logcat -d | grep -E "BurmeseOcrTest|AndroidRuntime|DEBUG|tess|onnx|MyanmarOCR" | tail -3000 > device-logcat.txt
grep -q "^OK" device-test.txt
