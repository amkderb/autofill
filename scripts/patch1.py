def patch(path, pairs):
    s = open(path).read()
    for a, b in pairs:
        assert a in s, (path, a[:60])
        s = s.replace(a, b, 1)
    open(path, 'w').write(s)

patch('app/src/main/java/com/ace/autofill/MainActivity.kt', [
    ('import androidx.compose.foundation.layout.fillMaxSize\n', 'import androidx.compose.foundation.layout.fillMaxSize\nimport androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.height\n'),
])
patch('app/src/main/java/com/ace/autofill/OtherScreens.kt', [
    ('if (store.addProfile(newName, newColor)) {', 'if (store.addProfile(newName, newColor) != null) {'),
    ('putExtra(Settings.EXTRA_AUTOFILL_SERVICE, ComponentName(ctx, AutoFillService::class.java))', 'putExtra("android.provider.extra.AUTOFILL_SERVICE", ComponentName(ctx, AutoFillService::class.java))'),
])
patch('app/src/main/java/com/ace/autofill/Ui.kt', [
    ('import androidx.compose.runtime.remember\n', 'import androidx.compose.runtime.remember\nimport androidx.compose.runtime.setValue\n'),
])
print('patched')
