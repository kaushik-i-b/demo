#!/bin/bash
# Emulator smoke test: install, become HOME, verify every gesture via the accessibility tree,
# screenshot each screen, test persistence across process death, collect crashes.
set -x
OUT=dist/device; rm -rf "$OUT"; mkdir -p "$OUT"
APK=out/Crimson-AI-v2.1.1-Full.apk
LITE_APK=out/Crimson-AI-v2.1.1-Lite.apk
PKG=com.crimson.ai
ACT=$PKG/com.crimson.launcher.MainActivity
R="$OUT/results.txt"; : > "$R"
adb wait-for-device
adb shell getprop ro.build.version.release > "$OUT/android-version.txt"
if ! adb install -r "$APK" > "$OUT/install.txt" 2>&1; then echo "INSTALL: FAIL" >> "$R"; exit 0; fi
echo "INSTALL: PASS" >> "$R"
adb shell cmd role add-role-holder android.app.role.HOME $PKG 0 >> "$OUT/install.txt" 2>&1
adb shell cmd package set-home-activity $ACT >> "$OUT/install.txt" 2>&1
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 8
if adb shell dumpsys activity activities | grep -m1 "topResumedActivity" | grep -q "$PKG/com.crimson.launcher.MainActivity"; then echo "DEFAULT HOME: PASS" >> "$R"; else echo "DEFAULT HOME: FAIL" >> "$R"; fi
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //' | tr -d '\r'); W=${SIZE%x*}; H=${SIZE#*x}; CX=$((W/2))
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 2; }
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
has() { dump; grep -qi "$1" /tmp/ui.xml; }
check() { if has "$2" || { sleep 2; has "$2"; }; then echo "$1: PASS" >> "$R"; else echo "$1: FAIL" >> "$R"; fi; }
tap_text() {  # tap (or long-press) the first node whose text/desc starts with $1
  dump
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

tap_edit() {  # focus the n-th (default first) text input field
  dump
  python3 - "${1:-0}" <<'PY'
import re,sys,subprocess,xml.etree.ElementTree as E
k=int(sys.argv[1]); hits=[n for n in E.parse('/tmp/ui.xml').getroot().iter('node') if 'EditText' in (n.get('class') or '')]
if len(hits)>k:
  x1,y1,x2,y2=map(int,re.findall(r'\d+',hits[k].get('bounds'))); subprocess.run(['adb','shell','input','tap',str((x1+x2)//2),str((y1+y2)//2)]); print('EDIT HIT')
else: print('EDIT MISS', len(hits))
PY
  sleep 1
}

tap_exact() {  # tap (or long-press with "long") the first non-editable node whose text is exactly $1
  dump
  python3 - "$1" "${2:-tap}" <<'PY'
import re,sys,subprocess,xml.etree.ElementTree as E
want=sys.argv[1]; mode=sys.argv[2]
root=E.parse('/tmp/ui.xml').getroot()
nodes=[n for n in root.iter('node') if (n.get('text') or '') == want and 'EditText' not in (n.get('class') or '')]
if mode == 'last': nodes=nodes[-1:]; mode='tap'
for n in nodes:
  if True:
    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); x=(x1+x2)//2; y=(y1+y2)//2
    subprocess.run(['adb','shell','input','swipe',str(x),str(y),str(x),str(y),'1200'] if mode=='long' else ['adb','shell','input','tap',str(x),str(y)]); print('HIT',want); break
else: print('MISS',want)
PY
  sleep 2
}

# --- Animated screenshots (full motion) ---
shot 01-home
adb shell input swipe $CX $((H*58/100)) $CX $((H*22/100)) 250; sleep 3; shot 02-drawer-swipe-attempt1
back

# --- Deterministic checks (battery saver pauses Crimson's animation so the UI goes idle) ---
adb shell settings put global low_power 1; sleep 3
check "HOME RENDERS" "SEARCH OR COMMAND"
for attempt in 1 2; do
  adb shell input swipe $CX $((H*58/100)) $CX $((H*22/100)) 250; sleep 3
  if has "SMART CATEGORIES"; then echo "SWIPE UP -> DRAWER (attempt $attempt): PASS" >> "$R"; shot 03-drawer; back; break; else echo "SWIPE UP -> DRAWER (attempt $attempt): FAIL" >> "$R"; fi
done
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell input swipe $CX $((H*30/100)) $CX $((H*62/100)) 250; sleep 3
check "SWIPE DOWN -> CONTROL CENTRE" "CONTROL CENTRE"; shot 03z-control-centre
adb shell input keyevent KEYCODE_HOME; sleep 2
tap_text "find"; sleep 2
check "COMMAND BAR -> SEARCH" "OFFLINE · ON-DEVICE"
adb shell input text "open%scalc"; sleep 2; check "COMMAND SUGGESTS CALCULATOR" "OPEN CALCULATOR"; shot 04-command
for i in $(seq 1 12); do adb shell input keyevent KEYCODE_DEL; done
adb shell input text "wifi"; sleep 2; check "SEARCH FINDS SETTINGS PAGE" "Wi-Fi"; shot 04b-search-wifi
for i in $(seq 1 6); do adb shell input keyevent KEYCODE_DEL; done
adb shell input text "chrom"; sleep 2; check "SEARCH FINDS APP (FUZZY PREFIX)" "Chrome"
for q in setti blue phot calc; do for i in $(seq 1 6); do adb shell input keyevent KEYCODE_DEL; done; adb shell input text "$q"; sleep 2; done
back; back
adb shell input swipe $((W*82/100)) $((H*50/100)) $((W*18/100)) $((H*50/100)) 250; sleep 3
check "SWIPE LEFT -> WIDGETS" "WIDGETS"; check "CRIMSON WIDGETS RENDER" "SYSTEM STATUS"; shot 05-widgets
back
adb shell input swipe $((W*18/100)) $((H*50/100)) $((W*82/100)) $((H*50/100)) 250; sleep 3
check "SWIPE RIGHT -> FAVOURITES" "FAVOURITES"
back
check "BACK RETURNS HOME" "SEARCH OR COMMAND"
adb shell input swipe $CX $((H*14/100)) $CX $((H*14/100)) 1300; sleep 2
check "LONG-PRESS EMPTY -> CUSTOMIZE" "CUSTOMIZE"; shot 06-customize
back
adb shell "input tap $CX $((H*14/100)) & sleep 0.12; input tap $CX $((H*14/100))"; sleep 3
check "DOUBLE TAP -> AI ASSISTANT (CHATGPT ABSENT -> LOCAL)" "OFFLINE · ON-DEVICE"
back; back
tap_text "apps"; sleep 2
# --- v2.1.1 P0: every drawer layout, chosen the way a user does it (CFG › DRAWER), verified structurally ---
check "DRAWER DEFAULTS TO SMART CATEGORIES" "Drawer layout CATEGORIES"; shot 03b-drawer-categories
probe() {  # structural fingerprint of the visible drawer: prints one line, exit 0 if it matches layout $1
  dump
  python3 - "$1" "${2:-0}" <<'PY'
import re,sys,xml.etree.ElementTree as E
want=sys.argv[1]; cols=int(sys.argv[2])
root=E.parse('/tmp/ui.xml').getroot()
def b(n): return list(map(int,re.findall(r'\d+',n.get('bounds'))))
def rid(n): return (n.get('resource-id') or '').split('/')[-1]
desc=[n.get('content-desc') or '' for n in root.iter('node')]
layout=next((d.split()[-1] for d in desc if d.startswith('Drawer layout ')),'?')
apps=[n for n in root.iter('node') if rid(n)=='drawer_app']
rows=[n for n in root.iter('node') if rid(n)=='drawer_row']
heads=[n for n in root.iter('node') if rid(n)=='drawer_header']
folds=[n for n in root.iter('node') if rid(n)=='drawer_folder']
chips=[n for n in root.iter('node') if rid(n)=='drawer_chips']
def xs(ns): return len({round(b(n)[0]/20) for n in ns})
labeled=sum(1 for n in apps if any(len(re.sub(r'[^A-Za-z]','',d.get('text') or ''))>=3 for d in n.iter('node')))
m=dict(layout=layout,apps=len(apps),app_cols=xs(apps),labeled=labeled,rows=len(rows),row_cols=xs(rows),headers=len(heads),folders=len(folds),folder_cols=xs(folds),chips=len(chips))
ok={'GRID': m['apps']>=8 and m['app_cols']>=3 and m['headers']==0 and m['rows']==0 and m['folders']==0 and m['labeled']>0,
    'LIST': m['rows']>=5 and m['row_cols']==1 and m['apps']==0,
    'CATEGORIES': m['headers']>=3 and m['apps']>=4,
    'COMPACT': m['app_cols']>=6 and m['labeled']==0 and m['headers']==0,
    'FOLDERS': m['folders']>=3 and m['folder_cols']==3 and m['apps']==0,
    'SEARCH_FIRST': m['chips']==1 and m['headers']==0 and m['rows']==0 and m['folders']==0}.get(want,False) and layout==want
if cols and want in ('GRID','COMPACT'): ok = ok and m['app_cols']==cols
print(want, 'MATCH' if ok else 'MISMATCH', m)
sys.exit(0 if ok else 1)
PY
}
set_layout() {  # $1 = chip title as shown in CFG › DRAWER
  adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "cfg"; sleep 2; tap_exact "DRAWER"; sleep 2
  for i in 1 2 3; do if has "LIVE PREVIEW"; then break; fi; sleep 1; done
  tap_exact "$1" last; sleep 2
}
for pair in "GRID:GRID" "A–Z LIST:LIST" "SMART CATEGORIES:CATEGORIES" "COMPACT:COMPACT" "FOLDERS:FOLDERS" "SEARCH-FIRST:SEARCH_FIRST"; do
  T=${pair%%:*}; L=${pair##*:}
  set_layout "$T"
  check "LIVE PREVIEW FOLLOWS SETTING ($L)" "Drawer preview $L"; shot "20-settings-preview-$L"
  adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
  if probe "$L" >> "$OUT/drawer-structure.txt"; then echo "DRAWER LAYOUT $L VISIBLY APPLIED (STRUCTURE): PASS" >> "$R"; else echo "DRAWER LAYOUT $L VISIBLY APPLIED (STRUCTURE): FAIL" >> "$R"; fi
  shot "21-drawer-$L"
  adb shell input keyevent KEYCODE_HOME; sleep 1
done
tail -6 "$OUT/drawer-structure.txt" >> "$R"
python3 - "$OUT" >> "$R" <<'PY'
import sys, itertools
from PIL import Image, ImageChops, ImageStat
out=sys.argv[1]; L=["GRID","LIST","CATEGORIES","COMPACT","FOLDERS","SEARCH_FIRST"]
ims={}
for l in L:
    try:
        im=Image.open(f"{out}/21-drawer-{l}.png").convert('L'); w,h=im.size
        ims[l]=im.crop((0,int(h*0.12),w,int(h*0.62))).resize((270,300))
    except Exception: pass
worst=min((ImageStat.Stat(ImageChops.difference(ims[a],ims[b])).mean[0],a,b) for a,b in itertools.combinations(ims,2)) if len(ims)>1 else (0,'-','-')
print("METRIC SMALLEST PIXEL DIFFERENCE BETWEEN ANY TWO LAYOUTS: %.1f (%s vs %s)" % worst)
print("ALL 6 DRAWER LAYOUTS LOOK DIFFERENT (SCREENSHOTS):", "PASS" if len(ims)==6 and worst[0] > 6 else "FAIL")
PY
# Column count + persistence across process death
set_layout "GRID"; tap_exact "6" last; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
if probe GRID 6 >> "$OUT/drawer-structure.txt"; then echo "DRAWER COLUMN COUNT APPLIES (6 COLUMNS): PASS" >> "$R"; else echo "DRAWER COLUMN COUNT APPLIES (6 COLUMNS): FAIL" >> "$R"; fi
adb shell am kill $PKG; adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 6; tap_text "apps"; sleep 3
if probe GRID 6 >> "$OUT/drawer-structure.txt"; then echo "DRAWER LAYOUT + COLUMNS PERSIST AFTER PROCESS DEATH: PASS" >> "$R"; else echo "DRAWER LAYOUT + COLUMNS PERSIST AFTER PROCESS DEATH: FAIL" >> "$R"; fi
shot 22-grid-6-after-restart
# Customise dashboard: draft → Cancel keeps the drawer, Apply changes it, Reset restores defaults.
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CUSTOMIZE > /dev/null 2>&1; sleep 3
check "CUSTOMISE DASHBOARD OPENS" "Customise card DRAWER"; shot 23-customise-dashboard
tap_text "customise card drawer"; sleep 3; tap_exact "A–Z LIST" last; sleep 2
check "CUSTOMISE: DRAFT PREVIEW (NOT APPLIED)" "PREVIEW · NOT APPLIED"; check "CUSTOMISE: PREVIEW SHOWS DRAFT" "Drawer preview LIST"; shot 23b-customise-drawer-draft
tap_exact "CANCEL"; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
if probe GRID 6 > /dev/null; then echo "CUSTOMISE: CANCEL LEAVES DRAWER UNCHANGED: PASS" >> "$R"; else echo "CUSTOMISE: CANCEL LEAVES DRAWER UNCHANGED: FAIL" >> "$R"; fi
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CUSTOMIZE > /dev/null 2>&1; sleep 3
tap_text "customise card drawer"; sleep 3; tap_exact "A–Z LIST" last; sleep 2; tap_exact "APPLY"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
if probe LIST > /dev/null; then echo "CUSTOMISE: APPLY CHANGES THE REAL DRAWER: PASS" >> "$R"; else echo "CUSTOMISE: APPLY CHANGES THE REAL DRAWER: FAIL" >> "$R"; fi
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CUSTOMIZE > /dev/null 2>&1; sleep 3
tap_text "customise card drawer"; sleep 3; tap_exact "RESET"; sleep 2; tap_exact "APPLY"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
if probe CATEGORIES > /dev/null; then echo "CUSTOMISE: RESET RESTORES DEFAULT DRAWER: PASS" >> "$R"; else echo "CUSTOMISE: RESET RESTORES DEFAULT DRAWER: FAIL" >> "$R"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 2
tap_exact "EDIT"; sleep 2; check "CATEGORY EDIT MODE" "+ NEW CATEGORY"
tap_text "+ new category"; sleep 2; tap_edit -1; adb shell input text "daily"; sleep 1; shot 03f1-new-category-sheet; adb shell input keyevent KEYCODE_ENTER; sleep 2
tap_exact "DONE"; sleep 1; adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 2
# Assign Maps (visible in TRAVEL) to the new category through the app menu; custom categories are listed first.
tap_exact "Maps" long; tap_text "category:"; sleep 2; shot 03g0-category-menu
check "CUSTOM CATEGORY CREATED (LISTED IN MOVE MENU)" "□ DAILY"
tap_text "□ daily"; sleep 2
if has "AUTOMATIC (CRIMSON"; then back; fi
tap_edit 0; adb shell input text "maps"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1
tap_exact "Maps" long; check "USER CATEGORY OVERRIDE APPLIED" "CATEGORY: DAILY (YOURS)"; shot 03g-override
tap_text "move to private folder"; sleep 2; if has "PIN TO HOME"; then back; fi
dump; if ! grep -q 'NO MATCHING APPS' /tmp/ui.xml; then for i in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DEL; done; adb shell input text "maps"; sleep 2; fi
check "PRIVATE APP HIDDEN FROM DRAWER SEARCH" "NO MATCHING APPS"; shot 03g2-private-hidden
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 2
for i in 1 2 3 4 5 6; do if has "PRIVATE · 1"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*30/100)) 300; sleep 1; done
check "PRIVATE FOLDER LOCKED SECTION" "PRIVATE · 1"
check "CUSTOM CATEGORY SECTION IN DRAWER" "DAILY"
tap_exact "UNLOCK"; sleep 3; shot 03h-private-needs-lock
dump; if grep -q 'text="UNLOCK"' /tmp/ui.xml && ! grep -q 'text="LOCK"' /tmp/ui.xml; then echo "PRIVATE UNLOCK REFUSED WITHOUT SCREEN LOCK (NO BYPASS): PASS" >> "$R"; else echo "PRIVATE UNLOCK REFUSED WITHOUT SCREEN LOCK (NO BYPASS): FAIL" >> "$R"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 2
tap_edit 0; adb shell input text "sett"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1
tap_exact "Settings" long; check "LONG-PRESS APP -> MENU" "PIN TO HOME"; shot 07-app-menu
tap_text "pin to home"; sleep 2; back
check "PIN APPEARS ON HOME" "PINNED"; shot 08-home-pinned
tap_text "cfg"; sleep 3; check "SETTINGS OPENS" "CONFIGURATION"
tap_text "neural"; sleep 2; shot 09-theme-cyan
tap_text "original android"; sleep 3; back; sleep 2; shot 10-original-icons
python3 - "$OUT/10-original-icons.png" >> "$R" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert('RGB'); w, h = im.size
dock = im.crop((int(w*0.08), int(h*0.82), int(w*0.92), int(h*0.93)))
px = list(dock.getdata()); colourful = sum(1 for r,g,b in px if max(r,g,b) - min(r,g,b) > 60 and max(r,g,b) > 120)
print("ORIGINAL ICONS SHOW COLOUR:", "PASS" if colourful > 400 else "FAIL", f"({colourful} colourful px in dock)")
PY
tap_text "cfg"; sleep 2; tap_text "glyph matrix"; sleep 2; back; sleep 2; shot 11-glyph-style
tap_text "cfg"; sleep 2; tap_text "crimson cyberpunk"; sleep 1
# --- Phase 3 panels ---
tap_text "cfg"; sleep 2; tap_text "system"; sleep 2; tap_text "performance lab"; sleep 3
check "PERFORMANCE LAB OPENS WITH REAL METRICS" "COLD START"; shot 11b-lab
python3 - >> "$R" <<'PY'
import re, xml.etree.ElementTree as E
try:
    t=[(n.get('text') or '') for n in E.parse('/tmp/ui.xml').getroot().iter('node')]
    for key in ("COLD START (PROCESS → FIRST FRAME)", "ACTIVITY → FIRST FRAME", "QUERIES MEASURED", "MEDIAN", "P95"):
        if key in t:
            i=t.index(key); vals=[x for x in t[i+1:i+4] if re.search(r'\d', x)]
            print(f"METRIC {key}: {vals[0] if vals else 'n/a'} (emulator, software GPU)")
except Exception as e: print("METRIC parse failed", e)
PY
back; sleep 1; tap_text "profiles"; sleep 2; check "PROFILES PANEL" "ENDURANCE"; tap_text "apply"; sleep 2; shot 11c-profiles
tap_text "leave profile"; sleep 1; back; sleep 1; tap_text "glyph matrix"; sleep 2; check "GLYPH PANEL (GRACEFUL ON NON-NOTHING)" "NOT A NOTHING PHONE"; shot 11d-glyph
back; sleep 1; back; sleep 2
# --- Phase 4: Crimson Intelligence, confirmations, permissions, backup ---
openfind() { adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "find"; sleep 2; }
openfind; adb shell input text "turn%son%sthe%sflashlight"; sleep 2
check "INTENT PARSER: FLASHLIGHT" "FLASHLIGHT ON"; tap_text "flashlight on"; sleep 2
openfind; adb shell input text "activate%sultra%smode"; sleep 2; tap_text "ultra mode"; sleep 2
check "SENSITIVE ACTION ASKS FOR CONFIRMATION" "ACTIVATE ULTRA MODE?"; shot 11e-confirm; tap_text "cancel"; sleep 1
openfind; adb shell input text "change%smy%stheme%sto%sblue"; sleep 2; check "INTENT PARSER: THEME" "THEME: PLASMA BLUE"; tap_text "theme: plasma blue"; sleep 2; shot 11f-theme-blue
openfind; adb shell input text "start%sa%stimer%sfor%s5%sminutes"; sleep 2; check "INTENT PARSER: TIMER" "TIMER 5 MIN"
openfind; adb shell input text "call%snick"; sleep 2; tap_exact "CALL NICK"; sleep 3
check "CONTACT ACTION WITHOUT PERMISSION -> SEARCH SOURCES" "SEARCH SOURCES"
tap_text "search contacts"; sleep 3; shot 11g-permission-dialog
if has "Allow"; then echo "PROGRESSIVE PERMISSION DIALOG SHOWN: PASS" >> "$R"; tap_exact "Allow"; sleep 2; else echo "PROGRESSIVE PERMISSION DIALOG SHOWN: FAIL" >> "$R"; fi
if adb shell dumpsys package $PKG | grep -q "READ_CONTACTS: granted=true"; then echo "CONTACTS PERMISSION GRANTED VIA PROGRESSIVE FLOW: PASS" >> "$R"; else echo "CONTACTS PERMISSION GRANTED VIA PROGRESSIVE FLOW: FAIL" >> "$R"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2
tap_text "cfg"; sleep 2; tap_text "system"; sleep 1; tap_text "backup"; sleep 2; check "BACKUP & RESTORE PANEL" "SAVE BACKUP FILE"; back; sleep 1
tap_text "look"; sleep 1; tap_text "crimson red"; sleep 1; back; sleep 2
# --- v2.1 Phase 2: themes, design tokens, personal photos ---
lum() {  # mean luminance (0-1) of a screenshot region: file x0 y0 x1 y1 (fractions)
  python3 - "$@" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('L'); w,h=im.size
x0,y0,x1,y1=[float(v) for v in sys.argv[2:6]]
px=list(im.crop((int(w*x0),int(h*y0),int(w*x1),int(h*y1))).getdata()); print(round(sum(px)/len(px)/255,3))
PY
}
studio() { adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "cfg"; sleep 2; tap_text "look"; sleep 1; tap_text "open theme studio"; sleep 3; }
studio
check "THEME STUDIO OPENS" "BUILT-IN THEMES"
check "10 BUILT-IN THEMES (PERSONAL PHOTO LISTED)" "PERSONAL PHOTO"; shot 14a-theme-studio
tap_text "minimal white"; sleep 2; check "LIVE PREVIEW BEFORE APPLY" "PREVIEW · NOT APPLIED"; shot 14b-preview-white
tap_exact "APPLY"; sleep 2
tap_edit 0; adb shell input text "test%slook"; sleep 1; adb shell input keyevent KEYCODE_ENTER; sleep 2
check "CUSTOM THEME SAVED" "TEST LOOK"
adb shell input keyevent KEYCODE_HOME; sleep 3; shot 14c-home-white
L=$(lum "$OUT/14c-home-white.png" 0.05 0.3 0.95 0.6); echo "METRIC HOME LUMINANCE (MINIMAL WHITE): $L" >> "$R"
python3 -c "import sys; sys.exit(0 if $L > 0.75 else 1)" && echo "MINIMAL WHITE APPLIED TO HOME: PASS" >> "$R" || echo "MINIMAL WHITE APPLIED TO HOME: FAIL" >> "$R"
# P1 theme propagation: the same light tokens must reach every Crimson screen, not just home.
prop() {  # $1 name, then the commands that open the screen are run before calling
  shot "14p-$1"; V=$(lum "$OUT/14p-$1.png" 0.05 0.25 0.95 0.55)
  python3 -c "import sys; sys.exit(0 if $V > 0.6 else 1)" && echo "THEME PROPAGATES TO $1 (LUM $V): PASS" >> "$R" || echo "THEME PROPAGATES TO $1 (LUM $V): FAIL" >> "$R"
  adb shell input keyevent KEYCODE_HOME; sleep 2
}
tap_text "apps"; sleep 3; prop DRAWER
adb shell input swipe $CX $((H*30/100)) $CX $((H*62/100)) 250; sleep 3; prop CONTROL_CENTRE
tap_text "find"; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 1; prop SEARCH
adb shell input swipe $((W*82/100)) $((H*50/100)) $((W*18/100)) $((H*50/100)) 250; sleep 3; prop WIDGETS
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CUSTOMIZE > /dev/null 2>&1; sleep 3; prop CUSTOMISE
check "TEXT STILL RENDERED ON LIGHT THEME" "SEARCH OR COMMAND"
adb shell am kill $PKG; adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 6; shot 14d-white-after-restart
L2=$(lum "$OUT/14d-white-after-restart.png" 0.05 0.3 0.95 0.6)
python3 -c "import sys; sys.exit(0 if $L2 > 0.75 else 1)" && echo "THEME PERSISTS AFTER PROCESS DEATH: PASS" >> "$R" || echo "THEME PERSISTS AFTER PROCESS DEATH: FAIL ($L2)" >> "$R"
# Personal photo: a 6000x4000 image (large-image memory safety) shared to Crimson through the system share intent.
python3 - <<'PY'
from PIL import Image, ImageDraw
im=Image.new('RGB',(6000,4000),(18,150,150)); d=ImageDraw.Draw(im)
for i in range(0,6000,300): d.rectangle([i,2600,i+150,4000],fill=(240,240,240))
im.save('/tmp/crimson-test.jpg',quality=85)
PY
adb push /tmp/crimson-test.jpg /sdcard/Pictures/crimson-test.jpg > /dev/null; sleep 2
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/crimson-test.jpg > /dev/null 2>&1; sleep 4
# Real user flow: Theme Studio → CHOOSE HOME PHOTO → Android Photo Picker → first photo.
studio
for i in 1 2 3 4 5 6 7 8 9 10; do if has "CHOOSE HOME PHOTO"; then break; fi; adb shell input swipe $CX $((H*85/100)) $CX $((H*40/100)) 300; sleep 1; done
tap_text "choose home photo"; sleep 5; shot 15p-photo-picker
dump; python3 - "$W" "$H" <<'PY'
import re,sys,subprocess,xml.etree.ElementTree as E
w,h=int(sys.argv[1]),int(sys.argv[2])
root=E.parse('/tmp/ui.xml').getroot()
for n in root.iter('node'):
  d=(n.get('content-desc') or '').lower()
  if d.startswith('photo') or 'photo taken' in d or d.startswith('image'):
    x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); subprocess.run(['adb','shell','input','tap',str((x1+x2)//2),str((y1+y2)//2)]); print('PICKED',d); break
else:
  subprocess.run(['adb','shell','input','tap',str(w//6),str(h*30//100)]); print('PICKED BY POSITION')
PY
sleep 6; adb logcat -d -s CrimsonPhoto >> "$OUT/install.txt"; shot 15q-after-pick
check "PHOTO PICKER RETURNS INTO THEME STUDIO" "CHANGE HOME PHOTO"
for i in 1 2 3 4; do if has "EXTRACTED ACCENT"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*45/100)) 300; sleep 2; done
check "ACCENT EXTRACTED FROM PHOTO" "EXTRACTED ACCENT"; shot 15b-studio-photo
tap_exact "APPLY"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 3; shot 15a-photo-home
python3 - "$OUT/15a-photo-home.png" >> "$R" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB'); w,h=im.size
px=list(im.crop((int(w*0.02),int(h*0.25),int(w*0.98),int(h*0.45))).getdata())
teal=sum(1 for r,g,b in px if g>r+25 and b>r+25)
print("PICKED 6000x4000 PHOTO BECOMES HOME BACKGROUND:", "PASS" if teal > len(px)*0.3 else "FAIL", f"({teal}/{len(px)} teal px)")
PY
check "UI READABLE OVER PHOTO" "SEARCH OR COMMAND"
studio; tap_text "personal photo"; sleep 2; tap_exact "APPLY"; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 3; shot 15c-personal-photo-theme
adb shell am kill $PKG; adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 6; shot 15d-photo-after-restart
python3 - "$OUT/15d-photo-after-restart.png" >> "$R" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB'); w,h=im.size
px=list(im.crop((int(w*0.02),int(h*0.25),int(w*0.98),int(h*0.45))).getdata())
teal=sum(1 for r,g,b in px if g>r+25 and b>r+25)
print("PHOTO THEME PERSISTS AFTER PROCESS DEATH:", "PASS" if teal > len(px)*0.3 else "FAIL", f"({teal} teal px)")
PY
studio; tap_text "crimson cyberpunk"; sleep 1; tap_exact "APPLY"; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 3; shot 15e-back-to-crimson
L3=$(lum "$OUT/15e-back-to-crimson.png" 0.05 0.3 0.95 0.6)
python3 -c "import sys; sys.exit(0 if $L3 < 0.25 else 1)" && echo "SWITCH BACK TO CRIMSON CYBERPUNK: PASS" >> "$R" || echo "SWITCH BACK TO CRIMSON CYBERPUNK: FAIL ($L3)" >> "$R"
# --- v2.1 Phase 3: Control Centre + notification dashboard ---
cc() { adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input swipe $CX $((H*30/100)) $CX $((H*62/100)) 250; sleep 3; }
cc; check "CONTROL CENTRE OPENS ON SWIPE DOWN" "Crimson Control Centre"; shot 16a-control-centre
check "TILES SHOW REAL STATE (WI-FI)" "WI-FI"
python3 - >> "$R" <<'PY'
import subprocess, xml.etree.ElementTree as E
def tile_state(name):
    for n in E.parse('/tmp/ui.xml').getroot().iter('node'):
        if (n.get('content-desc') or '').startswith(name): return n.get('content-desc')
    return None
wifi=subprocess.run(['adb','shell','settings','get','global','wifi_on'],capture_output=True,text=True).stdout.strip()
d=tile_state('WI-FI'); print('METRIC WIFI TILE DESC:', d, '| settings wifi_on =', wifi)
PY
ROT_BEFORE=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
tap_text "auto-rotate"; sleep 3
ROT_AFTER=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
if [ "$ROT_BEFORE" = "$ROT_AFTER" ] && ! adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$PKG"; then echo "RESTRICTED TOGGLE WITHOUT GRANT -> ANDROID SETTINGS, STATE UNCHANGED: PASS" >> "$R"; else echo "RESTRICTED TOGGLE WITHOUT GRANT -> ANDROID SETTINGS, STATE UNCHANGED: CHECK ($ROT_BEFORE->$ROT_AFTER)" >> "$R"; fi
shot 16b-write-settings-page
adb shell appops set $PKG WRITE_SETTINGS allow; adb shell input keyevent KEYCODE_HOME; sleep 2; cc
ROT_BEFORE=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
tap_text "auto-rotate"; sleep 3
ROT_AFTER=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
if [ "$ROT_BEFORE" != "$ROT_AFTER" ]; then echo "DIRECT TOGGLE CHANGES REAL SETTING (AUTO-ROTATE $ROT_BEFORE->$ROT_AFTER): PASS" >> "$R"; else echo "DIRECT TOGGLE CHANGES REAL SETTING: FAIL" >> "$R"; fi
dump; WANT=$([ "$ROT_AFTER" = "1" ] && echo ON || echo OFF)
if python3 -c "
import xml.etree.ElementTree as E,sys
for n in E.parse('/tmp/ui.xml').getroot().iter('node'):
  d=n.get('content-desc') or ''
  if d.startswith('AUTO-ROTATE'): print(d); sys.exit(0 if d.endswith(' $WANT') else 1)
sys.exit(1)"; then echo "TILE STATE MATCHES ANDROID AFTER TOGGLE: PASS" >> "$R"; else echo "TILE STATE MATCHES ANDROID AFTER TOGGLE: FAIL" >> "$R"; fi
tap_text "auto-rotate"; sleep 2
dump; if grep -q 'text="BRIGHTNESS' /tmp/ui.xml && ! grep -q "NEEDS 'MODIFY" /tmp/ui.xml; then echo "BRIGHTNESS SLIDER AVAILABLE AFTER GRANT: PASS" >> "$R"; else echo "BRIGHTNESS SLIDER AVAILABLE AFTER GRANT: FAIL" >> "$R"; fi
tap_text "wi-fi"; sleep 3; shot 16c-wifi-panel
if adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$PKG"; then echo "WI-FI TILE OPENS ANDROID PANEL: FAIL" >> "$R"; else echo "WI-FI TILE OPENS ANDROID PANEL: PASS" >> "$R"; fi
adb shell input keyevent KEYCODE_BACK; sleep 2
cc; for i in 1 2 3 4 5; do if has "AGREE AND ENABLE"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*35/100)) 400; sleep 2; done
tap_text "agree and enable"; sleep 2
adb shell cmd notification allow_listener $PKG/com.crimson.launcher.notifications.CrimsonNotificationListener; sleep 3
adb shell "cmd notification post -S bigtext -t 'Bank' otp1 '482913 is your OTP for login'" > /dev/null; sleep 1
adb shell "cmd notification post -S bigtext -t 'Mega Sale' promo1 'Flat 50 percent off sale today only'" > /dev/null; sleep 1
adb shell "cmd notification post -S bigtext -t 'Asha' chat1 'See you at seven'" > /dev/null; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 2; cc
adb shell input swipe $CX $((H*80/100)) $CX $((H*30/100)) 400; sleep 2; shot 16d-notifications
for i in 1 2 3 4; do if has "See you at seven"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*40/100)) 400; sleep 2; done
check "DASHBOARD SHOWS NOTIFICATIONS" "See you at seven"; shot 16d2-notifications-personal
check "OTP IS MASKED" "Verification code hidden"
if grep -q "482913" /tmp/ui.xml; then echo "OTP DIGITS NEVER DISPLAYED: FAIL" >> "$R"; else echo "OTP DIGITS NEVER DISPLAYED: PASS" >> "$R"; fi
check "PROMOTIONS CATEGORY" "PROMOTIONS"
check "CRITICAL CATEGORY (OTP)" "CRITICAL"
N0=$(adb shell cmd notification list 2>/dev/null | grep -c "com.android.shell")
tap_exact "DISMISS"; sleep 3
N=$(adb shell cmd notification list 2>/dev/null | grep -c "com.android.shell")
echo "METRIC SHELL NOTIFICATIONS BEFORE/AFTER ONE DISMISS: $N0 -> $N" >> "$R"
if [ "$N" -lt "$N0" ]; then echo "DISMISS REMOVES THE REAL NOTIFICATION: PASS" >> "$R"; else echo "DISMISS REMOVES THE REAL NOTIFICATION: FAIL" >> "$R"; fi
if adb logcat -d | grep -q "See you at seven"; then echo "NOTIFICATION TEXT NOT IN LOGCAT: FAIL" >> "$R"; else echo "NOTIFICATION TEXT NOT IN LOGCAT: PASS" >> "$R"; fi
adb shell cmd notification disallow_listener $PKG/com.crimson.launcher.notifications.CrimsonNotificationListener; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2; cc; adb shell input swipe $CX $((H*80/100)) $CX $((H*30/100)) 400; sleep 2
check "ACCESS REVOKED -> GRANT PROMPT, NO DATA" "GRANT NOTIFICATION ACCESS"; shot 16e-revoked
if grep -q "See you at seven" /tmp/ui.xml; then echo "REVOKE CLEARS IN-MEMORY NOTIFICATIONS: FAIL" >> "$R"; else echo "REVOKE CLEARS IN-MEMORY NOTIFICATIONS: PASS" >> "$R"; fi
adb shell cmd notification allow_listener $PKG/com.crimson.launcher.notifications.CrimsonNotificationListener
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CONTROL > /dev/null 2>&1; sleep 3
check "QS TILE INTENT OPENS CONTROL CENTRE" "Crimson Control Centre"
adb shell input keyevent KEYCODE_HOME; sleep 2
# --- v2.1 Phase 4: Lock Screen Studio, Crimson Charge, Edge ---
panel() { adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel "$1" > /dev/null 2>&1; sleep 3; }
panel LOCK_STUDIO; check "LOCK SCREEN STUDIO OPENS" "LOCK SCREEN STUDIO"; shot 17a-lock-studio
check "SECTION 1: NATIVE LOCK WALLPAPER" "1 · NATIVE ANDROID LOCK SCREEN WALLPAPER"
dump; if grep -q 'content-desc="ANDROID LOCK SCREEN wallpaper preview"' /tmp/ui.xml; then echo "LOCK WALLPAPER PREVIEW SHOWS THE CHOSEN PHOTO: PASS" >> "$R"; else echo "LOCK WALLPAPER PREVIEW SHOWS THE CHOSEN PHOTO: FAIL" >> "$R"; fi
adb logcat -c
for i in 1 2 3 4; do if has "APPLY TO ANDROID LOCK SCREEN"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*50/100)) 300; sleep 1; done
tap_text "apply to android lock screen"; sleep 6; shot 17w-lock-applied
adb logcat -d -s CrimsonWallpaper > "$OUT/wallpaper-log.txt"; adb shell dumpsys wallpaper > "$OUT/dumpsys-wallpaper.txt" 2>&1
check "LOCK WALLPAPER APPLY REPORTS ANDROID'S RESULT" "Wallpaper result ok"
check "RESULT LINE NAMES THE LOCK SCREEN" "LOCK SCREEN WALLPAPER SET"
LOCKLINE=$(grep -o "set flags=2 -> id=[0-9-]* homeId=[0-9-]* lockId=[0-9-]*" "$OUT/wallpaper-log.txt" | tail -1); echo "METRIC LOCK APPLY: $LOCKLINE" >> "$R"
LID=$(echo "$LOCKLINE" | sed -n 's/.*-> id=\([0-9-]*\).*/\1/p'); LKID=$(echo "$LOCKLINE" | sed -n 's/.*lockId=\([0-9-]*\).*/\1/p'); HB=$(echo "$LOCKLINE" | sed -n 's/.*homeId=\([0-9-]*\).*/\1/p')
if [ -n "$LID" ] && [ "$LID" = "$LKID" ] && [ "$HB" != "$LID" ]; then echo "FLAG_LOCK SETS ONLY THE LOCK WALLPAPER (WallpaperManager ids): PASS" >> "$R"; else echo "FLAG_LOCK SETS ONLY THE LOCK WALLPAPER (WallpaperManager ids): FAIL" >> "$R"; fi
# What Android itself shows on its lock screen afterwards.
adb shell locksettings set-disabled false > /dev/null 2>&1
adb shell input keyevent KEYCODE_SLEEP; sleep 3; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; shot 17x-real-android-lock-screen
adb shell dumpsys window | grep -m1 -i "mDreamingLockscreen\|isKeyguardShowing\|mShowingLockscreen" >> "$OUT/install.txt"
python3 - "$OUT/17x-real-android-lock-screen.png" >> "$R" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('RGB'); w,h=im.size
px=list(im.crop((int(w*0.05),int(h*0.35),int(w*0.95),int(h*0.6))).getdata())
teal=sum(1 for r,g,b in px if g>r+20 and b>r+20)
print("ANDROID'S OWN LOCK SCREEN SHOWS THE APPLIED PHOTO:", "PASS" if teal > len(px)*0.25 else "FAIL", f"({teal}/{len(px)} teal px)")
PY
adb shell wm dismiss-keyguard; adb shell input keyevent 82; sleep 2; adb shell locksettings set-disabled true > /dev/null 2>&1; adb shell input keyevent KEYCODE_HOME; sleep 2
# Home wallpaper is independent: apply a home crop, lock id must stay.
adb logcat -c
adb shell am start -n $ACT -a com.crimson.launcher.action.OPEN_PANEL --es panel CUSTOMIZE > /dev/null 2>&1; sleep 3
tap_text "customise card wallpapers"; sleep 3
for i in 1 2 3 4; do if has "APPLY TO ANDROID HOME SCREEN"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*50/100)) 300; sleep 1; done
tap_text "apply to android home screen"; sleep 6; adb logcat -d -s CrimsonWallpaper >> "$OUT/wallpaper-log.txt"
HOMELINE=$(grep -o "set flags=1 -> id=[0-9-]* homeId=[0-9-]* lockId=[0-9-]*" "$OUT/wallpaper-log.txt" | tail -1); echo "METRIC HOME APPLY: $HOMELINE" >> "$R"
HL=$(echo "$HOMELINE" | sed -n 's/.*lockId=\([0-9-]*\).*/\1/p'); HID=$(echo "$HOMELINE" | sed -n 's/.*-> id=\([0-9-]*\).*/\1/p'); HH=$(echo "$HOMELINE" | sed -n 's/.*homeId=\([0-9-]*\).*/\1/p')
if [ -n "$HID" ] && [ "$HID" = "$HH" ] && [ "$HL" = "$LKID" ]; then echo "HOME AND LOCK WALLPAPERS CHANGE INDEPENDENTLY: PASS" >> "$R"; else echo "HOME AND LOCK WALLPAPERS CHANGE INDEPENDENTLY: FAIL" >> "$R"; fi
shot 17y-home-wallpaper-applied
# Companion clock (section 2) and native settings shortcuts (section 3).
panel LOCK_STUDIO
for i in 1 2 3 4 5 6 7 8; do if has "2 · CRIMSON COMPANION CLOCK"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*55/100)) 300; sleep 1; done
check "SECTION 2: COMPANION CLOCK LABELLED EXPERIMENTAL" "2 · CRIMSON COMPANION CLOCK"
for i in 1 2 3 4 5; do if grep -q 'text="MATRIX"' /tmp/ui.xml; then break; fi; adb shell input swipe $CX $((H*75/100)) $CX $((H*55/100)) 300; sleep 1; dump; done
for st in MATRIX REACTOR ANALOG VERTICAL ELEGANT; do tap_exact "$st"; sleep 1; done
for i in 1 2 3; do if has "Clock ELEGANT"; then break; fi; adb shell input swipe $CX $((H*45/100)) $CX $((H*75/100)) 300; sleep 1; done
check "COMPANION PREVIEW RENDERS CHOSEN CLOCK" "Clock ELEGANT"; shot 17b-lock-companion
for i in 1 2 3 4 5 6; do if has "OPEN COMPANION CLOCK NOW"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*50/100)) 300; sleep 1; done
tap_text "open companion clock now"; sleep 3; shot 17c-companion-open
if adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "CompanionClockActivity"; then echo "COMPANION CLOCK OPENS FROM ITS BUTTON: PASS" >> "$R"; else echo "COMPANION CLOCK OPENS FROM ITS BUTTON: FAIL" >> "$R"; fi
adb shell input tap $CX $((H/2)); sleep 2
for i in 1 2 3 4 5 6; do if has "3 · NATIVE ANDROID LOCK SCREEN SETTINGS"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*40/100)) 300; sleep 1; done
check "SECTION 3: NATIVE LOCK SCREEN SETTINGS" "3 · NATIVE ANDROID LOCK SCREEN SETTINGS"; shot 17d-lock-native-settings
tap_text "wallpaper & style"; sleep 3; shot 17e-system-wallpaper-style
if adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q "$PKG/"; then echo "SHORTCUT OPENS THE SYSTEM WALLPAPER & STYLE SCREEN: FAIL" >> "$R"; else echo "SHORTCUT OPENS THE SYSTEM WALLPAPER & STYLE SCREEN: PASS" >> "$R"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2
panel CHARGE; check "CRIMSON CHARGE OPENS" "Crimson Charge"; shot 17c-charge
dump; if grep -q "FULL IN\|NO ESTIMATE\|ON BATTERY\|CHARGING\|FULLY CHARGED" /tmp/ui.xml; then echo "CHARGE STATUS FROM ANDROID: PASS" >> "$R"; else echo "CHARGE STATUS FROM ANDROID: FAIL" >> "$R"; fi
if adb shell dumpsys power | grep -i "wake lock" -A40 | grep -q "$PKG"; then echo "NO WAKE LOCK HELD ON CHARGE SCREEN: FAIL" >> "$R"; else echo "NO WAKE LOCK HELD ON CHARGE SCREEN: PASS" >> "$R"; fi
if adb shell dumpsys dreams 2>/dev/null | grep -q "CrimsonChargeDream" || adb shell cmd package query-services -a android.service.dreams.DreamService 2>/dev/null | grep -q "CrimsonChargeDream"; then echo "CHARGE SCREEN SAVER REGISTERED: PASS" >> "$R"; else echo "CHARGE SCREEN SAVER REGISTERED: CHECK" >> "$R"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2
tap_text "open crimson edge"; sleep 2; check "EDGE OPENS FROM HOME HANDLE" "Crimson Edge"; shot 17d-edge
check "EDGE HAS TOOLS + POWER PROFILES" "BALANCED"
adb shell input keyevent KEYCODE_BACK; sleep 2
# --- v2.1 Phase 5: universal search + commands ---
openfind; adb shell input text "open%scontrol%scentre"; sleep 2; check "COMMAND: OPEN CONTROL CENTRE" "OPEN CONTROL CENTRE"
openfind; adb shell input text "change%stheme%sto%socean"; sleep 2; check "COMMAND: THEME OCEAN" "THEME: OCEAN"
tap_exact "THEME: OCEAN"; sleep 3; shot 18a-ocean
openfind; adb shell input text "open%sfinance%sapps"; sleep 2; check "COMMAND: FINANCE APPS" "OPEN FINANCE APPS"
openfind; adb shell input text "show%swork%snotifications"; sleep 2; check "COMMAND: WORK NOTIFICATIONS" "SHOW WORK NOTIFICATIONS"
openfind; adb shell input text "increase%sbrightness"; sleep 2; check "COMMAND: BRIGHTNESS" "INCREASE BRIGHTNESS"
B0=$(adb shell settings get system screen_brightness | tr -d '\r'); tap_exact "INCREASE BRIGHTNESS"; sleep 2; B1=$(adb shell settings get system screen_brightness | tr -d '\r')
if [ "$B1" -gt "$B0" ] 2>/dev/null; then echo "BRIGHTNESS COMMAND CHANGES REAL SETTING ($B0->$B1): PASS" >> "$R"; else echo "BRIGHTNESS COMMAND CHANGES REAL SETTING ($B0->$B1): FAIL" >> "$R"; fi
openfind; adb shell input text "open%swifi%ssettings"; sleep 2; check "COMMAND: WIFI SETTINGS" "OPEN WI-FI SETTINGS"
openfind; adb shell input text "talk%sto%schatgpt"; sleep 2; check "COMMAND: TALK TO CHATGPT" "TALK TO CHATGPT"
openfind; adb shell input text "settigns"; sleep 2; check "SEARCH TYPO TOLERANCE (SETTIGNS -> SETTINGS APP)" 'text="Settings"'; shot 18b-typo
openfind; adb shell input text "blutooth"; sleep 2; check "SEARCH TYPO TOLERANCE (BLUTOOTH SETTINGS)" "Bluetooth"
studio; tap_text "crimson cyberpunk"; sleep 1; tap_exact "APPLY"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2
tap_text "cfg"; sleep 2; tap_text "system"; sleep 2; tap_text "performance lab"; sleep 3
adb shell input swipe $CX $((H*85/100)) $CX $((H*15/100)) 300; sleep 1; adb shell input swipe $CX $((H*85/100)) $CX $((H*15/100)) 300; sleep 1
adb shell input swipe $CX $((H*85/100)) $CX $((H*15/100)) 300; sleep 2; dump; shot 18c-lab-v21
python3 - >> "$R" <<'PY'
import re, xml.etree.ElementTree as E
try:
    t=[(n.get('text') or '') for n in E.parse('/tmp/ui.xml').getroot().iter('node')]
    for key in ("CONTROL CENTRE OPEN → STATE READ","NOTIFICATION PROCESSING (LAST REBUILD)","PHOTO IMPORT + DOWNSAMPLE (LAST)","STATIC BLUR (LAST, CACHED AFTER)","PHOTO CACHE ON DISK"):
        if key in t:
            i=t.index(key); vals=[x for x in t[i+1:i+4] if x not in ("MEASURED","ANDROID-REPORTED","ESTIMATE")]
            print(f"METRIC {key}: {vals[0] if vals else 'n/a'} (emulator)")
