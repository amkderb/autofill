#!/usr/bin/env bash
set -uo pipefail

OUT=gauntlet
APK=gauntlet-apk/autofill.apk
PKG=com.ace.autofill

adb() { timeout "${ADB_TIMEOUT:-45}" adb "$@"; }

mkdir -p "$OUT"
ADB_TIMEOUT=90 adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell wm size 1080x2340 > "$OUT/wmsize.txt" 2>&1 || true
sleep 2
ADB_TIMEOUT=300 adb install -r "$APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; exit 1; }
adb shell pm clear "$PKG" > "$OUT/clear.txt" 2>&1 || true
adb logcat -c || true
sleep 3

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen ${W}x${H}" > "$OUT/screen.txt"
: > "$OUT/checks.txt"
: > "$OUT/taps.txt"

check() {
  local name="$1" needle="$2" file="$3"
  if grep -qF -- "$needle" "$file" 2>/dev/null; then
    echo "$name: YES" >> "$OUT/checks.txt"
  else
    echo "$name: NO" >> "$OUT/checks.txt"
  fi
}

check_not() {
  local name="$1" needle="$2" file="$3"
  if grep -qF -- "$needle" "$file" 2>/dev/null; then
    echo "$name: NO" >> "$OUT/checks.txt"
  else
    echo "$name: YES" >> "$OUT/checks.txt"
  fi
}

check_any() {
  local name="$1" needle="$2"; shift 2
  if grep -qF -- "$needle" "$@" 2>/dev/null; then
    echo "$name: YES" >> "$OUT/checks.txt"
  else
    echo "$name: NO" >> "$OUT/checks.txt"
  fi
}

launch() {
  adb shell am force-stop "$PKG" || true
  sleep 1
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$OUT/last_start.txt" 2>&1 || true
}

shot() {
  sleep "$2"
  adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  if [ ! -s "$OUT/$1.png" ]; then
    rm -f "$OUT/$1.png"
    # Secure windows block screencap; the emulator's own framebuffer capture still works
    timeout 20 adb emu screenrecord screenshot "$(pwd)/$OUT/$1.png" >/dev/null 2>&1 || true
  fi
  if [ ! -s "$OUT/$1.png" ]; then
    sleep 2
    adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  fi
  echo "shot $1"
}

dump_ui() {
  rm -f "$OUT/$1.xml"
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1 || true
  for _i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1 || true
    if [ -s "$OUT/$1.xml" ]; then return 0; fi
    sleep 2
  done
}

kb_off() {
  # The emulator's IME stays up after typing and uiautomator cannot see it; never send BACK
  # here because with no keyboard up BACK would leave the screen. Swipes below stay above it.
  sleep 1
}

scroll_down() {
  adb shell input swipe $((W / 2)) $((H * 45 / 100)) $((W / 2)) $((H * 15 / 100)) 320 || true
  sleep 2
}

scroll_top() {
  for _i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 35 / 100)) $((W / 2)) $((H * 86 / 100)) 250 || true
  done
  sleep 2
}

# Scroll the FIELDS list itself to its top. Unlike scroll_top this stays inside the list
# area (y 50% -> 33%), so it still works while the keyboard shrinks the window.
list_top() {
# The list viewport is y 44.6%-57.1% while the keyboard is up (y 1043-1337 on
  # 2340); 44% lands on the horizontal quick copy chip row above it, so the drag
  # must stay inside 55% -> 46% to scroll the vertical list itself.
  for _i in 1 2 3 4 5 6; do
    adb shell input swipe $((W / 2)) $((H * 55 / 100)) $((W / 2)) $((H * 46 / 100)) 240 || true
  done
  sleep 2
}

# One short drag up inside the list area, to see rows just below the keyboard fold.
list_nudge() {
  adb shell input swipe $((W / 2)) $((H * 55 / 100)) $((W / 2)) $((H * 46 / 100)) 300 || true
  sleep 2
}

