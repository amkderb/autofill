def patch(path, pairs):
    s = open(path).read()
    for a, b in pairs:
        assert a in s, (path, a[:60])
        s = s.replace(a, b)
    open(path, 'w').write(s)

patch('app/src/main/java/com/ace/autofill/VaultStore.kt', [
    ('fun setLockOnLeave(on: Boolean) { lockOnLeave = on; save() }', 'fun changeLockOnLeave(on: Boolean) { lockOnLeave = on; save() }'),
])
patch('app/src/main/java/com/ace/autofill/OtherScreens.kt', [
    ('store.setLockOnLeave(it)', 'store.changeLockOnLeave(it)'),
])
print('patched 2')
