package com.ace.autofill

import android.graphics.Color as AColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// Solo Leveling "System" palette: dark ink/navy, glowing cyan-blue windows, gold accents.
object C {
    val Bg = Color(0xFF04070F)
    val Bg2 = Color(0xFF0A1122)
    val Card = Color(0xFF0A1A33)
    val Card2 = Color(0xFF0E2445)
    val Border = Color(0xFF1E4E7A)
    val Emerald = Color(0xFF0EA5E9)
    val Mint = Color(0xFF22D3EE)
    val Glow = Color(0xFF38BDF8)
    val Gold = Color(0xFFF4C95D)
    val Text = Color(0xFFEAF4FF)
    val Muted = Color(0xFF8CA3BF)
    val Dim = Color(0xFF4B6584)
    val Danger = Color(0xFFEF4444)
    val Orange = Color(0xFFFB923C)
    val Blue = Color(0xFF3B82F6)
    val Cyan = Color(0xFF22D3EE)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFEC4899)
    val Lime = Color(0xFFA3E635)
    val Ink = Color(0xFF02141C)
    val Serif = FontFamily.Serif

    val AppColors = listOf(Emerald, Gold, Blue, Cyan, Violet, Orange, Pink, Lime)
    val ColorNames = listOf("SKY", "GOLD", "BLUE", "CYAN", "VIOLET", "ORANGE", "PINK", "LIME")
    val Ranks = listOf("E", "D", "C", "B", "A", "S")

    fun byIdx(i: Int): Color = AppColors[((i % AppColors.size) + AppColors.size) % AppColors.size]

    fun hex(h: String): Color = try {
        Color(AColor.parseColor(h))
    } catch (_: Throwable) {
        Emerald
    }
}

// Built-in field catalog. Order matters in matching: specific kinds are checked before generic ones.
enum class FieldKind(
    val key: String,
    val label: String,
    val group: String,
    val glyph: String,
    val colorIdx: Int,
    val keywords: List<String>,
    val sensitive: Boolean = false,
    val hint: String = "",
    val rank: String = "C"
) {
    EMAIL("email", "Email", "Contact", "@", 2, listOf("email", "e-mail", "mail"), false, "Email address", "B"),
    PHONE("phone", "Phone number", "Contact", "☎", 0, listOf("phone", "mobile", "tel", "cell", "phonenumber"), false, "Phone", "B"),
    PARENT_PHONE("parent_phone", "Parent's phone", "Family", "☎", 5, listOf("father", "mother", "parent", "guardian", "dad", "mom", "emergency"), false, "", "C"),
    PARENT_NAME("parent_name", "Parent's name", "Family", "✦", 1, listOf("parent", "father", "mother", "guardian", "dad", "mom"), false, "", "C"),
    BIRTHDAY("birthday", "Birthday", "Personal", "★", 3, listOf("birth", "dob", "birthday", "dateofbirth"), false, "", "B"),
    SCHOOL_CLASS("school_class", "Class / Grade", "School", "▲", 4, listOf("class", "grade", "yeargroup", "classroom"), false, "", "C"),
    SCHOOL("school", "School", "School", "⌂", 6, listOf("school", "university", "college"), false, "", "C"),
    GITHUB("github", "GitHub", "Online", "◆", 4, listOf("github"), false, "", "A"),
    ADDRESS("address", "Home address", "Personal", "⌂", 5, listOf("street", "address", "addr", "building", "apt", "postal address"), false, "Home address", "A"),
    CITY("city", "City", "Personal", "◈", 0, listOf("city", "town"), false, "", "C"),
    FIRST_NAME("first_name", "First name", "Personal", "✦", 1, listOf("firstname", "first name", "givenname", "given name", "fname"), false, "", "B"),
    LAST_NAME("last_name", "Last name", "Personal", "✦", 1, listOf("lastname", "last name", "surname", "familyname", "family name", "lname"), false, "", "B"),
    FULL_NAME("full_name", "Full name", "Personal", "✦", 1, listOf("fullname", "full name", "your name", "name"), false, "Name", "A"),
    USERNAME("username", "Username", "Online", "◎", 3, listOf("username", "user name", "handle", "nickname", "userid"), false, "Username", "B"),
    WEBSITE("website", "Website", "Online", "↗", 2, listOf("website", "web site", "url", "homepage", "site"), false, "", "C");

    companion object {
        fun byKey(k: String): FieldKind? = values().firstOrNull { it.key == k }
    }
}

val FIELD_GROUPS = listOf("Personal", "Contact", "School", "Family", "Online", "Custom")

object FieldMatcher {
    // Given a lowercased signal (hints, id entry, label), return the built-in key it means, or null.
    fun matchKey(signal: String): String? {
        val s = signal.lowercase().replace("_", " ").replace("-", " ")
        if (s.isBlank()) return null
        fun has(vararg words: String) = words.any { s.contains(it) }
        // parent fields need both a parent word and a value word
        if (has("father", "mother", "parent", "guardian", "dad", "mom", "emergency")) {
            if (has("phone", "mobile", "tel", "cell", "number", "contact")) return FieldKind.PARENT_PHONE.key
            if (has("name")) return FieldKind.PARENT_NAME.key
        }
        if (has("email", "e mail", "mail")) return FieldKind.EMAIL.key
        if (has("github")) return FieldKind.GITHUB.key
        if (has("phone", "mobile", "telephone", " tel", "tel ", "cell", "phonenumber", "phone number")) return FieldKind.PHONE.key
        if (has("birth", "dob")) return FieldKind.BIRTHDAY.key
        if (has("class", "grade", "year group")) return FieldKind.SCHOOL_CLASS.key
        if (has("school", "college", "university")) return FieldKind.SCHOOL.key
        if (has("first name", "firstname", "given name", "givenname", "fname")) return FieldKind.FIRST_NAME.key
        if (has("last name", "lastname", "surname", "family name", "familyname", "lname")) return FieldKind.LAST_NAME.key
        if (has("address", "street", "building", "apt", "flat")) return FieldKind.ADDRESS.key
        if (has("city", "town")) return FieldKind.CITY.key
        if (has("username", "user name", "handle", "nickname", "userid")) return FieldKind.USERNAME.key
        if (has("website", "url", "homepage", "site")) return FieldKind.WEBSITE.key
        if (has("name")) return FieldKind.FULL_NAME.key
        return null
    }

    fun maskValue(kind: String, value: String): String {
        val v = value.trim()
        if (v.isEmpty()) return ""
        return when (kind) {
            FieldKind.EMAIL.key -> {
                val at = v.indexOf('@')
                if (at > 1) v.take(2) + "•••" + v.substring(at) else v.take(2) + "•••"
            }
            FieldKind.PHONE.key, FieldKind.PARENT_PHONE.key -> if (v.length > 4) v.take(3) + "•••••" + v.takeLast(2) else "•••"
            FieldKind.ADDRESS.key, FieldKind.CITY.key -> if (v.length > 6) v.take(6) + "…" else v.take(2) + "•••"
            FieldKind.BIRTHDAY.key -> v.replace(Regex("\\d"), "•")
            else -> if (v.length > 5) v.take(2) + "•••" + v.takeLast(1) else v.take(1) + "•••"
        }
    }
}
