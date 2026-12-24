package com.ace.autofill

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

// Optional helper: notices new text typed into form fields and offers to save it.
// It never saves anything by itself - candidates wait in the vault until approved.
class LearnService : AccessibilityService() {

    private var lastText = ""
    private var lastAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
            val store = VaultStore.get(applicationContext)
            if (!store.hasVault || !store.learnOn) return
            if (event.packageName?.toString() == packageName) return
            val node = event.source ?: return
            if (node.isPassword) return
            val text = event.text?.lastOrNull()?.toString()?.trim() ?: return
            if (text.length < 2 || text.length > 80) return
            val now = System.currentTimeMillis()
            if (text == lastText && now - lastAt < 4000) return
            val hint = node.hintText?.toString() ?: ""
            val desc = node.contentDescription?.toString() ?: ""
            val vid = try {
                node.viewIdResourceName ?: ""
            } catch (_: Throwable) {
                ""
            }
            val signal = "$hint $desc $vid".trim()
            val interesting = signal.isNotBlank() || VaultUtil.looksLikeEmail(text) || VaultUtil.looksLikePhone(text) || VaultUtil.looksLikeUrl(text)
            if (!interesting) return
            lastText = text
            lastAt = now
            val fallback = when {
                VaultUtil.looksLikeEmail(text) -> "email"
                VaultUtil.looksLikePhone(text) -> "phone"
                VaultUtil.looksLikeUrl(text) -> "website"
                else -> "text"
            }
            val label = VaultUtil.guessLabel(signal.ifBlank { fallback })
            val pkg = event.packageName?.toString() ?: ""
            store.main.post { store.addCandidate(label, signal, text, "Typed", pkg) }
        } catch (_: Throwable) {
        }
    }

    override fun onInterrupt() {
    }
}
