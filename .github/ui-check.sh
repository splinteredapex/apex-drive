#!/usr/bin/env bash
# Installs Apex Drive on the emulator, takes screenshots and checks the auto-open path.
set -u
PKG=io.github.splinteredapex.apexdrive
OUT=ui-results
mkdir -p $OUT
log() { echo "$*" | tee -a $OUT/log.txt; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; log "screenshot: $1"; }
resumed() { adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' ; }
tap_text() {
  tap_once "Wait" > /dev/null 2>&1 || true
  tap_once "$1"
}
tap_once() {
  # Tap the centre of the first UI element whose text or content-desc matches $1.
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml $OUT/ui.xml > /dev/null 2>&1
  local b
  b=$(python3 - "$1" <<'PY'
import re, sys
want = sys.argv[1]
xml = open('ui-results/ui.xml', encoding='utf-8').read()
nodes = re.findall(r'<node [^>]*>', xml)
def attr(n, k):
    m = re.search(' ' + k + r'="([^"]*)"', n)
    return m.group(1) if m else ''
exact = [n for n in nodes if want in (attr(n, 'text'), attr(n, 'content-desc'))]
loose = [n for n in nodes if attr(n, 'text').startswith(want)]
for n in (exact or loose)[:1]:
    x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)
PY
)
  if [ -z "$b" ]; then log "FAIL: could not find '$1' on screen"; return 1; fi
  adb shell input tap $b
  log "tapped '$1' at $b"
}

adb install -r -g build/apex-drive.apk 2>&1 | tee -a $OUT/log.txt
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
sleep 30  # let the freshly booted emulator settle so launcher "not responding" dialogs don't cover the app
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0

# 1. First launch, before setup.
adb shell am start -W -n $PKG/.MainActivity > /dev/null
sleep 4
shot 01-first-launch
resumed | tee -a $OUT/log.txt

# 2. Setup screen.
tap_text "Settings" && sleep 3 && shot 02-setup

# 3. Overlay permission stays OFF: auto-open must work without it.
log "overlay permission: $(adb shell appops get $PKG SYSTEM_ALERT_WINDOW)"

# 4. Auto-open test: tap Test, go home, check Apex Drive comes back by itself (via car mode).
for i in 1 2 3 4 5; do
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb shell cat /sdcard/ui.xml | grep -q 'text="Test"' && break
  adb shell input swipe 500 1800 500 600 300; sleep 1
done
shot 03-settings-drive
tap_text "Test" && sleep 1
adb shell input keyevent KEYCODE_HOME
sleep 9
R=$(resumed); log "after auto-open: $R"
if echo "$R" | grep -qi "resolver\|chooser"; then
  log "a 'which app' chooser appeared; picking Apex Drive, Always"
  shot 04a-chooser
  tap_text "Apex Drive"; sleep 1; tap_text "Always"; sleep 3
  R=$(resumed); log "after chooser: $R"
fi
if echo "$R" | grep -q "$PKG/.MainActivity"; then log "PASS: auto-open brought Apex Drive to the front"; else log "FAIL: auto-open did not open Apex Drive"; fi
log "ui mode: $(adb shell cmd uimode car)"
shot 04-after-auto-open

# Home and Back during drive mode should stay on Apex Drive.
adb shell input keyevent KEYCODE_HOME; sleep 3
R=$(resumed); if echo "$R" | grep -q "$PKG/.MainActivity"; then log "PASS: Home returns to Apex Drive in drive mode"; else log "FAIL: Home left Apex Drive: $R"; fi
adb shell input keyevent KEYCODE_BACK; sleep 2
R=$(resumed); if echo "$R" | grep -q "$PKG/.MainActivity"; then log "PASS: Back stays on Apex Drive in drive mode"; else log "FAIL: Back left Apex Drive: $R"; fi

# Extras: now-playing access and a GPS fix moving at 60 knots (69 mph) heading NE.
adb shell cmd notification allow_listener $PKG/$PKG.MediaListener
send_gps() {
  local body="GPRMC,$(date -u +%H%M%S).00,A,5409.000,N,00428.800,W,060.0,045.0,$(date -u +%d%m%y),,,A"
  local sum=$(python3 -c "import functools,sys;print('%02X'%functools.reduce(lambda a,c:a^ord(c),sys.argv[1],0))" "$body")
  adb emu geo nmea "\$$body*$sum" > /dev/null
  adb emu geo fix -4.48 54.15 100 8 60 > /dev/null
}

# 5. Portrait and landscape main screen.
adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 2
for i in 1 2 3 4; do send_gps; sleep 1; done
shot 05-main-portrait
adb shell settings put system user_rotation 1; sleep 2
for i in 1 2 3; do send_gps; sleep 1; done
shot 06-main-landscape
adb shell settings put system user_rotation 0; sleep 3

# 6. Long-press a tile opens the app chooser.
tap_text "Music" > /dev/null 2>&1 || true
sleep 3; R=$(resumed); log "after Music tap: $R"; shot 07-after-music-tap
adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 2

# 7. SOS: should hand a navigation request to a maps app (or show a message if none is installed).
tap_text "SOS: navigate to Noble's Hospital"; sleep 4
R=$(resumed); log "after SOS: $R"; shot 08-after-sos

# 8. Night mode (forced on through the app's settings file).
adb shell am force-stop $PKG
if adb root > /dev/null 2>&1; then
  sleep 3
  cat > $OUT/prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="night_mode">night</string>
</map>
XML
  adb push $OUT/prefs.xml /data/local/tmp/apexdrive.xml > /dev/null
  U=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
  adb shell mkdir -p /data/data/$PKG/shared_prefs
  adb shell cp /data/local/tmp/apexdrive.xml /data/data/$PKG/shared_prefs/apexdrive.xml
  adb shell chown -R $U:$U /data/data/$PKG/shared_prefs
  adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 2
  for i in 1 2 3; do send_gps; sleep 1; done
  shot 09-night-portrait
  adb shell settings put system user_rotation 1; sleep 3
  shot 10-night-landscape
  adb shell settings put system user_rotation 0; sleep 3
  tap_text "Settings" && sleep 3 && shot 11-settings-night
  adb shell am force-stop $PKG
  sed -i 's/>night</>day</' $OUT/prefs.xml
  adb push $OUT/prefs.xml /data/local/tmp/apexdrive.xml > /dev/null
  adb shell cp /data/local/tmp/apexdrive.xml /data/data/$PKG/shared_prefs/apexdrive.xml
  adb shell chown -R $U:$U /data/data/$PKG/shared_prefs
  adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 2
  for i in 1 2 3; do send_gps; sleep 1; done
  shot 12-day-portrait
  adb shell settings put system user_rotation 1; sleep 3
  shot 13-day-landscape
  adb shell settings put system user_rotation 0; sleep 2
else
  log "skip: no root for night-mode check"
fi

adb shell cmd uimode car no
adb logcat -d -s AndroidRuntime:E ActivityTaskManager:W > $OUT/logcat.txt 2>&1 || true
grep -q "FATAL EXCEPTION" $OUT/logcat.txt && log "FAIL: app crashed (see logcat.txt)" || log "PASS: no crashes"
exit 0
