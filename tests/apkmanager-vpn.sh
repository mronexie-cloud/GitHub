#!/bin/bash
# Runs inside the Android emulator job: turn on APK管家's ad-block VPN and check that domain names still resolve.
set -x
OUT=apkmanager-e2e; mkdir -p $OUT
APK=apkmanager/build/outputs/apk/debug/apkmanager-debug.apk
adb root; sleep 5; adb wait-for-device
adb install -r -g "$APK"
adb shell appops set com.zlc.apkmanager ACTIVATE_VPN allow
probe() { for h in example.com www.google.com www.baidu.com; do echo "== $1 $h"; adb shell ping -c 1 -W 5 $h 2>&1 | head -2; done; }
probe before 2>&1 | tee $OUT/before.txt
adb logcat -c
adb shell am start -n com.zlc.apkmanager/.MainActivity; sleep 8
adb shell am startservice -n com.zlc.apkmanager/.AdBlockVpnService
sleep 8
adb shell dumpsys connectivity > $OUT/connectivity.txt 2>&1
grep -n -i "VPN" $OUT/connectivity.txt | head -30
probe after 2>&1 | tee $OUT/after.txt
sleep 3
adb logcat -d > $OUT/logcat.txt
grep -E "AdBlock|DnsResolver|resolv" $OUT/logcat.txt | tail -150 | tee $OUT/adblock.txt
grep -E "AndroidRuntime|FATAL" -A20 $OUT/logcat.txt | head -60
