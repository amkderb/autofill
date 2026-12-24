package com.ace.autofill

import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Profile(
    val id: String,
    var name: String,
    var colorIdx: Int,
    val createdAt: Long = System.currentTimeMillis(),
    var icon: String = "◆",
    var note: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("colorIdx", colorIdx).put("createdAt", createdAt).put("icon", icon)
        .put("note", note)

    companion object {
        fun fromJson(o: JSONObject): Profile = Profile(
            id = o.optString("id"),
            name = o.optString("name", "Profile"),
            colorIdx = o.optInt("colorIdx", 0),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            icon = o.optString("icon", "◆"),
            note = o.optString("note", "")
        )
    }
}

data class FillField(
    val id: String,
    var profileId: String,
    var key: String,
    var label: String,
    var value: String = "",
    var group: String = "Custom",
    var colorIdx: Int = 0,
    var sensitive: Boolean = false,
    var matchWords: String = "",
    var builtin: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    var lastUsedAt: Long? = null,
    var useCount: Int = 0,
    var optional: Boolean = false,
    var pinned: Boolean = false,
    var note: String = ""
) {
    fun isFilled(): Boolean = value.trim().isNotEmpty()

    fun masked(): String {
        if (!isFilled()) return ""
        if (sensitive) return FieldMatcher.maskValue(key, value)
        return value
    }

    fun toJson(encValue: String): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("profileId", profileId)
        o.put("key", key)
        o.put("label", label)
        o.put("v", encValue)
        o.put("group", group)
        o.put("colorIdx", colorIdx)
        o.put("sensitive", sensitive)
        o.put("matchWords", matchWords)
        o.put("builtin", builtin)
        o.put("createdAt", createdAt)
        if (lastUsedAt != null) o.put("lastUsedAt", lastUsedAt)
        o.put("useCount", useCount)
        o.put("optional", optional)
        o.put("pinned", pinned)
        o.put("note", note)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject, decrypted: String): FillField = FillField(
            id = o.optString("id"),
            profileId = o.optString("profileId"),
            key = o.optString("key", "custom"),
            label = o.optString("label", "Field"),
            value = decrypted,
            group = o.optString("group", "Custom"),
            colorIdx = o.optInt("colorIdx", 0),
            sensitive = o.optBoolean("sensitive", false),
            matchWords = o.optString("matchWords", ""),
            builtin = o.optBoolean("builtin", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            lastUsedAt = if (o.has("lastUsedAt") && !o.isNull("lastUsedAt")) o.optLong("lastUsedAt") else null,
            useCount = o.optInt("useCount", 0),
            optional = o.optBoolean("optional", false),
            pinned = o.optBoolean("pinned", false),
            note = o.optString("note", "")
        )
    }
}

data class Candidate(
    val id: String,
    var label: String,
    var value: String,
    var signal: String = "",
    var source: String = "Typed",
    var pkg: String = "",
    val at: Long = System.currentTimeMillis()
) {
    fun toJson(encValue: String): JSONObject = JSONObject()
        .put("id", id).put("label", label).put("v", encValue)
        .put("signal", signal).put("source", source).put("pkg", pkg).put("at", at)

    companion object {
        fun fromJson(o: JSONObject, decrypted: String): Candidate = Candidate(
            id = o.optString("id"),
            label = o.optString("label", "New field"),
            value = decrypted,
            signal = o.optString("signal", ""),
            source = o.optString("source", "Typed"),
            pkg = o.optString("pkg", ""),
            at = o.optLong("at", System.currentTimeMillis())
        )
    }
}

data class LogEntry(val at: Long, val action: String, val title: String, val pkg: String = "")

object VaultUtil {
    fun sha256(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun timeAgo(ts: Long): String {
        val d = System.currentTimeMillis() - ts
        if (d < 0) return "now"
        val min = d / 60000
        if (min < 1) return "just now"
        if (min < 60) return "${min}m ago"
        val h = min / 60
        if (h < 24) return "${h}h ago"
        val days = h / 24
        if (days < 7) return "${days}d ago"
        return SimpleDateFormat("d MMM", Locale.US).format(Date(ts))
    }

    fun shortDate(ts: Long): String = SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(ts))

    fun fullDate(ts: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(Date(ts))

    private val EMAIL_RE = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
    private val PHONE_RE = Regex("^\\+?[\\d\\s()\\-]{7,18}$")
    private val URL_RE = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)

    fun looksLikeEmail(s: String): Boolean = EMAIL_RE.matches(s.trim())

    fun looksLikePhone(s: String): Boolean = s.trim().any { it.isDigit() } && PHONE_RE.matches(s.trim().replace(" ", ""))

    fun looksLikeUrl(s: String): Boolean = URL_RE.matches(s.trim())

    fun guessLabel(signal: String): String {
        val k = FieldMatcher.matchKey(signal)
        if (k != null) {
            val kind = FieldKind.byKey(k)
            if (kind != null) return kind.label
        }
        val clean = signal.replace(Regex("[#:_\\-]+"), " ").trim()
        if (clean.isBlank()) return "New field"
        return clean.split(" ").filter { it.isNotBlank() }.joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }.take(28)
    }

    fun guessKey(signal: String, value: String): String {
        val k = FieldMatcher.matchKey(signal)
        if (k != null) return k
        if (looksLikeEmail(value)) return FieldKind.EMAIL.key
        if (looksLikeUrl(value)) return FieldKind.WEBSITE.key
        if (looksLikePhone(value)) return FieldKind.PHONE.key
        return FieldKind.FULL_NAME.key
    }
}
