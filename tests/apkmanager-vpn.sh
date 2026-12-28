#!/bin/bash
# Runs inside the Android emulator job: turn on APK管家's ad-block from its own screen (like a user) and check that names still resolve.
set -x
OUT=apkmanager-e2e; mkdir -p $OUT
APK=apkmanager/build/outputs/apk/debug/apkmanager-debug.apk
adb install -r "$APK"
adb shell appops set com.zlc.apkmanager ACTIVATE_VPN allow
probe() { for h in example.com www.google.com www.baidu.com; do echo "== $1 $h"; adb shell ping -c 1 -W 5 $h 2>&1 | head -2; done; }
tap() { # tap the first on-screen element whose text contains $1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > $OUT/ui.xml
  b=$(python3 - "$1" <<'PY'
import re,sys
x=open("apkmanager-e2e/ui.xml",encoding="utf-8").read()
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    t=re.search(r'text="([^"]*)"',n).group(1)
    if sys.argv[1] in t:
        a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()); print((a+c)//2,(b+d)//2); break
PY
)
  echo "tap '$1' at $b"; [ -n "$b" ] && adb shell input tap $b
}
probe before 2>&1 | tee $OUT/before.txt
adb logcat -c
sleep 20; probe ready; adb shell am start -n com.zlc.apkmanager/.MainActivity; sleep 10
adb exec-out screencap -p > $OUT/1-list.png
tap "一键去广告"; sleep 4
adb exec-out screencap -p > $OUT/2-adblock.png
tap "一键开启"; sleep 4
adb exec-out screencap -p > $OUT/3-after-tap.png
tap "确定"; tap "OK"; sleep 6
adb exec-out screencap -p > $OUT/4-on.png
adb shell dumpsys connectivity > $OUT/connectivity.txt 2>&1
grep -c "VPN CONNECTED" $OUT/connectivity.txt
grep -o "InterfaceName: tun[^]]*]" $OUT/connectivity.txt | head
probe after 2>&1 | tee $OUT/after.txt
sleep 2
adb logcat -d > $OUT/logcat.txt
grep -E " AdBlock|AndroidRuntime|FATAL" $OUT/logcat.txt | head -100
