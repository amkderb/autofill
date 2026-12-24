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
    val Teal = Color(0xFF14B8A6)
    val Indigo = Color(0xFF6366F1)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)
    val Ink = Color(0xFF02141C)
    val Serif = FontFamily.Serif

    val AppColors = listOf(Emerald, Gold, Blue, Cyan, Violet, Orange, Pink, Lime, Teal, Indigo, Amber, Rose)
    val ColorNames = listOf("SKY", "GOLD", "BLUE", "CYAN", "VIOLET", "ORANGE", "PINK", "LIME", "TEAL", "INDIGO", "AMBER", "ROSE")
    val Ranks = listOf("E", "D", "C", "B", "A", "S")

    fun byIdx(i: Int): Color = AppColors[((i % AppColors.size) + AppColors.size) % AppColors.size]

    fun hex(h: String): Color = try {
        Color(AColor.parseColor(h))
    } catch (_: Throwable) {
        Emerald
    }
}

val PROFILE_ICONS = listOf("◆", "★", "⌂", "▲", "✦", "☎", "@", "#")

// Built-in field catalog. Order matters in matching: specific kinds are checked before generic ones.
// The first 15 are the core profile fields; the ones in OPTIONAL_KEYS are the optional card & address
// section a profile can add ("ADD CARD & ADDRESS FIELDS"), kept out of the /15 count.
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
    WEBSITE("website", "Website", "Online", "↗", 2, listOf("website", "web site", "url", "homepage", "site"), false, "", "C"),

    // Optional card & address section (added per profile on demand)
    STREET("street", "Street", "Address", "⌂", 5, listOf("street", "streetaddress", "addressline", "address line", "house number"), false, "Street address", "B"),
    GOVERNORATE("governorate", "Governorate / State", "Address", "◈", 0, listOf("governorate", "state", "region", "province", "addressregion"), false, "", "C"),
    POSTCODE("postcode", "Postal code", "Address", "#", 3, listOf("postcode", "postal code", "postalcode", "zip", "zipcode", "zip code", "addresspostalcode"), false, "", "C"),
    COUNTRY("country", "Country", "Address", "◎", 2, listOf("country", "addresscountry"), false, "", "C"),
    CARDHOLDER("card_holder", "Cardholder name", "Payment", "▣", 1, listOf("cardholder", "card holder", "name on card", "creditcardname", "ccname"), false, "", "A"),
    CARD_NUMBER("card_number", "Card number", "Payment", "▭", 2, listOf("creditcardnumber", "cardnumber", "card number", "ccnumber", "cc number", "card num"), true, "", "S"),
    CARD_EXPIRY("card_expiry", "Card expiry", "Payment", "◷", 3, listOf("creditcardexpiration", "card expiration", "cardexpiration", "card expiry", "expiry", "expiration", "exp date", "expdate", "mm/yy", "mmyy"), false, "", "B"),
    CARD_CVV("card_cvv", "Card CVV", "Payment", "✱", 5, listOf("creditcardsecuritycode", "cardsecuritycode", "cvv", "cvc", "csc", "security code", "cvv2"), true, "", "S"),
    IBAN("iban", "IBAN", "Payment", "≡", 4, listOf("iban"), true, "", "A");

    companion object {
        val OPTIONAL_KEYS = setOf("street", "governorate", "postcode", "country", "card_holder", "card_number", "card_expiry", "card_cvv", "iban")
        fun byKey(k: String): FieldKind? = values().firstOrNull { it.key == k }
        fun isOptionalKey(k: String): Boolean = k in OPTIONAL_KEYS
        fun optionalKinds(): List<FieldKind> = values().filter { isOptionalKey(it.key) }
    }
}

val FIELD_GROUPS = listOf("Personal", "Contact", "Address", "Payment", "School", "Family", "Online", "Custom")

