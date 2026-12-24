p = 'scripts/gauntlet.sh'
s = open(p, encoding='utf-8').read()
old = '''tap_scroll "SAVE VALUE" 5 || true
sleep 2
dump_ui 08-saved'''
new = '''tap_scroll "SAVE VALUE" 5 || true
sleep 1
dump_ui 08-saved'''
assert old in s, 'SAVE VALUE -> 08-saved block missing'
s = s.replace(old, new, 1)
open(p, 'w', encoding='utf-8').write(s)
print('patched gauntlet saved-banner wait')
