#!/bin/bash
# Heavy test of the water reminder on a real Android 13 system (emulator):
# app closed, process killed, screen off, phone forced into deep sleep (Doze).
set -u
PKG=com.mission90.tracker
OUT=reminder-test.txt
: > $OUT
say() { echo "$@" | tee -a $OUT; }

adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
adb install -r -g dist/Mission90-debug.apk | tee -a $OUT
adb shell cmd deviceidle enable >/dev/null 2>&1

write_prefs() {   # $1 = minutes between reminders
  cat > /tmp/w.xml <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="enabled" value="true" />
    <int name="interval" value="$1" />
    <int name="start" value="0" />
    <int name="end" value="0" />
    <boolean name="voice" value="false" />
    <int name="repeat_sec" value="5" />
    <long name="next" value="0" />
    <boolean name="pending" value="false" />
</map>
EOF
  adb shell am force-stop $PKG
  adb push /tmp/w.xml /data/local/tmp/w.xml >/dev/null
  adb shell chmod 644 /data/local/tmp/w.xml
  adb shell "run-as $PKG mkdir -p shared_prefs"
  adb shell "run-as $PKG cp /data/local/tmp/w.xml shared_prefs/mission90_water.xml"
}

prefs_dump() { adb shell "run-as $PKG cat shared_prefs/mission90_water.xml"; }
next_at() { prefs_dump | grep 'name="next"' | sed -E 's/.*value="([0-9]+)".*/\1/'; }

deep_sleep() {
  adb shell svc power stayon false
  adb shell dumpsys battery unplug
  adb shell input keyevent KEYCODE_SLEEP
  sleep 2
  adb shell dumpsys power | grep -q "mWakefulness=Awake" && adb shell input keyevent KEYCODE_POWER
  sleep 2
  adb shell dumpsys deviceidle enable deep >/dev/null
  adb shell dumpsys deviceidle force-idle deep | tee -a $OUT
  for k in 1 2 3 4 5 6; do adb shell dumpsys deviceidle step deep >/dev/null; done
  say "Deep sleep state: $(adb shell dumpsys deviceidle get deep | tr -d '\r')  screen: $(adb shell dumpsys power | grep -o 'mWakefulness=[A-Za-z]*')"
}

wake_up() {
  adb shell dumpsys deviceidle unforce >/dev/null
  adb shell dumpsys battery reset >/dev/null
  adb shell input keyevent KEYCODE_WAKEUP
}

run_case() {   # $1 = name, $2 = minutes, $3 = kill process (yes/no)
  local name=$1 mins=$2 kill=$3
  say ""
  say "===== $name: every $mins min, kill process=$kill, screen off, deep sleep ====="
  wake_up
  write_prefs $mins
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null
  sleep 10
  local next; next=$(next_at)
  local now; now=$(adb shell date +%s | tr -d '\r')
  if [ -z "$next" ] || [ "$next" = "0" ]; then say "FAIL: nothing was planned"; return; fi
  local wait=$(( next/1000 - now ))
  say "Planned in ${wait}s (device time $(adb shell date +%H:%M:%S | tr -d '\r'))"
  adb shell dumpsys alarm | grep -c "$PKG" | xargs -I{} say "Alarms registered for app: {}"
  adb shell input keyevent KEYCODE_HOME
  sleep 3
  local pid; pid=$(adb shell pidof $PKG | tr -d '\r')
  if [ "$kill" = "yes" ]; then
    say "Killing app process $pid (like vivo / low memory)"
    adb shell kill -9 $pid
    sleep 2
  elif [ "$kill" = "freeze" ]; then
    say "Freezing app process $pid (like vivo background freeze)"
    adb shell kill -STOP $pid
  fi
  deep_sleep
  sleep $(( wait + 75 ))
  local notif; notif=$(adb shell dumpsys notification --noredact | grep -c "id=9001")
  local rang; rang=$(prefs_dump | grep -o "Rang[^&<]*" | head -1)
  say "First 'Rang' line: ${rang:-none}"
  say "Reminder notification showing: $notif"
  say "--- reminder log ---"
  prefs_dump | sed -n '/name="log"/,/<\/string>/p' | head -20 | tee -a $OUT >/dev/null
  if [ "$notif" -ge 1 ] && [ -n "$rang" ]; then say "RESULT $name: PASS ($rang)"; else say "RESULT $name: FAIL"; fi
  [ "$kill" = "freeze" ] && adb shell kill -CONT $pid 2>/dev/null
  wake_up
}

run_case "A" 10 yes
run_case "B" 13 no
run_case "D" 7 freeze

say ""
say "===== C: what a FORCE STOP does (vivo 'clean all' can do this) ====="
write_prefs 10
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 8
say "Water alarms before force stop: $(adb shell dumpsys alarm | grep -c WATER_FIRE)"
adb shell am force-stop $PKG
sleep 2
say "Water alarms after force stop:  $(adb shell dumpsys alarm | grep -c WATER_FIRE)  (0 = Android cancelled them; nothing can ring until the app is opened)"
exit 0