object FieldMatcher {
    // Given a lowercased signal (hints, id entry, label), return the built-in key it means, or null.
    fun matchKey(signal: String): String? {
        val s = signal.lowercase().replace("_", " ").replace("-", " ")
        if (s.isBlank()) return null
        fun has(vararg words: String) = words.any { s.contains(it) }
        // payment & address extras first: they are the most specific kinds of all
        if (has("iban")) return FieldKind.IBAN.key
        if (has("cardholder", "card holder", "name on card", "credit card name", "creditcardname", "ccname")) return FieldKind.CARDHOLDER.key
        if (has("creditcardsecuritycode", "cardsecuritycode", "security code", "cvv", "cvc", "csc")) return FieldKind.CARD_CVV.key
        if (has("creditcardnumber", "card number", "cardnumber", "card num", "ccnumber", "cc number")) return FieldKind.CARD_NUMBER.key
        if (has("creditcardexpiration", "card expiration", "cardexpiration", "card expiry", "expiry", "expiration", "exp date", "expdate", "mm/yy", "mmyy")) return FieldKind.CARD_EXPIRY.key
        if (has("postcode", "postal code", "postalcode", "zip code", "zipcode", "addresspostalcode", " zip")) return FieldKind.POSTCODE.key
        if (has("governorate", "addressregion", "state", "province", "region")) return FieldKind.GOVERNORATE.key
        if (has("country", "addresscountry")) return FieldKind.COUNTRY.key
        if (has("street", "streetaddress", "addressline", "address line")) return FieldKind.STREET.key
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
        if (has("address", "building", "apt", "flat")) return FieldKind.ADDRESS.key
        if (has("city", "town", "locality")) return FieldKind.CITY.key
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
            FieldKind.CARD_NUMBER.key -> if (v.length > 4) "•••• " + v.takeLast(4) else "••••"
            FieldKind.CARD_EXPIRY.key -> "••/••"
            FieldKind.CARD_CVV.key -> "•••"
            FieldKind.IBAN.key -> if (v.length > 6) v.take(2) + "•••" + v.takeLast(4) else "•••"
            FieldKind.CARDHOLDER.key -> if (v.length > 3) v.take(1) + "•••" + v.takeLast(1) else "•••"
            else -> if (v.length > 5) v.take(2) + "•••" + v.takeLast(1) else v.take(1) + "•••"
        }
    }

    // Live sanity check for a value about to be saved. Empty means no complaint.
    fun checkValue(key: String, value: String): String {
        val v = value.trim()
        if (v.isEmpty()) return ""
        return when (key) {
            FieldKind.EMAIL.key -> if (VaultUtil.looksLikeEmail(v)) "" else "Check: that doesn't look like an email"
            FieldKind.PHONE.key, FieldKind.PARENT_PHONE.key -> if (VaultUtil.looksLikePhone(v)) "" else "Check: that doesn't look like a phone number"
            FieldKind.WEBSITE.key -> if (VaultUtil.looksLikeUrl(v) || v.contains(".")) "" else "Check: that doesn't look like a website"
            FieldKind.CARD_NUMBER.key -> {
                val d = v.filter { it.isDigit() }
                when {
                    d.length !in 13..19 -> "Check: card numbers have 13 to 19 digits"
                    !VaultUtil.luhnOk(d) -> "Check: card number fails the checksum - one digit may be off"
                    else -> ""
                }
            }
            FieldKind.CARD_EXPIRY.key -> {
                val parts = v.split("/", "-", " ").map { it.trim() }.filter { it.isNotEmpty() }
                val digits = v.filter { it.isDigit() }
                var mm = 0
                if (parts.size == 2) mm = parts[0].toIntOrNull() ?: 0
                else if (digits.length == 4) mm = digits.take(2).toIntOrNull() ?: 0
                if (mm !in 1..12) "Check: expiry should look like MM/YY" else ""
            }
            FieldKind.CARD_CVV.key -> if (v.length in 3..4 && v.all { it.isDigit() }) "" else "Check: CVV is 3 or 4 digits"
            FieldKind.IBAN.key -> if (v.replace(" ", "").length >= 15) "" else "Check: IBAN looks short"
            FieldKind.BIRTHDAY.key -> if (VaultUtil.parseBirthday(v) != null) "" else "Check: use DD/MM/YYYY so forms can split it"
            else -> ""
        }
    }
}
