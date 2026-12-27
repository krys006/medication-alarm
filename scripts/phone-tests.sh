#!/usr/bin/env bash
# Runs the app on a virtual phone, then restarts it and updates the app for real.
APP=com.krys006.medicationalarm
RUN="$APP.test/androidx.test.runner.AndroidJUnitRunner"
adb logcat -c
./gradlew connectedDebugAndroidTest
result=$?
mkdir -p phone-out
adb pull /data/local/tmp/shots phone-out/ || true
adb logcat -d -t 9000 > phone-out/logcat.txt || true
cp -r app/build/outputs/androidTest-results/connected phone-out/results || true

step() { adb shell am instrument -w -e class $APP.RestartSteps -e step "$1" "$RUN" | tee -a phone-out/restart.txt | tail -4; }
alarm_is_set() {
  for i in $(seq 1 40); do
    if adb shell dumpsys alarm | grep -q "$APP.RING"; then echo "OK: alarm is set after $1" | tee -a phone-out/restart.txt; return 0; fi
    sleep 3
  done
  echo "FAILED: no alarm after $1" | tee -a phone-out/restart.txt; result=1
}
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
step before
alarm_is_set "adding a medicine"
adb reboot; sleep 10; adb wait-for-device
for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done
alarm_is_set "restarting the phone"
adb install -r app/build/outputs/apk/debug/app-debug.apk
alarm_is_set "updating the app"
step after
[ "$(grep -c '^OK (' phone-out/restart.txt)" = 2 ] || { echo "FAILED: data check"; result=1; }
exit $result
