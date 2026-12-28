#!/usr/bin/env bash
# Runs the app on a virtual phone, then restarts it and updates the app for real.
APP=com.krys006.medicationalarm
RUN="$APP.test/androidx.test.runner.AndroidJUnitRunner"
# A virtual phone is slow for a while after it starts. Let it finish first.
# Its home screen sometimes freezes, and the "isn't responding" pop-up would cover the app.
# If our own app crashed or froze, the tests would still fail.
adb shell settings put global hide_error_dialogs 1
timeout 120 adb shell am wait-for-broadcast-idle > /dev/null 2>&1 || true
sleep 20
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
    adb shell dumpsys alarm > phone-out/alarms.txt
    if grep -A3 "Next alarm clock information" phone-out/alarms.txt | grep -qE "time: ?[1-9]"; then
      echo "OK: alarm is set after $1" | tee -a phone-out/restart.txt; return 0
    fi
    sleep 3
  done
  echo "FAILED: no alarm after $1" | tee -a phone-out/restart.txt; result=1
}
open_app() { adb shell am start -W -n $APP/.MainActivity; sleep 4; adb shell input keyevent HOME; sleep 2; }

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Repeats the tests that type and tap, when REPEAT is set, to find problems that only show sometimes.
for i in $(seq 1 "${REPEAT:-0}"); do
  adb shell pm clear $APP > /dev/null
  adb shell am instrument -w -e class "$APP.PhoneTest#firstRunThenAddingAMedicineSetsARealAlarm,$APP.PhoneTest#testAlarmRings" "$RUN" > phone-out/repeat-$i.txt
  if grep -q '^OK (' phone-out/repeat-$i.txt; then echo "repeat $i ok" | tee -a phone-out/repeat.txt; else
    echo "repeat $i FAILED: $(grep -m1 AssertionError phone-out/repeat-$i.txt)" | tee -a phone-out/repeat.txt; result=1; mkdir -p phone-out/repeat-$i
    adb pull /data/local/tmp/shots phone-out/repeat-$i/ > /dev/null; adb logcat -d -t 3000 > phone-out/repeat-$i/logcat.txt; fi
done
step before
# The test tool force-stops the app. Opening it is what a person would do.
open_app
alarm_is_set "adding a medicine"

# Restart with a PIN, so the phone is still locked when the alarm has to be set.
adb shell locksettings set-pin 1234
adb reboot; sleep 10; adb wait-for-device
for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done
adb shell dumpsys user | grep -m1 "State:" | tee -a phone-out/restart.txt
alarm_is_set "restarting the phone, before unlocking it"

adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 3
adb shell input text 1234; adb shell input keyevent ENTER; sleep 8
adb shell locksettings clear --old 1234
# Now the update people really get: from the last published version to this one.
OLD=old-version/app/build/outputs/apk
if [ -d "$OLD" ]; then
  adb uninstall $APP; adb uninstall $APP.test
  adb install "$OLD/debug/app-debug.apk"
  adb install "$OLD/androidTest/debug/app-debug-androidTest.apk"
  step before
  open_app
  alarm_is_set "adding a medicine in the old version"
  adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
fi
adb logcat -c
adb install -r app/build/outputs/apk/debug/app-debug.apk
# "Success" comes before Android has closed the old app and dropped its alarm. Wait for that,
# or this would find the old alarm and the data check would be cut off.
for i in $(seq 1 30); do adb logcat -d | grep -q "Force stopping $APP .*installPackageLI" && break; sleep 1; done
sleep 20
alarm_is_set "updating the app"
adb shell dumpsys package $APP | grep -m1 versionName | tee -a phone-out/restart.txt
step after
[ "$(grep -c '^OK (' phone-out/restart.txt)" = "$([ -d "$OLD" ] && echo 3 || echo 2)" ] || { echo "FAILED: data check" | tee -a phone-out/restart.txt; result=1; }
adb logcat -d -t 4000 > phone-out/logcat-restart.txt || true
exit $result
