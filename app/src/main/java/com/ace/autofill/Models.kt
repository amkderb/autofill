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

data class BirthdayParts(val day: String, val month: String, val monthName: String, val year: String)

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

    private val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    // Reads a saved birthday in the formats people type: 28/08/2012, 2012-08-28, 28 August 2012.
    fun parseBirthday(raw: String): BirthdayParts? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        fun make(d: Int, m: Int, y0: Int): BirthdayParts? {
            if (d !in 1..31 || m !in 1..12) return null
            val y = if (y0 < 100) (if (y0 < 30) 2000 + y0 else 1900 + y0) else y0
            if (y !in 1900..2100) return null
            return BirthdayParts("%02d".format(d), "%02d".format(m), MONTH_NAMES[m - 1], y.toString())
        }
        val lower = s.lowercase().replace(",", " ")
        val namedMonth = MONTH_NAMES.indexOfFirst { lower.contains(it.lowercase()) }
        if (namedMonth >= 0) {
            val nums = lower.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }.filter { it > 0 }
            var day = 0
            var year = 0
            for (n in nums) {
                if (n in 1..31 && day == 0) day = n
                else if (n > 31) year = n
                else if (day == 0) day = n
            }
            if (day != 0 && year != 0) return make(day, namedMonth + 1, year)
        }
        val nums = s.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }.filter { it > 0 }
        if (nums.size >= 3) {
            val a = nums[0]
            val b = nums[1]
            val c = nums[2]
            if (a > 31) return make(c, b, a)
            return make(a, b, c)
        }
        return null
    }

    fun luhnOk(digits: String): Boolean {
        if (digits.length < 12 || digits.any { !it.isDigit() }) return false
        var sum = 0
        var alt = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alt) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alt = !alt
        }
        return sum % 10 == 0
    }
}
