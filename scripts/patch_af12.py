def rd(p):
    return open(p, encoding='utf-8').read()


def wr(p, s):
    open(p, 'w', encoding='utf-8').write(s)


# 1. FieldsScreen: scroll the fields list back to top when the search, group filter,
#    all-profiles toggle or active profile changes, so results never hide above the fold.
p = 'app/src/main/java/com/ace/autofill/FillScreens.kt'
s = rd(p)
old = '''        val q = query.trim()
        val across = allProfiles && q.isNotEmpty()'''
new = '''        val q = query.trim()
        val listScroll = rememberScrollState()
        LaunchedEffect(q, groupFilter, allProfiles, activeId) { listScroll.scrollTo(0) }
        val across = allProfiles && q.isNotEmpty()'''
assert old in s, 'q anchor missing'
s = s.replace(old, new, 1)
old = '''        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (store.filledCount(activeId) == 0 && q.isEmpty() && groupFilter == "ALL") {'''
new = '''        Column(Modifier.weight(1f).verticalScroll(listScroll).padding(bottom = 24.dp)) {
            if (store.filledCount(activeId) == 0 && q.isEmpty() && groupFilter == "ALL") {'''
assert old in s, 'Column anchor missing'
s = s.replace(old, new, 1)
wr(p, s)

# 2. version 1.2 / code 3
p = 'app/build.gradle.kts'
s = rd(p)
assert 'versionCode = 2' in s and 'versionName = "1.1"' in s, 'version anchors missing'
s = s.replace('versionCode = 2', 'versionCode = 3', 1).replace('versionName = "1.1"', 'versionName = "1.2"', 1)
wr(p, s)

# 3. settings version label
p = 'app/src/main/java/com/ace/autofill/OtherScreens.kt'
s = rd(p)
assert 'AUTOFILL v1.1' in s, 'settings version anchor missing'
s = s.replace('AUTOFILL v1.1', 'AUTOFILL v1.2', 1)
wr(p, s)

# 4. gauntlet script helpers, profile banner wait, version needle
p = 'scripts/gauntlet.sh'
s = rd(p)
old = '''list_top() {
  for _i in 1 2 3 4 5 6 7; do
    adb shell input swipe $((W / 2)) $((H * 42 / 100)) $((W / 2)) $((H * 34 / 100)) 220 || true
  done
  sleep 2
}'''
new = '''list_top() {
  for _i in 1 2 3 4 5; do
    adb shell input swipe $((W / 2)) $((H * 40 / 100)) $((W / 2)) $((H * 54 / 100)) 220 || true
  done
  sleep 2
}'''
assert old in s, 'list_top missing'
s = s.replace(old, new, 1)
old = '''list_nudge() {
  adb shell input swipe $((W / 2)) $((H * 44 / 100)) $((W / 2)) $((H * 38 / 100)) 300 || true
  sleep 2
}'''
new = '''list_nudge() {
  adb shell input swipe $((W / 2)) $((H * 54 / 100)) $((W / 2)) $((H * 40 / 100)) 300 || true
  sleep 2
}'''
assert old in s, 'list_nudge missing'
s = s.replace(old, new, 1)
old = '''tap_scroll "ADD PROFILE" 6 || true
sleep 4
dump_ui 20-profile-added'''
new = '''tap_scroll "ADD PROFILE" 6 || true
sleep 1
dump_ui 20-profile-added'''
assert old in s, 'profile sleep missing'
s = s.replace(old, new, 1)
old = 'check_any "settings version" "AUTOFILL v1.1" $SET_XMLS'
new = 'check_any "settings version" "AUTOFILL v1.2" $SET_XMLS'
assert old in s, 'version needle missing'
s = s.replace(old, new, 1)
wr(p, s)

print('patched AutoFill 1.2')
