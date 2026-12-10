#!/bin/bash
# Emulator smoke test: install, become HOME, drive gestures, screenshot, collect crashes.
set -x
OUT=dist/device; mkdir -p "$OUT"
APK=app/build/outputs/apk/release/app-release.apk
PKG=com.crimson.launcher
adb wait-for-device
adb shell getprop ro.build.version.release > "$OUT/android-version.txt"
if ! adb install -r "$APK" > "$OUT/install.txt" 2>&1; then echo "INSTALL FAILED" > "$OUT/result.txt"; exit 0; fi
adb shell cmd role add-role-holder android.app.role.HOME $PKG 0 >> "$OUT/install.txt" 2>&1
adb shell cmd package set-home-activity $PKG/.MainActivity >> "$OUT/install.txt" 2>&1
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //' | tr -d '\r'); W=${SIZE%x*}; H=${SIZE#*x}; CX=$((W/2))
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 2; }
tap_text() {  # tap the centre of the first UI node whose text starts with $1
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
  python3 - "$1" "${2:-tap}" <<'PY'
import re,sys,subprocess,xml.etree.ElementTree as E
want=sys.argv[1].lower(); mode=sys.argv[2]
try: root=E.parse('/tmp/ui.xml').getroot()
except Exception as e: print('NO DUMP',e); sys.exit(0)
for n in root.iter('node'):
  t=(n.get('text') or n.get('content-desc') or '').lower()
  if t.startswith(want):
    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); x=(x1+x2)//2; y=(y1+y2)//2
    cmd=['adb','shell','input','swipe',str(x),str(y),str(x),str(y),'1200'] if mode=='long' else ['adb','shell','input','tap',str(x),str(y)]
    subprocess.run(cmd); print('HIT',t,x,y); break
else: print('MISS',want)
PY
  sleep 2
}
adb shell dumpsys activity activities | grep -m2 -E "topResumedActivity|ResumedActivity" > "$OUT/top-activity.txt"
shot 01-home
adb shell input swipe $CX $((H*60/100)) $CX $((H*25/100)) 220; sleep 3; shot 02-drawer
back
adb shell input swipe $CX $((H*30/100)) $CX $((H*62/100)) 220; sleep 3
adb shell input text "find%sbanking"; sleep 2; shot 03-command
back; back
adb shell input swipe $((W*82/100)) $((H*50/100)) $((W*18/100)) $((H*50/100)) 220; sleep 3; shot 04-dashboard
back
adb shell input swipe $((W*18/100)) $((H*50/100)) $((W*82/100)) $((H*50/100)) 220; sleep 3; shot 05-favourites
back
# UiAutomator needs an idle UI: battery saver pauses Crimson's animations (also tests that path).
adb shell settings put global low_power 1; sleep 3
shot 06-home-battery-saver
tap_text "apps"; sleep 2
tap_text "settings" long; shot 07-app-menu
tap_text "pin to home"; sleep 2
back; sleep 2; shot 08-home-pinned
tap_text "cfg"; sleep 3; shot 09-settings
tap_text "neural"; sleep 2; shot 10-theme-cyan
tap_text "crimson red"; sleep 1
back
adb shell settings put global low_power 0
adb shell input keyevent KEYCODE_HOME; sleep 3
# Process recreation: kill and come back.
adb shell am kill $PKG; adb shell input keyevent KEYCODE_HOME; sleep 6; shot 11-after-restart
adb logcat -d -b crash > "$OUT/crash-log.txt"
adb logcat -d | grep -iE "AndroidRuntime|FATAL|ANR in|$PKG" | tail -n 150 > "$OUT/logcat.txt"
adb shell dumpsys gfxinfo $PKG | head -n 24 > "$OUT/gfxinfo-emulator.txt"
if [ -s "$OUT/crash-log.txt" ] && grep -q "$PKG" "$OUT/crash-log.txt"; then echo "CRASH DETECTED" > "$OUT/result.txt"; else echo "NO CRASHES" > "$OUT/result.txt"; fi
adb shell pidof $PKG >> "$OUT/result.txt" || echo "process not running" >> "$OUT/result.txt"
exit 0
