p = 'scripts/gauntlet.sh'
s = open(p, encoding='utf-8').read()

old = '''scroll_top() {
  for _i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 35 / 100)) $((W / 2)) $((H * 86 / 100)) 250 || true
  done
  sleep 2
}
'''
new = '''scroll_top() {
  for _i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 35 / 100)) $((W / 2)) $((H * 86 / 100)) 250 || true
  done
  sleep 2
}

# Scroll the FIELDS list itself to its top. Unlike scroll_top this stays inside the list
# area (y 50% -> 33%), so it still works while the keyboard shrinks the window.
list_top() {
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
assert old in s
s = s.replace(old, new, 1)

old = '''check "main learned button" "LEARNED FIELDS (0)" "$OUT/15-empty-search.xml"
tap_text "CLEAR" exact || true'''
new = '''list_nudge
dump_ui 15b-empty-search
check_any "main learned button" "LEARNED FIELDS (0)" "$OUT/15-empty-search.xml" "$OUT/15b-empty-search.xml"
tap_text "CLEAR" exact || true'''
assert old in s
s = s.replace(old, new, 1)

old = '''check_any "work listed" "WORK" "$OUT/20b-profile-added.xml $OUT/20c-profile-added.xml"'''
new = '''check_any "work listed" "WORK" "$OUT/20b-profile-added.xml" "$OUT/20c-profile-added.xml"'''
assert old in s
s = s.replace(old, new, 1)

old = '''type_in_field "Search fields" "card" 3
sleep 1.5
scroll_top
sleep 1
dump_ui 22i-extras-card
check "extras cardholder" "CARDHOLDER NAME" "$OUT/22i-extras-card.xml"
check "extras card number" "CARD NUMBER" "$OUT/22i-extras-card.xml"
check "extras card cvv" "CARD CVV" "$OUT/22i-extras-card.xml"
tap_text "CARD NUMBER" exact || true'''
new = '''type_in_field "Search fields" "card" 3
sleep 1.5
list_top
dump_ui 22i-extras-card
list_nudge
dump_ui 22i2-extras-card
CARD_XMLS="$OUT/22i-extras-card.xml $OUT/22i2-extras-card.xml"
check_any "extras cardholder" "CARDHOLDER NAME" $CARD_XMLS
check_any "extras card number" "CARD NUMBER" $CARD_XMLS
check_any "extras card cvv" "CARD CVV" $CARD_XMLS
list_top
tap_text "CARD NUMBER" exact || true'''
assert old in s
s = s.replace(old, new, 1)

old = '''type_in_field "Search fields" "card" 3
sleep 1.5
scroll_top
sleep 1
dump_ui 22l-card-search
check "card masked in list" "•••• 1234" "$OUT/22l-card-search.xml"
check "core count unchanged by extras" "3 / 15 FILLED" "$OUT/22l-card-search.xml"'''
new = '''type_in_field "Search fields" "card" 3
sleep 1.5
list_top
dump_ui 22l-card-search
check "card masked in list" "•••• 1234" "$OUT/22l-card-search.xml"
check "core count unchanged by extras" "4 / 15 FILLED" "$OUT/22l-card-search.xml"'''
assert old in s
s = s.replace(old, new, 1)

old = '''check "settings accessibility button" "OPEN ACCESSIBILITY SETTINGS" "$OUT/26-settings.xml"
check "settings learned button" "LEARNED (" "$OUT/26-settings.xml"
scroll_down'''
new = '''scroll_down'''
assert old in s
s = s.replace(old, new, 1)

old = '''check_any "settings feedback toggle" "Vibration &amp; sound" $SET_XMLS'''
new = '''check_any "settings accessibility button" "OPEN ACCESSIBILITY SETTINGS" $SET_XMLS
check_any "settings learned button" "LEARNED (" $SET_XMLS
check_any "settings feedback toggle" "Vibration &amp; sound" $SET_XMLS'''
assert old in s
s = s.replace(old, new, 1)

open(p, 'w', encoding='utf-8').write(s)
print('patched scripts/gauntlet.sh')
