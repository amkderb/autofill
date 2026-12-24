package com.ace.autofill

import android.app.assist.AssistStructure
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews

class AutoFillService : AutofillService() {

    private data class ParsedNode(
        val id: AutofillId,
        val signal: String,
        val text: String,
        val password: Boolean,
        val webDomain: String = ""
    )

    private fun collect(structure: AssistStructure): List<ParsedNode> {
        val out = mutableListOf<ParsedNode>()
        fun walk(v: AssistStructure.ViewNode) {
            try {
                val aid = v.autofillId
                val type = v.autofillType
                if (aid != null && type == View.AUTOFILL_TYPE_TEXT) {
                    val hint = v.hint?.toString() ?: ""
                    val idEntry = v.idEntry ?: ""
                    val hints = try {
                        v.autofillHints?.joinToString(" ") ?: ""
                    } catch (_: Throwable) {
                        ""
                    }
                    val cls = v.className ?: ""
                    val text = v.text?.toString() ?: ""
                    val signal = "$hint $idEntry $hints $cls".lowercase()
                    val password = signal.contains("password") || cls.contains("Password")
                    val wd = try {
                        v.webDomain?.toString() ?: ""
                    } catch (_: Throwable) {
                        ""
                    }
                    out.add(ParsedNode(aid, signal, text, password, wd))
                }
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            } catch (_: Throwable) {
            }
        }
        try {
            for (i in 0 until structure.windowNodeCount) {
                val root = structure.getWindowNodeAt(i).rootViewNode
                if (root != null) walk(root)
            }
        } catch (_: Throwable) {
        }
        return out
    }

    private fun matchField(store: VaultStore, profileId: String, node: ParsedNode): FillField? {
        val key = FieldMatcher.matchKey(node.signal)
        if (key != null) {
            val f = store.fields.firstOrNull { it.profileId == profileId && it.builtin && it.key == key && it.isFilled() }
            if (f != null) return f
        }
        // custom fields: any match word in the signal, or the label itself
        val custom = store.fields.firstOrNull { f ->
            f.profileId == profileId && !f.builtin && f.isFilled() && (
                (f.matchWords.isNotBlank() && f.matchWords.split(",", " ").map { it.trim().lowercase() }.filter { it.length >= 2 }.any { node.signal.contains(it) }) ||
                    (f.label.isNotBlank() && f.label.length >= 3 && node.signal.contains(f.label.lowercase()))
            )
        }
        if (custom != null) return custom
        // a built-in field whose label the form shows (for ones without keywords)
        return store.fields.firstOrNull { f ->
            f.profileId == profileId && f.builtin && f.isFilled() && f.label.length >= 4 && node.signal.contains(f.label.lowercase())
        }
    }

    private fun birthdayPart(signal: String): String? {
        val s = signal.replace("_", " ").replace("-", " ")
        val day = s.contains("birthdateday") || s.contains("dobday") || s.contains("dob day") || s.contains("birth day") ||
            s.contains("birthday day") || s.contains("day of birth") || s.contains("dayofbirth")
        val month = s.contains("birthdatemonth") || s.contains("dobmonth") || s.contains("dob month") || s.contains("birth month") ||
            s.contains("birthday month") || s.contains("month of birth") || s.contains("monthofbirth")
        val year = s.contains("birthdateyear") || s.contains("dobyear") || s.contains("dob year") || s.contains("birth year") ||
            s.contains("birthday year") || s.contains("year of birth") || s.contains("yearofbirth")
        return when {
            day -> "day"
            month -> "month"
            year -> "year"
            else -> null
        }
    }