tap_text() {
  local want="$1"
  local mode="${2:-exact}"
  dump_ui last
  local coords
  coords=$(python3 - "$OUT/last.xml" "$want" "$mode" "$H" "$W" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, want, mode, H, W = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
parent = {c: p for p in root.iter() for c in p}

def own_bounds(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        return None
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    if x2 > x1 and y2 > y1:
        return (x1, y1, x2, y2)
    return None

def bounds(n):
    cur = n
    for _ in range(6):
        if cur is None:
            return None
        b = own_bounds(cur)
        if b is not None:
            return b
        cur = parent.get(cur)
    return None

best_exact = None
best_any = None
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    b = bounds(n)
    if b is None:
        continue
    x1, y1, x2, y2 = b
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if not (10 <= cx < W - 10 and 10 <= cy < H - 10):
        continue
    area = (x2 - x1) * (y2 - y1)
    for cand in (txt, desc):
        if not cand:
            continue
        if cand == want:
            if best_exact is None or area > best_exact[0]:
                best_exact = (area, cx, cy)
        if mode != 'exact' and want.lower() in cand.lower():
            if best_any is None or area > best_any[0]:
                best_any = (area, cx, cy)
best = best_exact if best_exact is not None else (best_any if mode != 'exact' else None)
if best is not None:
    print(f"{best[1]} {best[2]}")
PY
)
  coords=$(echo "$coords" | tr -d '\r' | tail -1)
  if [ -n "$coords" ]; then
    adb shell input tap $coords
    sleep 1
    echo "tapped [$want] at $coords" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "NOT FOUND: [$want]" | tee -a "$OUT/taps.txt"
    return 1
  fi
}

tap_scroll() {
  local want="$1" tries="${2:-4}"
  for _j in $(seq 1 "$tries"); do
    if tap_text "$want" exact; then return 0; fi
    scroll_down
  done
  return 1
}

tap_top_text() {
  # Taps the UPPER-MOST exact match: the profile chips and the group filter chips share names
  # (SCHOOL / PERSONAL), and the profile chips sit above the filter row.
  local want="$1"
  dump_ui toptap
  local coords
  coords=$(python3 - "$OUT/toptap.xml" "$want" "$H" "$W" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, want, H, W = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
best = None
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    if x2 <= x1 or y2 <= y1:
        continue
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if not (10 <= cx < W - 10 and 10 <= cy < H - 10):
        continue
    if txt == want or desc == want:
        if best is None or cy < best[0]:
            best = (cy, cx)
if best is not None:
    print(f"{best[1]} {best[0]}")
PY
)
  coords=$(echo "$coords" | tr -d '\r' | tail -1)
  if [ -n "$coords" ]; then
    adb shell input tap $coords
    sleep 1
    echo "tapped top [$want] at $coords" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "NOT FOUND: [$want]" | tee -a "$OUT/taps.txt"
    return 1
  fi
}

type_pin() {
  local digits="$1"
  dump_ui pinpad
  local coords
  coords=$(python3 - "$OUT/pinpad.xml" "$digits" "$H" "$W" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, digits, H, W = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
parent = {c: p for p in root.iter() for c in p}
def own_bounds(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: return None
    x1,y1,x2,y2 = (int(m.group(i)) for i in (1,2,3,4))
    return (x1,y1,x2,y2) if x2 > x1 and y2 > y1 else None
def bounds(n):
    cur = n
    for _ in range(6):
        if cur is None: return None
        b = own_bounds(cur)
        if b is not None: return b
        cur = parent.get(cur)
    return None
centers = {}
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    if len(txt) == 1 and txt in '0123456789':
        b = bounds(n)
        if b:
            x1,y1,x2,y2 = b
            cx, cy = (x1+x2)//2, (y1+y2)//2
            if 10 <= cx < W-10 and 10 <= cy < H-10:
                centers[txt] = (cx, cy)
out = []
for ch in digits:
    if ch in centers:
        out.append(f"{centers[ch][0]} {centers[ch][1]}")
print(';'.join(out))
PY
)
  if [ -z "$coords" ]; then
    for ((i=0; i<${#digits}; i++)); do tap_text "${digits:$i:1}" exact || true; sleep 0.4; done
  else
    IFS=';' read -ra taps <<< "$coords"
    for t in "${taps[@]}"; do
      if [ -n "$t" ]; then adb shell input tap $t || true; sleep 0.35; fi
    done
  fi
  sleep 1
}

type_in_field() {
  local desc="$1" text="$2" tries="${3:-4}"
  kb_off
  if ! tap_text "$desc" exact; then
    scroll_down
    if ! tap_text "$desc" exact; then
      tap_scroll "$desc" "$tries" || true
    fi
  fi
  sleep 1
  adb shell input text "$text" || true
  sleep 1
  kb_off
  sleep 1
}

# ---------- 1. welcome + vault setup ----------
launch
sleep 4
shot 01-welcome 1
dump_ui 01-welcome
check "welcome title" "AUTOFILL" "$OUT/01-welcome.xml"
check "welcome tagline" "SYSTEM INTERFACE · EVERY DETAIL READY" "$OUT/01-welcome.xml"
check "welcome create" "CREATE MY VAULT" "$OUT/01-welcome.xml"
check "welcome bullets" "Stores every detail" "$OUT/01-welcome.xml"
check "welcome autofill bullet" "Real Android autofill" "$OUT/01-welcome.xml"
check "welcome system window" "SYSTEM WINDOW" "$OUT/01-welcome.xml"
tap_text "CREATE MY VAULT" exact || true
sleep 2
dump_ui 02-pin1
check "pin1 title" "CHOOSE A 6-DIGIT PIN" "$OUT/02-pin1.xml"
type_pin "123456"
sleep 2
dump_ui 03-pin2
check "pin2 title" "CONFIRM YOUR PIN" "$OUT/03-pin2.xml"
type_pin "123456"
sleep 3
shot 04-recovery 1
dump_ui 04-recovery
check "recovery title" "YOUR RECOVERY CODE" "$OUT/04-recovery.xml"
check "recovery save button" "I SAVED IT - CONTINUE" "$OUT/04-recovery.xml"
tap_text "I SAVED IT - CONTINUE" exact || true
sleep 2
dump_ui 05-after-setup
if grep -qF "NOT NOW" "$OUT/05-after-setup.xml"; then
  tap_text "NOT NOW" exact || true
  sleep 2
fi
sleep 2
shot 06-main 1
dump_ui 06-main
check "main title" "AUTOFILL" "$OUT/06-main.xml"
check "main profile personal" "PROFILE: PERSONAL" "$OUT/06-main.xml"
check "main profile chip school" "SCHOOL" "$OUT/06-main.xml"
check "main count" "0 / 15 FILLED" "$OUT/06-main.xml"
check "main service armed" "AUTOFILL SERVICE: ARMED" "$OUT/06-main.xml"
check "main always asks note" "you tap to approve" "$OUT/06-main.xml"
check "main empty state" "NOTHING SAVED YET" "$OUT/06-main.xml"
check "main ask pally button" "ASK PALLY" "$OUT/06-main.xml"
check "main search desc" "Search fields" "$OUT/06-main.xml"
check "main group all" "ALL" "$OUT/06-main.xml"
# these two sit below the fold of the full 15-field list; the short filtered list shows them (checked on 15-empty-search)
check "main full name row" "FULL NAME" "$OUT/06-main.xml"
check "main tap to add" "Tap to add" "$OUT/06-main.xml"
check "main quest bar" "QUEST · DETAILS READY" "$OUT/06-main.xml"

# ---------- 2. fill built-in fields ----------
scroll_top
sleep 1
tap_scroll "FULL NAME" 4 || true
sleep 2
shot 07-field 1
dump_ui 07-field
scroll_down
sleep 1
dump_ui 07b-field
scroll_top
sleep 1
check "field title" "FULL NAME" "$OUT/07-field.xml"
check "field save button" "SAVE VALUE" "$OUT/07-field.xml"
check "field copy button" "COPY VALUE" "$OUT/07-field.xml"
check "field clear button" "CLEAR VALUE" "$OUT/07-field.xml"
check "field mask row" "Mask this field" "$OUT/07-field.xml"
check_any "field usage" "USAGE" "$OUT/07-field.xml" "$OUT/07b-field.xml"
check_any "field pin button" "PIN TO TOP" "$OUT/07-field.xml" "$OUT/07b-field.xml"
check_any "field move buttons" "MOVE UP" "$OUT/07-field.xml" "$OUT/07b-field.xml"
check_any "field note button" "SAVE NOTE" "$OUT/07-field.xml" "$OUT/07b-field.xml"
scroll_top
sleep 1
type_in_field "Field value" "Ahmed%sMohamed" 4
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE VALUE" 5 || true
sleep 1
dump_ui 08-saved
check "saved banner" "Saved Full name" "$OUT/08-saved.xml"
check "saved count 1" "1 / 15 FILLED" "$OUT/08-saved.xml"
check "saved value shown" "Ahmed Mohamed" "$OUT/08-saved.xml"

# email
scroll_top
sleep 1
tap_scroll "EMAIL" 4 || true
sleep 2
type_in_field "Field value" "amkderb@gmail.com" 4
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE VALUE" 5 || true
sleep 2
dump_ui 09-email
check "email saved value" "amkderb@gmail.com" "$OUT/09-email.xml"
check "email count 2" "2 / 15 FILLED" "$OUT/09-email.xml"

# phone
scroll_top
sleep 1
tap_scroll "PHONE NUMBER" 5 || true
sleep 2
type_in_field "Field value" "+201158161000" 4
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE VALUE" 5 || true
sleep 2
dump_ui 10-phone
list_nudge
dump_ui 10b-phone
check_any "phone saved value" "+201158161000" "$OUT/10-phone.xml" "$OUT/10b-phone.xml"
check "phone count 3" "3 / 15 FILLED" "$OUT/10-phone.xml"

# ---------- 3. sensitive mask + copy ----------
scroll_top
sleep 1
tap_scroll "FULL NAME" 4 || true
sleep 2
scroll_top
sleep 1
tap_scroll "Mask this field" 5 || true
sleep 2
tap_scroll "COPY VALUE" 3 || true
sleep 0.4
dump_ui 11-masked-copy
check "copy value banner" "Full name copied" "$OUT/11-masked-copy.xml"
tap_text "← BACK" exact || true
sleep 2
dump_ui 12-masked-list
check "masked value in list" "Ah•••d" "$OUT/12-masked-list.xml"
check_not "full value hidden in list" "Ahmed Mohamed" "$OUT/12-masked-list.xml"
check "masked badge" "MASKED" "$OUT/12-masked-list.xml"
check "quick copy row" "QUICK COPY" "$OUT/12-masked-list.xml"

# ---------- 3b. pin, move, note ----------
tap_scroll "FULL NAME" 4 || true
sleep 2
tap_scroll "PIN TO TOP" 4 || true
sleep 0.4
dump_ui 12b-pinned
check "pinned banner" "Full name pinned to top" "$OUT/12b-pinned.xml"
tap_scroll "MOVE UP" 3 || true
sleep 0.4
dump_ui 12c-moved
check "moved banner" "Moved Full name up" "$OUT/12c-moved.xml"
type_in_field "Field note" "Primary%sname%sforms" 3
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE NOTE" 4 || true
sleep 0.4
dump_ui 12d-note
check "note saved banner" "Note saved" "$OUT/12d-note.xml"
tap_text "← BACK" exact || true
sleep 2
dump_ui 12e-pinned-list
check "pinned section shown" "PINNED" "$OUT/12e-pinned-list.xml"
check "pinned value still masked" "Ah•••d" "$OUT/12e-pinned-list.xml"

# ---------- 4. search + egg + group filter ----------
scroll_top
sleep 1
type_in_field "Search fields" "email" 3
sleep 2
dump_ui 13-search
check "search finds email" "amkderb@gmail.com" "$OUT/13-search.xml"
check_not "search hides full name" "PINNED" "$OUT/13-search.xml"
tap_text "CLEAR" exact || true
sleep 1
tap_text "Search fields" exact || true
sleep 1
adb shell input text "pally" || true
sleep 0.4
dump_ui 14-egg-search
check "search egg fired" "EGG FOUND" "$OUT/14-egg-search.xml"
check "egg toast" "eggs found" "$OUT/14-egg-search.xml"
tap_text "CLEAR" exact || true
sleep 1
type_in_field "Search fields" "zzzzzz" 3
sleep 2
dump_ui 15-empty-search
check "empty search state" "NO FIELDS HERE" "$OUT/15-empty-search.xml"
list_nudge
dump_ui 15b-empty-search
check_any "main add field" "＋ ADD FIELD" "$OUT/15-empty-search.xml" "$OUT/15b-empty-search.xml"
check_any "main learned button" "LEARNED FIELDS (0)" "$OUT/15-empty-search.xml" "$OUT/15b-empty-search.xml"
tap_text "CLEAR" exact || true
sleep 1
list_top
sleep 1
tap_scroll "CONTACT" 3 || true
sleep 2
dump_ui 16-group
check "group filter shows email" "EMAIL" "$OUT/16-group.xml"
check_not "group filter hides personal" "PINNED" "$OUT/16-group.xml"
tap_scroll "ALL" 3 || true
sleep 2

# ---------- 5. profile switching ----------
list_top
sleep 1
tap_top_text "SCHOOL" || true
sleep 2
dump_ui 17-school
check "switched to school" "PROFILE: SCHOOL" "$OUT/17-school.xml"
check "school empty" "0 / 15 FILLED" "$OUT/17-school.xml"
check "school empty state" "NOTHING SAVED YET" "$OUT/17-school.xml"
tap_top_text "PERSONAL" || true
sleep 2
dump_ui 18-personal
check "switched back" "PROFILE: PERSONAL" "$OUT/18-personal.xml"
check "personal count back" "3 / 15 FILLED" "$OUT/18-personal.xml"

# ---------- 6. profiles tab: add profile ----------
tap_text "PROFILES" exact || true
sleep 2
shot 19-profiles 1
dump_ui 19-profiles
check "profiles title" "PROFILES" "$OUT/19-profiles.xml"
check "profiles new section" "NEW PROFILE" "$OUT/19-profiles.xml"
check "profiles add button" "ADD PROFILE" "$OUT/19-profiles.xml"
check "profiles list header" "YOUR PROFILES" "$OUT/19-profiles.xml"
check "profiles personal card" "PERSONAL" "$OUT/19-profiles.xml"
check "profiles active badge" "ACTIVE" "$OUT/19-profiles.xml"
check "profiles school card" "SCHOOL" "$OUT/19-profiles.xml"
type_in_field "New profile name" "Work" 3
sleep 1
scroll_top
sleep 1
tap_scroll "ADD PROFILE" 6 || true
sleep 1
dump_ui 20-profile-added
check "profile added banner" "Profile added: Work" "$OUT/20-profile-added.xml"
check "profile count 3" "3 PROFILE(S)" "$OUT/20-profile-added.xml"
scroll_down
sleep 1
dump_ui 20b-profile-added
scroll_down
sleep 1
dump_ui 20c-profile-added
check_any "work listed" "WORK" "$OUT/20b-profile-added.xml" "$OUT/20c-profile-added.xml"

# ---------- 7. add custom field ----------
tap_text "FIELDS" exact || true
sleep 2
scroll_top
sleep 1
tap_scroll "＋ ADD FIELD" 6 || true
sleep 2
shot 21-addfield 1
dump_ui 21-addfield
check "add field title" "ADD FIELD" "$OUT/21-addfield.xml"
check "add field new detail" "NEW DETAIL" "$OUT/21-addfield.xml"
check "add field match words" "Match words (optional)" "$OUT/21-addfield.xml"
check "add field save" "SAVE FIELD" "$OUT/21-addfield.xml"
type_in_field "New field label" "Passport" 4
sleep 1
type_in_field "Field value" "A12345678" 4
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE FIELD" 6 || true
sleep 0.4
dump_ui 22-custom-added
check "custom added banner" "Field added: Passport" "$OUT/22-custom-added.xml"
scroll_top
sleep 1
for i in b c d e f g; do
  scroll_down
  sleep 1
  dump_ui "22$i-custom-added"
done
CUST_XMLS="$OUT/22b-custom-added.xml $OUT/22c-custom-added.xml $OUT/22d-custom-added.xml $OUT/22e-custom-added.xml $OUT/22f-custom-added.xml $OUT/22g-custom-added.xml"
check_any "custom field listed" "PASSPORT" $CUST_XMLS
check_any "custom value listed" "A12345678" $CUST_XMLS
check_any "backup reminder shown" "BACKUP REMINDER" $CUST_XMLS

# ---------- 7b. optional card & address fields ----------
scroll_top
sleep 1
tap_scroll "＋ ADD CARD & ADDRESS FIELDS" 16 || true
sleep 0.4
dump_ui 22h-extras
check "extras added banner" "Added 9 card" "$OUT/22h-extras.xml"
scroll_top
sleep 1
type_in_field "Search fields" "card" 3
sleep 1.5
list_top
dump_ui 22i-extras-card
list_nudge
dump_ui 22i2-extras-card
list_nudge
dump_ui 22i3-extras-card
list_nudge
dump_ui 22i4-extras-card
CARD_XMLS="$OUT/22i-extras-card.xml $OUT/22i2-extras-card.xml $OUT/22i3-extras-card.xml $OUT/22i4-extras-card.xml"
check_any "extras cardholder" "CARDHOLDER NAME" $CARD_XMLS
check_any "extras card number" "CARD NUMBER" $CARD_XMLS
check_any "extras card cvv" "CARD CVV" $CARD_XMLS
list_top
sleep 1
tap_scroll "CARD NUMBER" 3 || true
sleep 2
dump_ui 22j-card-edit
check "card edit title" "CARD NUMBER" "$OUT/22j-card-edit.xml"
type_in_field "Field value" "4111111111111234" 4
sleep 1
scroll_top
sleep 1
tap_scroll "SAVE VALUE" 6 || true
sleep 0.4
dump_ui 22k-card-saved
check "card saved banner" "Saved Card number" "$OUT/22k-card-saved.xml"
type_in_field "Search fields" "card" 3
sleep 1.5
list_top
list_nudge
dump_ui 22l-card-search
check "card masked in list" "•••• 1234" "$OUT/22l-card-search.xml"
check "core count unchanged by extras" "4 / 15 FILLED" "$OUT/22l-card-search.xml"
tap_text "CLEAR" exact || true
sleep 1

# ---------- 8. ask pally redacted card ----------
scroll_top
sleep 1
tap_text "ASK PALLY" exact || true
sleep 2
shot 23-share 1
dump_ui 23-share
check "share title" "ASK PALLY" "$OUT/23-share.xml"
check "share card label" "[REDACTED SHARE CARD]" "$OUT/23-share.xml"
check "share profile line" "Profile: Personal" "$OUT/23-share.xml"
check "share masked name" "Ah•••d" "$OUT/23-share.xml"
check_not "share hides name" "Ahmed Mohamed" "$OUT/23-share.xml"
check_not "share hides email" "amkderb@gmail.com" "$OUT/23-share.xml"
check "share copy button" "COPY REDACTED CARD" "$OUT/23-share.xml"
check "share share button" "SHARE CARD" "$OUT/23-share.xml"
tap_text "COPY REDACTED CARD" exact || true
sleep 0.4
dump_ui 24-share-copied
check "share copied banner" "Redacted card copied" "$OUT/24-share-copied.xml"
tap_text "← BACK" exact || true
sleep 2

# ---------- 9. activity tab ----------
tap_text "ACTIVITY" exact || true
sleep 2
shot 25-activity 1
dump_ui 25-activity
check "activity title" "ACTIVITY" "$OUT/25-activity.xml"
check "activity offered card" "WHERE AUTOFILL WAS OFFERED" "$OUT/25-activity.xml"
check "activity offered empty" "NO SUGGESTIONS YET" "$OUT/25-activity.xml"
check "activity log header" "Autofill &amp; usage log" "$OUT/25-activity.xml"
check "activity saved entry" "SAVED" "$OUT/25-activity.xml"
check "activity switched entry" "SWITCHED" "$OUT/25-activity.xml"
check "activity profile added entry" "PROFILE ADDED" "$OUT/25-activity.xml"
check "activity custom added entry" "CUSTOM ADDED" "$OUT/25-activity.xml"
tap_text "SUGGESTED" exact || true
sleep 1.5
dump_ui 25b-activity-filled
check "log filter empty" "NO MATCHING EVENTS" "$OUT/25b-activity-filled.xml"
tap_text "COPIED" exact || true
sleep 1.5
dump_ui 25c-activity-copied
check "log filter shows copy row" "Full name" "$OUT/25c-activity-copied.xml"
tap_text "ALL" exact || true
sleep 1

# ---------- 10. settings ----------
tap_text "SETTINGS" exact || true
sleep 2
shot 26-settings 1
dump_ui 26-settings
check "settings title" "SETTINGS" "$OUT/26-settings.xml"
check "settings lock now" "LOCK NOW" "$OUT/26-settings.xml"
check "settings instant lock" "Instant lock when leaving" "$OUT/26-settings.xml"
check "settings autofill on" "Autofill service: ON" "$OUT/26-settings.xml"
check "settings autofill toggle" "Offer autofill suggestions" "$OUT/26-settings.xml"
check "settings always asks" "Always asks" "$OUT/26-settings.xml"
check "settings open autofill" "OPEN AUTOFILL SETTINGS" "$OUT/26-settings.xml"
check "settings learner off" "Field learner: OFF" "$OUT/26-settings.xml"
check "settings learner toggle" "Learn as I type" "$OUT/26-settings.xml"
scroll_down
sleep 1
dump_ui 26b-settings
for s in c d e f g h; do
  scroll_down
  sleep 1
  dump_ui "26$s-settings"
done
SET_XMLS="$OUT/26-settings.xml $OUT/26b-settings.xml $OUT/26c-settings.xml $OUT/26d-settings.xml $OUT/26e-settings.xml $OUT/26f-settings.xml $OUT/26g-settings.xml $OUT/26h-settings.xml"
check_any "settings accessibility button" "OPEN ACCESSIBILITY SETTINGS" $SET_XMLS
check_any "settings learned button" "LEARNED (" $SET_XMLS
check_any "settings feedback toggle" "Vibration &amp; sound" $SET_XMLS
check_any "settings share card entry" "OPEN SHARE CARD" $SET_XMLS
check_any "settings eggs counter" "EGGS FOUND" $SET_XMLS
check_any "settings eggs log" "EGGS LOG" $SET_XMLS
check_any "settings app rules entry" "APP RULES (" $SET_XMLS
check_any "settings last backup line" "Last backup:" $SET_XMLS
check_any "settings backup entry" "ENCRYPTED BACKUP" $SET_XMLS
check_any "settings clear all" "CLEAR ALL FIELDS" $SET_XMLS
check_any "settings version" "AUTOFILL v1.4" $SET_XMLS

# toggle autofill off and on
scroll_top
sleep 1
tap_scroll "Offer autofill suggestions" 5 || true
sleep 2
dump_ui 27-autofill-off
check "autofill off label" "Autofill service: OFF" "$OUT/27-autofill-off.xml"
tap_scroll "Offer autofill suggestions" 3 || true
sleep 2
dump_ui 27b-autofill-on
check "autofill on label" "Autofill service: ON" "$OUT/27b-autofill-on.xml"

# eggs log
scroll_top
sleep 1
tap_scroll "EGGS LOG" 8 || true
sleep 2
shot 28-eggs 1
dump_ui 28-eggs
check "eggs log header" "EGG OF THE DAY" "$OUT/28-eggs.xml"
check "eggs log hint" "HINT:" "$OUT/28-eggs.xml"
check "eggs log locked" "???" "$OUT/28-eggs.xml"
check "eggs log count" "/157" "$OUT/28-eggs.xml"
tap_text "← BACK" exact || true
sleep 2

# app rules screen
scroll_top
sleep 1
for _i in 1 2 3 4 5 6 7; do
  if tap_text "APP RULES (" contains; then break; fi
  scroll_down
  sleep 1
done
sleep 2
dump_ui 28b-apprules
check "app rules title" "APP RULES" "$OUT/28b-apprules.xml"
check "app rules empty state" "NO APPS SEEN YET" "$OUT/28b-apprules.xml"
check "app rules how" "HOW EACH RULE WORKS" "$OUT/28b-apprules.xml"
tap_text "← BACK" exact || true
sleep 2

# backup
scroll_top
sleep 1
tap_scroll "ENCRYPTED BACKUP" 14 || true
sleep 2
dump_ui 29-backup
check "backup title" "ENCRYPTED BACKUP" "$OUT/29-backup.xml"
check "backup export button" "EXPORT BACKUP" "$OUT/29-backup.xml"
type_in_field "Export password field" "testpass" 4
sleep 1
scroll_top
sleep 1
tap_scroll "EXPORT BACKUP" 4 || true
sleep 2
dump_ui 30-backup-done
check "backup saved text" "Saved backup:" "$OUT/30-backup-done.xml"
check "backup share button" "SHARE BACKUP" "$OUT/30-backup-done.xml"
adb shell run-as $PKG ls files/export 2>/dev/null | tr -d '\r' > "$OUT/backup_ls.txt" || true
if grep -qi "autofill-backup" "$OUT/backup_ls.txt"; then echo "backup file written: YES" >> "$OUT/checks.txt"; else echo "backup file written: NO" >> "$OUT/checks.txt"; fi
BK=$(adb shell run-as $PKG ls files/export 2>/dev/null | tr -d '\r' | grep -i "autofill-backup" | head -1 || true)
if [ -n "$BK" ]; then adb shell run-as $PKG cat "files/export/$BK" > "$OUT/backup_file.txt" 2>/dev/null || true; fi
check_not "backup encrypted at rest" "Ahmed Mohamed" "$OUT/backup_file.txt"
if grep -qF '"ct"' "$OUT/backup_file.txt"; then echo "backup has ciphertext: YES" >> "$OUT/checks.txt"; else echo "backup has ciphertext: NO" >> "$OUT/checks.txt"; fi
tap_text "← BACK" exact || true
sleep 2

# ---------- 11. lock, wrong pin, recover screen, unlock ----------
scroll_top
sleep 1
tap_scroll "LOCK NOW" 7 || true
sleep 2
shot 31-lock 1
dump_ui 31-lock
check "lock title" "AUTOFILL" "$OUT/31-lock.xml"
check "lock system tag" "SYSTEM LOCKED" "$OUT/31-lock.xml"
check "lock enter pin" "ENTER YOUR PIN" "$OUT/31-lock.xml"
type_pin "111111"
sleep 2
dump_ui 32-wrong
check "wrong pin message" "Wrong PIN" "$OUT/32-wrong.xml"
tap_text "FORGOT PIN? USE RECOVERY CODE" exact || true
sleep 2
dump_ui 33-recover
check "recover screen" "RECOVERY CODE" "$OUT/33-recover.xml"
check "recover back" "← BACK" "$OUT/33-recover.xml"
tap_text "← BACK" exact || true
sleep 2
type_pin "123456"
sleep 3
dump_ui 34-unlocked
check "unlocked shows app" "PROFILE: PERSONAL" "$OUT/34-unlocked.xml"

# ---------- 11b. paste details screen ----------
scroll_top
sleep 1
tap_scroll "PASTE DETAILS" 30 || true
sleep 2
dump_ui 35-paste
check "paste title" "PASTE DETAILS" "$OUT/35-paste.xml"
check "paste example" "Example:" "$OUT/35-paste.xml"
check "paste block label" "FORM BLOCK" "$OUT/35-paste.xml"
check "paste clipboard button" "IMPORT FROM CLIPBOARD" "$OUT/35-paste.xml"
check "paste import button" "IMPORT BLOCK" "$OUT/35-paste.xml"
tap_text "← BACK" exact || true
sleep 2

# ---------- 12. on-device storage + service checks ----------
adb shell run-as $PKG ls files 2>/dev/null | tr -d '\r' > "$OUT/files_ls.txt" || true
if grep -qx "autofill.json" "$OUT/files_ls.txt"; then echo "autofill.json written: YES" >> "$OUT/checks.txt"; else echo "autofill.json written: NO" >> "$OUT/checks.txt"; fi
adb shell run-as $PKG cat files/autofill.json > "$OUT/vault_json.txt" 2>/dev/null || true
check_not "vault json no plain name" "Ahmed Mohamed" "$OUT/vault_json.txt"
check_not "vault json no plain email" "amkderb@gmail.com" "$OUT/vault_json.txt"
check_not "vault json no plain phone" "+201158161000" "$OUT/vault_json.txt"
check_not "vault json no plain custom" "A12345678" "$OUT/vault_json.txt"
check_not "vault json no plain card" "4111111111111234" "$OUT/vault_json.txt"
if grep -qE '"v":"[ks]:' "$OUT/vault_json.txt"; then echo "values encrypted with iv+ct: YES" >> "$OUT/checks.txt"; else echo "values encrypted with iv+ct: NO" >> "$OUT/checks.txt"; fi
if grep -qF '"pinHash"' "$OUT/vault_json.txt" && ! grep -qF '"123456"' "$OUT/vault_json.txt"; then echo "pin stored hashed only: YES" >> "$OUT/checks.txt"; else echo "pin stored hashed only: NO" >> "$OUT/checks.txt"; fi
if grep -qF '"profiles"' "$OUT/vault_json.txt" && grep -qF '"Work"' "$OUT/vault_json.txt"; then echo "profiles persisted: YES" >> "$OUT/checks.txt"; else echo "profiles persisted: NO" >> "$OUT/checks.txt"; fi
if grep -qF '"eggs"' "$OUT/vault_json.txt" && grep -qF '"q_pally"' "$OUT/vault_json.txt"; then echo "eggs persisted: YES" >> "$OUT/checks.txt"; else echo "eggs persisted: NO" >> "$OUT/checks.txt"; fi

adb shell dumpsys package $PKG 2>/dev/null | grep -i "AutoFillService" > "$OUT/svc_pkg.txt" || true
if [ -s "$OUT/svc_pkg.txt" ]; then echo "autofill service declared: YES" >> "$OUT/checks.txt"; else echo "autofill service declared: NO" >> "$OUT/checks.txt"; fi
adb shell dumpsys package $PKG 2>/dev/null | grep -i "LearnService" > "$OUT/learn_pkg.txt" || true
if [ -s "$OUT/learn_pkg.txt" ]; then echo "learn service declared: YES" >> "$OUT/checks.txt"; else echo "learn service declared: NO" >> "$OUT/checks.txt"; fi
if adb shell dumpsys package $PKG 2>/dev/null | grep -qE "android.permission.INTERNET"; then echo "no internet permission: NO" >> "$OUT/checks.txt"; else echo "no internet permission: YES" >> "$OUT/checks.txt"; fi

adb shell settings put secure autofill_service "$PKG/.AutoFillService" >/dev/null 2>&1 || true
sleep 3
adb shell dumpsys autofill 2>/dev/null | grep -i "com.ace.autofill" > "$OUT/autofill_dump.txt" || true
if [ -s "$OUT/autofill_dump.txt" ]; then echo "autofill service active in system: YES" >> "$OUT/checks.txt"; else echo "autofill service active in system: NO" >> "$OUT/checks.txt"; fi

adb shell settings put secure enabled_accessibility_services "$PKG/.LearnService" >/dev/null 2>&1 || true
adb shell settings put secure accessibility_enabled 1 >/dev/null 2>&1 || true
sleep 3
adb shell dumpsys accessibility 2>/dev/null | grep -i "autofill" > "$OUT/access.txt" || true
if [ -s "$OUT/access.txt" ]; then echo "learn service bound: YES" >> "$OUT/checks.txt"; else echo "learn service bound: NO" >> "$OUT/checks.txt"; fi

# ---------- logs ----------
adb logcat -d | grep -i "FATAL EXCEPTION" > "$OUT/crash.txt" || true
adb logcat -d > "$OUT/logcat.txt" || true
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
echo "pid: $PID" > "$OUT/pid.txt"
if [ -n "$PID" ]; then echo "app alive at end: YES" >> "$OUT/checks.txt"; else echo "app alive at end: NO" >> "$OUT/checks.txt"; fi
if [ -s "$OUT/crash.txt" ]; then echo "crash: YES" >> "$OUT/checks.txt"; else echo "crash: NO" >> "$OUT/checks.txt"; fi
echo "--- checks ---"
cat "$OUT/checks.txt" || true
echo "--- taps ---"
cat "$OUT/taps.txt" || true
if [ -s "$OUT/crash.txt" ]; then exit 1; fi
exit 0