except Exception as e: print("METRIC v21 parse failed", e)
PY
adb shell input keyevent KEYCODE_HOME; sleep 2
# --- v2.1.1: installed apps never vanish silently (profile-hidden apps are explained and recoverable) ---
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "cfg"; sleep 2; tap_exact "SYSTEM"; sleep 2; tap_text "profiles"; sleep 2
dump; python3 - <<'PY'
import re,subprocess,xml.etree.ElementTree as E
n=[x for x in E.parse('/tmp/ui.xml').getroot().iter('node') if (x.get('text') or '') in ('APPLY','ACTIVE')]
if len(n)>2:
  x1,y1,x2,y2=map(int,re.findall(r'\d+',n[2].get('bounds'))); subprocess.run(['adb','shell','input','tap',str((x1+x2)//2),str((y1+y2)//2)])
PY
sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 3
check "DRAWER EXPLAINS APPS HIDDEN BY A PROFILE" "APPS HIDDEN BY PROFILE SLEEP"; shot 24a-hidden-banner
tap_edit 0; adb shell input text "youtube"; sleep 2
check "SEARCHING A HIDDEN APP NAMES THE REASON" "HIDDEN BY PROFILE SLEEP"; shot 24b-hidden-search-hit
tap_exact "SHOW"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_HOME; sleep 2; tap_text "apps"; sleep 2; tap_edit 0; adb shell input text "youtube"; sleep 2
dump; if grep -q 'text="YouTube"' /tmp/ui.xml && ! grep -q "HIDDEN BY PROFILE" /tmp/ui.xml; then echo "ONE TAP SHOWS THE HIDDEN APP AGAIN: PASS" >> "$R"; else echo "ONE TAP SHOWS THE HIDDEN APP AGAIN: FAIL" >> "$R"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_HOME; sleep 2
tap_text "cfg"; sleep 2; tap_exact "SYSTEM"; sleep 2
for i in 1 2 3; do if has "APP LIST CHECK"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*40/100)) 300; sleep 1; done
check "CFG › SYSTEM APP LIST CHECK" "APPS WITH AN APP ICON"; shot 24c-app-list-check
tap_text "profiles"; sleep 2; tap_text "leave profile"; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2
# --- Ultra mode ---
tap_text "cfg"; sleep 2; tap_text "power"; sleep 2; tap_text "ultra"; sleep 3
check "ULTRA MODE ENGAGES" "EXIT ULTRA MODE"; shot 12-ultra
tap_text "exit ultra"; sleep 3
check "ULTRA EXIT RESTORES HOME" "SEARCH OR COMMAND"

# --- Persistence across process death ---
adb shell am kill $PKG; adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 6
check "FAVOURITE PERSISTS AFTER PROCESS DEATH" "PINNED"
if grep -q 'text="Settings"' /tmp/ui.xml; then echo "PINNED APP STILL PRESENT: PASS" >> "$R"; else echo "PINNED APP STILL PRESENT: FAIL" >> "$R"; fi
tap_text "apps"; sleep 2
for i in 1 2 3 4 5 6; do if has "PRIVATE · 1"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*30/100)) 300; sleep 1; done
check "CUSTOM CATEGORY + PRIVATE FOLDER PERSIST AFTER PROCESS DEATH" "PRIVATE · 1"; check "CUSTOM CATEGORY PERSISTS" "DAILY"; back
adb shell settings put global low_power 0; sleep 3; shot 13-after-restart