    // Returns the field, the value to fill, and whether it is a split birthday part (day/month/year).
    private fun resolveField(store: VaultStore, profileId: String, node: ParsedNode): Triple<FillField, String, Boolean>? {
        val part = birthdayPart(node.signal)
        if (part != null) {
            val f = store.fields.firstOrNull { it.profileId == profileId && it.builtin && it.key == FieldKind.BIRTHDAY.key && it.isFilled() }
            if (f != null) {
                val bp = VaultUtil.parseBirthday(f.value)
                if (bp != null) {
                    val v = when (part) {
                        "day" -> bp.day
                        "month" -> bp.month
                        "year" -> bp.year
                        else -> ""
                    }
                    if (v.isNotBlank()) return Triple(f, v, true)
                }
            }
        }
        val field = matchField(store, profileId, node) ?: return null
        return Triple(field, field.value, false)
    }

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        try {
            val store = VaultStore.get(applicationContext)
            if (!store.hasVault || !store.autofillOn) {
                callback.onSuccess(null)
                return
            }
            val structure = request.fillContexts.lastOrNull()?.structure
            if (structure == null) {
                callback.onSuccess(null)
                return
            }
            val nodes = collect(structure)
            if (nodes.isEmpty()) {
                callback.onSuccess(null)
                return
            }
            val pkg = try {
                structure.activityComponent?.packageName ?: ""
            } catch (_: Throwable) {
                ""
            }
            val domain = nodes.firstOrNull { it.webDomain.isNotBlank() }?.webDomain ?: ""
            if (domain.isNotBlank()) store.main.post { store.recordDomain(domain) }
            val domRule = if (domain.isNotBlank()) store.domainRule(domain) else ""
            val appRuleMode = if (pkg.isNotBlank()) store.appRule(pkg) else "ASK"
            val rule = if (domRule.isNotBlank()) domRule else appRuleMode
            if (rule == "OFF") {
                callback.onSuccess(null)
                return
            }
            val quick = rule == "QUICK"
            val targets = if (quick) listOfNotNull(store.activeProfile()) else store.profiles
            val response = FillResponse.Builder()
            var datasets = 0
            for (profile in targets) {
                val picked = mutableListOf<Pair<AutofillId, String>>()
                val pickedKeys = mutableListOf<String>()
                val usedFieldIds = mutableSetOf<String>()
                for (n in nodes) {
                    if (n.password) continue
                    val hit = resolveField(store, profile.id, n) ?: continue
                    val field = hit.first
                    if (!hit.third && !usedFieldIds.add(field.id)) continue
                    picked.add(Pair(n.id, hit.second))
                    pickedKeys.add(field.key)
                }
                if (picked.isEmpty()) continue
                store.main.post { store.recordOffer(profile.name, pickedKeys.toList(), pkg, domain) }
                val card4 = store.fields.firstOrNull { it.profileId == profile.id && it.key == FieldKind.CARD_NUMBER.key && it.isFilled() }
                    ?.value?.filter { it.isDigit() }?.takeLast(4)
                val cardTail = if (!card4.isNullOrEmpty()) " · •••• $card4" else ""
                val siteTail = if (domain.isNotBlank()) " · ${store.normDomain(domain)}" else ""
                val rv = RemoteViews(packageName, R.layout.autofill_dataset)
                if (quick) {
                    rv.setTextViewText(R.id.dataset_text, "QUICK FILL · ${profile.name} · ${picked.size} field(s)$cardTail")
                    rv.setTextViewText(R.id.dataset_sub, "QUICK FILL ON THIS ${if (domain.isNotBlank()) "SITE${siteTail}" else "APP"} · TAP TO APPLY")
                } else {
                    rv.setTextViewText(R.id.dataset_text, "AutoFill · ${profile.name} · ${picked.size} field(s)$cardTail")
                    rv.setTextViewText(R.id.dataset_sub, "TAP TO FILL · NEVER AUTOMATIC${if (domain.isNotBlank()) siteTail else ""}")
                }
                val b = Dataset.Builder(rv)
                for ((aid, value) in picked) {
                    try {
                        b.setValue(aid, AutofillValue.forText(value))
                    } catch (_: Throwable) {
                    }
                }
                try {
                    response.addDataset(b.build())
                    datasets += 1
                } catch (_: Throwable) {
                }
            }
            if (datasets == 0) {
                callback.onSuccess(null)
                return
            }
            callback.onSuccess(response.build())
        } catch (_: Throwable) {
            callback.onSuccess(null)
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        try {
            val store = VaultStore.get(applicationContext)
            if (store.hasVault) {
                val structure = request.fillContexts.lastOrNull()?.structure
                val nodes = if (structure != null) collect(structure) else emptyList()
                val pkg = try {
                    structure?.activityComponent?.packageName ?: ""
                } catch (_: Throwable) {
                    ""
                }
                val found = mutableListOf<Triple<String, String, String>>()
                for (n in nodes) {
                    if (n.password) continue
                    val v = n.text.trim()
                    if (v.isEmpty() || v.length > 120) continue
                    if (store.fields.any { it.isFilled() && it.value == v }) continue
                    if (found.any { it.third == v }) continue
                    found.add(Triple(VaultUtil.guessLabel(n.signal), n.signal, v))
                }
                if (found.isNotEmpty()) {
                    store.main.post {
                        for ((label, signal, value) in found) {
                            store.addCandidate(label, signal, value, "Form save", pkg)
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        callback.onSuccess()
    }
}
