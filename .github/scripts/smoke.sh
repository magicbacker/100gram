#!/usr/bin/env bash
# 100gram smoke test: install, launch, capture crash. Author: Tool Exe.
set -x
PKG=org.hundredgram.android
mkdir -p smoke
adb install -r -g apk/*.apk 2>&1 | tee smoke/install.txt
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 15; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 40
adb shell pidof $PKG > smoke/pid.txt || echo "NOT RUNNING" > smoke/pid.txt
adb logcat -d -v threadtime > smoke/logcat.txt
adb logcat -d -b crash > smoke/crash.txt
adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png smoke/screen.png
echo "=== pid: $(cat smoke/pid.txt)"
echo "=== CRASH BUFFER"; cat smoke/crash.txt | head -150
echo "=== FATAL in logcat"; grep -n -A 60 "FATAL EXCEPTION" smoke/logcat.txt | head -200
echo "=== AndroidRuntime/100gram"; grep -E "AndroidRuntime|hundredgram|100gram" smoke/logcat.txt | head -80
RT=$(ls $ANDROID_HOME/cmdline-tools/*/bin/retrace 2>/dev/null | head -1)
if [ -f smoke/mapping.txt ] && [ -n "$RT" ]; then
  echo "=== RETRACED CRASH"; "$RT" smoke/mapping.txt smoke/crash.txt > smoke/crash-retraced.txt 2>&1; head -150 smoke/crash-retraced.txt
fi
echo "=== FIREBASE"; grep -E "FirebaseApp|Firebase-Installations|FirebaseMessaging|FCM|API key not valid" smoke/logcat.txt | head -20

# verdict: the app must be alive and must not have crashed
status=0
if grep -q "NOT RUNNING" smoke/pid.txt; then echo "::error::100gram is not running after launch"; status=1; fi
if grep -q "Process: $PKG" smoke/crash.txt || grep -A2 "FATAL EXCEPTION" smoke/logcat.txt | grep -q "Process: $PKG"; then
  echo "::error::100gram crashed (see smoke-logs artifact)"; status=1
fi
exit $status
