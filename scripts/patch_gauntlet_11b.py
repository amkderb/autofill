p = 'scripts/gauntlet.sh'
s = open(p, encoding='utf-8').read()

old = '''list_top() {
  for _i in 1 2 3 4 5; do
    adb shell input swipe $((W / 2)) $((H * 50 / 100)) $((W / 2)) $((H * 33 / 100)) 220 || true
  done
  sleep 2
}

# One short drag up inside the list area, to see rows just below the keyboard fold.
list_nudge() {
  adb shell input swipe $((W / 2)) $((H * 52 / 100)) $((W / 2)) $((H * 36 / 100)) 300 || true
  sleep 1
}
'''
new = '''list_top() {
  for _i in 1 2 3 4 5 6 7; do
    adb shell input swipe $((W / 2)) $((H * 42 / 100)) $((W / 2)) $((H * 34 / 100)) 220 || true
  done
  sleep 2
}

# One short drag up inside the list area, to see rows just below the keyboard fold.
list_nudge() {
  adb shell input swipe $((W / 2)) $((H * 44 / 100)) $((W / 2)) $((H * 38 / 100)) 300 || true
  sleep 2
}
'''
assert old in s
s = s.replace(old, new, 1)

old = '''tap_text "CLEAR" exact || true
sleep 1
scroll_top
sleep 1
tap_scroll "CONTACT" 3 || true'''
new = '''tap_text "CLEAR" exact || true
sleep 1
list_top
sleep 1
tap_scroll "CONTACT" 3 || true'''
assert old in s
s = s.replace(old, new, 1)

old = '''# ---------- 5. profile switching ----------
scroll_top
sleep 1
tap_top_text "SCHOOL" || true'''
new = '''# ---------- 5. profile switching ----------
list_top
sleep 1
tap_top_text "SCHOOL" || true'''
assert old in s
s = s.replace(old, new, 1)

old = '''dump_ui 10-phone
check "phone saved value" "+201158161000" "$OUT/10-phone.xml"
check "phone count 3" "3 / 15 FILLED" "$OUT/10-phone.xml"'''
new = '''dump_ui 10-phone
list_nudge
dump_ui 10b-phone
check_any "phone saved value" "+201158161000" "$OUT/10-phone.xml" "$OUT/10b-phone.xml"
check "phone count 3" "3 / 15 FILLED" "$OUT/10-phone.xml"'''
assert old in s
s = s.replace(old, new, 1)

old = '''tap_scroll "ADD PROFILE" 6 || true
sleep 2
dump_ui 20-profile-added'''
new = '''tap_scroll "ADD PROFILE" 6 || true
sleep 4
dump_ui 20-profile-added'''
assert old in s
s = s.replace(old, new, 1)

old = '''list_top
dump_ui 22i-extras-card
list_nudge
dump_ui 22i2-extras-card
CARD_XMLS="$OUT/22i-extras-card.xml $OUT/22i2-extras-card.xml"
check_any "extras cardholder" "CARDHOLDER NAME" $CARD_XMLS
check_any "extras card number" "CARD NUMBER" $CARD_XMLS
check_any "extras card cvv" "CARD CVV" $CARD_XMLS
list_top
tap_text "CARD NUMBER" exact || true'''
new = '''list_top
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
list_nudge
tap_text "CARD NUMBER" exact || true'''
assert old in s
s = s.replace(old, new, 1)

old = '''list_top
dump_ui 22l-card-search'''
new = '''list_top
list_nudge
dump_ui 22l-card-search'''
assert old in s
s = s.replace(old, new, 1)

open(p, 'w', encoding='utf-8').write(s)
print('patched scripts/gauntlet.sh (b)')
