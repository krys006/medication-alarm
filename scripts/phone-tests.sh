#!/usr/bin/env bash
# Runs the phone tests, then collects the screenshots even if a test failed.
adb logcat -c
./gradlew connectedDebugAndroidTest
result=$?
mkdir -p phone-out
adb pull /data/local/tmp/shots phone-out/ || true
adb logcat -d -t 6000 > phone-out/logcat.txt || true
cp -r app/build/outputs/androidTest-results/connected phone-out/results || true
exit $result
