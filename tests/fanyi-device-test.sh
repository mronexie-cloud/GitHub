#!/bin/bash
# Runs the Burmese reading tests on the emulator: fanyi-device-test.sh <app.apk> <test.apk> <abi>
# Each native part runs in its own process first, so a crash names the part.
adb root; sleep 3; adb wait-for-device
adb install -r -g "$1"
adb install -r -g "$2"
adb logcat -c
run() {
  echo "--- $1"
  timeout "$2" adb shell am instrument -w -e class "com.gameocr.app.ocr.$1" \
    com.zlc.fanyi.debug.test/androidx.test.runner.AndroidJUnitRunner
}
{
  run MyanmarNativePartsTest#tesseractReadsBurmese 300
  run MyanmarNativePartsTest#detectorRuns 300
  run MyanmarNativePartsTest#mlKitChineseReadsLatinNextToBurmese 300
  run MyanmarOcrDeviceTest 1500
} 2>&1 | tee device-test.txt
adb pull /sdcard/Android/data/com.zlc.fanyi.debug/files/burmese-ocr.txt . || true
adb logcat -d | grep -E "BurmeseOcrTest|AndroidRuntime|DEBUG|tess|onnx|MyanmarOCR" | tail -4000 > device-logcat.txt
for t in $(adb shell ls /data/tombstones 2>/dev/null | grep -v pb | head -4); do adb shell "head -c 60000 /data/tombstones/$t" > "tombstone-$t.txt"; done
if [ "$3" = x86_64 ]; then
  ONE_APK=$1 PKG=com.zlc.fanyi.debug python3 tests/fanyi-screen.py pages.apk modes || true
fi
[ "$(grep -c '^OK' device-test.txt)" = 4 ]