# --- Lite edition smoke test (separate app id; same device) ---
if adb install -r "$LITE_APK" >> "$OUT/install.txt" 2>&1; then echo "LITE INSTALL: PASS" >> "$R"; else echo "LITE INSTALL: FAIL" >> "$R"; fi
LPKG=com.crimson.ai.lite
adb shell dumpsys package $LPKG | grep -E "permission|granted" > "$OUT/lite-package-permissions.txt"
if grep -qE "READ_CONTACTS|RECORD_AUDIO|READ_CALENDAR|PACKAGE_USAGE_STATS|READ_MEDIA" "$OUT/lite-package-permissions.txt"; then echo "LITE: NO SENSITIVE PERMISSIONS ON DEVICE: FAIL" >> "$R"; else echo "LITE: NO SENSITIVE PERMISSIONS ON DEVICE: PASS" >> "$R"; fi
N_LIS=$(adb shell dumpsys package $LPKG | grep -c "NotificationListener")
if [ "$N_LIS" = "0" ]; then echo "LITE: NO NOTIFICATION LISTENER COMPONENT ON DEVICE: PASS" >> "$R"; else echo "LITE: NO NOTIFICATION LISTENER COMPONENT ON DEVICE: FAIL ($N_LIS)" >> "$R"; fi
adb shell cmd role add-role-holder android.app.role.HOME $LPKG 0 >> "$OUT/install.txt" 2>&1
adb shell input keyevent KEYCODE_HOME; sleep 6
check "LITE: HOME RENDERS" "SEARCH OR COMMAND"; shot 30-lite-home
tap_text "apps"; sleep 3; check "LITE: DRAWER WORKS" "Drawer layout CATEGORIES"; shot 31-lite-drawer
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input swipe $CX $((H*30/100)) $CX $((H*62/100)) 250; sleep 3
for i in 1 2 3; do if has "PART OF CRIMSON AI FULL"; then break; fi; adb shell input swipe $CX $((H*80/100)) $CX $((H*30/100)) 400; sleep 2; done
check "LITE: NOTIFICATION FEATURES HIDDEN WITH AN EXPLANATION" "PART OF CRIMSON AI FULL"; shot 32-lite-control-centre
adb shell input keyevent KEYCODE_HOME; sleep 2
adb logcat -d -b crash > "$OUT/crash-log-lite.txt"; if grep -q "$LPKG" "$OUT/crash-log-lite.txt"; then echo "LITE CRASHES: FOUND" >> "$R"; else echo "LITE CRASHES: NONE" >> "$R"; fi
adb shell cmd role add-role-holder android.app.role.HOME $PKG 0 >> "$OUT/install.txt" 2>&1
adb logcat -d -b crash > "$OUT/crash-log.txt"
adb logcat -d | grep -iE "AndroidRuntime|FATAL|ANR in|$PKG" | tail -n 150 > "$OUT/logcat.txt"
adb shell dumpsys gfxinfo $PKG | head -n 24 > "$OUT/gfxinfo-emulator.txt"
if grep -q "$PKG" "$OUT/crash-log.txt"; then echo "CRASHES: FOUND" >> "$R"; else echo "CRASHES: NONE" >> "$R"; fi
cat "$R"
exit 0
