package com.ace.autofill

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCrypto {
    private const val ALIAS = "autofill_vault_key_v1"
    private const val PREFS = "autofill_crypto"
    private val rnd = SecureRandom()

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getKey(ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun softwareKey(ctx: Context): SecretKey {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var b64 = sp.getString("sw_key", null)
        if (b64 == null) {
            val raw = ByteArray(32)
            rnd.nextBytes(raw)
            b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
            sp.edit().putString("sw_key", b64).apply()
        }
        return SecretKeySpec(Base64.decode(b64, Base64.NO_WRAP), "AES")
    }

    fun encrypt(ctx: Context, plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, keystoreKey())
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            "k:" + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        } catch (_: Throwable) {
            try {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.ENCRYPT_MODE, softwareKey(ctx))
                val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
                "s:" + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
            } catch (_: Throwable) {
                ""
            }
        }
    }

    fun decrypt(ctx: Context, data: String): String {
        if (data.isEmpty()) return ""
        return try {
            val parts = data.split(":", limit = 3)
            if (parts.size != 3) return ""
            val key: SecretKey = if (parts[0] == "k") keystoreKey() else softwareKey(ctx)
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ct = Base64.decode(parts[2], Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(c.doFinal(ct), Charsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }
}

class VaultStore private constructor(context: Context) {
    val app: Context = context.applicationContext
    val main = Handler(Looper.getMainLooper())

    val profiles = mutableStateListOf<Profile>()
    val fields = mutableStateListOf<FillField>()
    val candidates = mutableStateListOf<Candidate>()
    val log = mutableStateListOf<LogEntry>()
    val eggsFound = mutableStateMapOf<String, Long>()

    var unlocked by mutableStateOf(false)
    var hasVault by mutableStateOf(false)
    var activeProfileId by mutableStateOf("")
    var lastMsg by mutableStateOf("")
    var freshFieldId by mutableStateOf<String?>(null)
    var rev by mutableStateOf(0)
    var confettiTick by mutableStateOf(0)
    var eggFxTitle by mutableStateOf("")
    var eggFxSub by mutableStateOf("")
    var eggFxTick by mutableStateOf(0)

    var pinHash: String = ""
    var pinSalt: String = ""
    var recHash: String = ""
    var recSalt: String = ""

    var autofillOn by mutableStateOf(true)
    var learnOn by mutableStateOf(false)
    var lockOnLeave by mutableStateOf(true)
    var biometricOn by mutableStateOf(false)
    var feedbackOn by mutableStateOf(true)
    var bioCopy by mutableStateOf(false)
    var lastBackupAt by mutableStateOf(0L)
    val appRules = mutableStateMapOf<String, String>()
    val domainRules = mutableStateMapOf<String, String>()
    val domainsSeen = mutableStateListOf<String>()

    var lastSelfCopy: String = ""
    var lastSelfCopyAt: Long = 0L

    private val counters = mutableMapOf<String, Int>()
    private var loading = true
    private val token = SecureRandom()

    val file: File get() = File(app.filesDir, "autofill.json")
    val exportDir: File get() = File(app.filesDir, "export").apply { mkdirs() }

    init {
        load()
        loading = false
    }

    companion object {
        @Volatile
        private var instance: VaultStore? = null

        fun get(ctx: Context): VaultStore = instance ?: synchronized(this) {
            instance ?: VaultStore(ctx).also { instance = it }
        }

        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val PBKDF2_ITER = 40_000
    }

    // ---------- persistence ----------

    private fun load() {
        try {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            hasVault = root.optBoolean("hasVault", false)
            val sec = root.optJSONObject("security")
            if (sec != null) {
                pinHash = sec.optString("pinHash", "")
                pinSalt = sec.optString("pinSalt", "")
                recHash = sec.optString("recHash", "")
                recSalt = sec.optString("recSalt", "")
            }
            val st = root.optJSONObject("settings")
            if (st != null) {
                autofillOn = st.optBoolean("autofillOn", true)
                learnOn = st.optBoolean("learnOn", false)
                lockOnLeave = st.optBoolean("lockOnLeave", true)
                biometricOn = st.optBoolean("biometricOn", false)
                feedbackOn = st.optBoolean("feedbackOn", true)
                bioCopy = st.optBoolean("bioCopy", false)
                lastBackupAt = st.optLong("lastBackupAt", 0L)
            }
            val ar = root.optJSONObject("appRules")
            if (ar != null) for (k in ar.keys()) appRules[k] = ar.optString(k, "ASK")
            val dr = root.optJSONObject("domainRules")
            if (dr != null) for (k in dr.keys()) domainRules[k] = dr.optString(k, "ASK")
            val ds = root.optJSONArray("domains")
            if (ds != null) {
                for (i in 0 until ds.length()) {
                    val d = ds.optString(i, "").lowercase()
                    if (d.isNotBlank() && d !in domainsSeen) domainsSeen.add(d)
                }
            }
            activeProfileId = root.optString("activeProfileId", "")
            val pr = root.optJSONArray("profiles")
            if (pr != null) {
                for (i in 0 until pr.length()) profiles.add(Profile.fromJson(pr.getJSONObject(i)))
            }
            val fl = root.optJSONArray("fields")
            if (fl != null) {
                for (i in 0 until fl.length()) {
                    val o = fl.getJSONObject(i)
                    val dec = VaultCrypto.decrypt(app, o.optString("v", ""))
                    fields.add(FillField.fromJson(o, dec))
                }
            }
            val cd = root.optJSONArray("candidates")
            if (cd != null) {
                for (i in 0 until cd.length()) {
                    val o = cd.getJSONObject(i)
                    val dec = VaultCrypto.decrypt(app, o.optString("v", ""))
                    candidates.add(Candidate.fromJson(o, dec))
                }
            }
            val lg = root.optJSONArray("activity")
            if (lg != null) {
                for (i in 0 until lg.length()) {
                    val o = lg.getJSONObject(i)
                    log.add(LogEntry(o.optLong("at"), o.optString("action"), o.optString("title"), o.optString("pkg", "")))
                }
            }
            val eg = root.optJSONObject("eggs")
            if (eg != null) for (k in eg.keys()) eggsFound[k] = eg.optLong(k)
            val cn = root.optJSONObject("counters")
            if (cn != null) for (k in cn.keys()) counters[k] = cn.optInt(k)
            if (profiles.isNotEmpty() && profiles.none { it.id == activeProfileId }) activeProfileId = profiles[0].id
        } catch (_: Throwable) {
        }
    }

    fun save() {
        try {
            val root = JSONObject()
            root.put("hasVault", hasVault)
            val sec = JSONObject()
            sec.put("pinHash", pinHash)
            sec.put("pinSalt", pinSalt)
            sec.put("recHash", recHash)
            sec.put("recSalt", recSalt)
            root.put("security", sec)
            val st = JSONObject()
            st.put("autofillOn", autofillOn)
            st.put("learnOn", learnOn)
            st.put("lockOnLeave", lockOnLeave)
            st.put("biometricOn", biometricOn)
            st.put("feedbackOn", feedbackOn)
            st.put("bioCopy", bioCopy)
            st.put("lastBackupAt", lastBackupAt)
            root.put("settings", st)
            val ar = JSONObject()
            for ((k, v) in appRules) ar.put(k, v)
            root.put("appRules", ar)
            val dr = JSONObject()
            for ((k, v) in domainRules) dr.put(k, v)
            root.put("domainRules", dr)
            val ds = JSONArray()
            for (d in domainsSeen) ds.put(d)
            root.put("domains", ds)
            root.put("activeProfileId", activeProfileId)
            val pr = JSONArray()
            for (p in profiles) pr.put(p.toJson())
            root.put("profiles", pr)
            val fl = JSONArray()
            for (f in fields) fl.put(f.toJson(VaultCrypto.encrypt(app, f.value)))
            root.put("fields", fl)
            val cd = JSONArray()
            for (c in candidates) cd.put(c.toJson(VaultCrypto.encrypt(app, c.value)))
            root.put("candidates", cd)
            val lg = JSONArray()
            for (e in log.take(200)) lg.put(JSONObject().put("at", e.at).put("action", e.action).put("title", e.title).put("pkg", e.pkg))
            root.put("activity", lg)
            val eg = JSONObject()
            for ((k, v) in eggsFound) eg.put(k, v)
            root.put("eggs", eg)
            val cn = JSONObject()
            for ((k, v) in counters) cn.put(k, v)
            root.put("counters", cn)
            val tmp = File(app.filesDir, "autofill.json.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        } catch (_: Throwable) {
        }
        rev += 1
    }

    private fun addLog(action: String, title: String, pkg: String = "") {
        log.add(0, LogEntry(System.currentTimeMillis(), action, title, pkg))
        while (log.size > 200) log.removeAt(log.size - 1)
    }

    // ---------- security ----------

    private fun hash(salt: String, value: String): String = VaultUtil.sha256(salt + ":" + value)

    private fun newSalt(): String {
        val b = ByteArray(16)
        token.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun newRecoveryCode(): String {
        val sb = StringBuilder()
        for (g in 0 until 4) {
            if (g > 0) sb.append('-')
            for (i in 0 until 4) sb.append(ALPHABET[token.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    private fun normRecovery(code: String): String = code.uppercase().filter { it.isLetterOrDigit() }

    private fun seedProfile(name: String, colorIdx: Int, icon: String = "◆"): Profile {
        val p = Profile(UUID.randomUUID().toString(), name, colorIdx, System.currentTimeMillis(), icon)
        profiles.add(p)
        seedBuiltins(p.id)
        return p
    }

    private fun seedBuiltins(profileId: String) {
        for (k in FieldKind.values()) {
            if (FieldKind.isOptionalKey(k.key)) continue
            fields.add(
                FillField(
                    id = UUID.randomUUID().toString(),
                    profileId = profileId,
                    key = k.key,
                    label = k.label,
                    value = "",
                    group = k.group,
                    colorIdx = k.colorIdx,
                    sensitive = k.sensitive,
                    builtin = true
                )
            )
        }
    }

    fun createVault(pin: String): String {
        pinSalt = newSalt()
        pinHash = hash(pinSalt, pin)
        val rec = newRecoveryCode()
        recSalt = newSalt()
        recHash = hash(recSalt, normRecovery(rec))
        hasVault = true
        unlocked = true
        profiles.clear()
        fields.clear()
        candidates.clear()
        val personal = seedProfile("Personal", 1)
        seedProfile("School", 2)
        activeProfileId = personal.id
        save()
        return rec
    }

    fun unlockWithPin(pin: String): Boolean {
        if (pinHash.isNotEmpty() && hash(pinSalt, pin) == pinHash) {
            unlocked = true
            val n = incCounter("unlock")
            if (n >= 5) awardEgg("unlock_5")
            save()
            return true
        }
        return false
    }

    fun unlockWithBiometric(): Boolean {
        if (!biometricOn) return false
        unlocked = true
        val n = incCounter("unlock")
        if (n >= 5) awardEgg("unlock_5")
        save()
        return true
    }

    fun verifyRecovery(code: String): Boolean = recHash.isNotEmpty() && hash(recSalt, normRecovery(code)) == recHash

    fun resetPinWithRecovery(code: String, newPin: String): Boolean {
        if (!verifyRecovery(code)) return false
        pinSalt = newSalt()
        pinHash = hash(pinSalt, newPin)
        save()
        return true
    }

    fun changePin(old: String, newPin: String): Boolean {
        if (pinHash.isNotEmpty() && hash(pinSalt, old) != pinHash) return false
        pinSalt = newSalt()
        pinHash = hash(pinSalt, newPin)
        save()
        return true
    }

    fun lock() {
        val was = unlocked
        unlocked = false
        if (was) {
            val n = incCounter("lock")
            if (n >= 3) awardEgg("lock_3")
        }
        rev += 1
    }

    // ---------- settings ----------

    fun setAutofill(on: Boolean) {
        autofillOn = on
        save()
        awardEgg(if (on) "autofill_on" else "autofill_off")
    }

    fun setLearn(on: Boolean) {
        learnOn = on
        save()
        if (on) awardEgg("learn_toggle")
    }

    fun changeLockOnLeave(on: Boolean) { lockOnLeave = on; save() }

    fun setBiometric(on: Boolean) {
        biometricOn = on
        save()
        if (on) awardEgg("bio_on")
    }

    fun setFeedback(on: Boolean) { feedbackOn = on; save() }

    fun changeBioCopy(on: Boolean) {
        bioCopy = on
        save()
        if (on) awardEgg("bio_copy")
    }

    fun setAppRule(pkg: String, mode: String) {
        if (pkg.isBlank()) return
        val m = mode.uppercase()
        if (m == "ASK") appRules.remove(pkg) else appRules[pkg] = m
        save()
        awardEgg("rule_set")
        lastMsg = "${appLabel(pkg)}: ${ruleLabel(m)}"
    }

    fun appRule(pkg: String): String = appRules[pkg] ?: "ASK"

    // Per-site rules for browser forms: a rule set here wins over the browser app's rule.
    fun normDomain(domain: String): String = domain.trim().lowercase().removePrefix("http://").removePrefix("https://").removePrefix("www.").trimEnd('/')

    fun setDomainRule(domain: String, mode: String) {
        val d = normDomain(domain)
        if (d.isBlank()) return
        val m = mode.uppercase()
        if (m == "ASK") domainRules.remove(d) else domainRules[d] = m
        if (d !in domainsSeen) domainsSeen.add(d)
        addLog("SITE RULE", "$d · $m")
        awardEgg("domain_rule")
        save()
        lastMsg = "Site rule set: $d"
    }

    fun domainRule(domain: String): String {
        val d = normDomain(domain)
        if (d.isBlank()) return ""
        if (domainRules.containsKey(d)) return domainRules[d] ?: ""
        val parts = d.split(".")
        if (parts.size > 2) {
            val parent = parts.takeLast(2).joinToString(".")
            if (domainRules.containsKey(parent)) return domainRules[parent] ?: ""
        }
        return ""
    }

    fun knownDomains(): List<String> = (domainsSeen + domainRules.keys).distinct()

    fun recordDomain(domain: String) {
        val d = normDomain(domain)
        if (d.isBlank() || d in domainsSeen) return
        domainsSeen.add(d)
        while (domainsSeen.size > 40) domainsSeen.removeAt(0)
        save()
    }

    fun ruleLabel(mode: String): String = when (mode) {
        "QUICK" -> "QUICK FILL"
        "OFF" -> "NEVER HERE"
        else -> "ASK EVERY TIME"
    }

    fun appLabel(pkg: String): String {
        val raw = pkg.trim()
        if (raw.isBlank()) return "a form"
        if (raw.contains("|")) {
            val site = raw.substringAfter("|").trim()
            if (site.isNotBlank()) return site
            return appLabel(raw.substringBefore("|"))
        }
        return try {
            val pm = app.packageManager
            val ai = pm.getApplicationInfo(raw, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (_: Throwable) {
            raw
        }
    }

    fun knownAppPackages(): List<String> {
        val out = LinkedHashSet<String>()
        for (k in appRules.keys) out.add(k)
        for (e in log) if (e.pkg.isNotBlank()) out.add(e.pkg.substringBefore("|"))
        for (c in candidates) if (c.pkg.isNotBlank()) out.add(c.pkg)
        return out.toList()
    }

    fun backupDue(): Boolean {
        if (lastBackupAt > 0 && System.currentTimeMillis() - lastBackupAt < 7L * 24 * 3600 * 1000) return false
        var total = 0
        for (p in profiles) total += filledOf(p.id).size
        return total >= 3
    }

    fun feedback(strong: Boolean = false) {
        if (!feedbackOn) return
        try {
            val v = app.getSystemService(Vibrator::class.java)
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(if (strong) 45 else 18, VibrationEffect.DEFAULT_AMPLITUDE))
                else @Suppress("DEPRECATION") v.vibrate(if (strong) 45 else 18)
            }
        } catch (_: Throwable) {
        }
        try {
            val t = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            t.startTone(if (strong) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, 70)
            main.postDelayed({ try { t.release() } catch (_: Throwable) {} }, 300)
        } catch (_: Throwable) {
        }
    }

    // ---------- profiles ----------

    fun activeProfile(): Profile? = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()

    fun switchProfile(id: String) {
        if (id == activeProfileId) return
        val p = profiles.firstOrNull { it.id == id } ?: return
        activeProfileId = id
        val n = incCounter("switch")
        if (n >= 1) awardEgg("profile_switch")
        if (n >= 5) awardEgg("switch_5")
        if (n >= 10) awardEgg("switch_10")
        addLog("SWITCHED", p.name)
        save()
        lastMsg = "Switched to ${p.name}"
    }

    fun addProfile(name: String, colorIdx: Int, icon: String = "◆"): Profile? {
        val n = name.trim()
        if (n.isBlank()) { lastMsg = "Type a profile name"; return null }
        if (profiles.any { it.name.equals(n, true) }) { lastMsg = "That profile already exists"; return null }
        val p = seedProfile(n, colorIdx, icon.ifBlank { "◆" })
        if (profiles.size >= 3) awardEgg("profile_3")
        if (profiles.size >= 5) awardEgg("profile_5")
        addLog("PROFILE ADDED", n)
        save()
        awardEgg("first_profile")
        lastMsg = "Profile added: $n"
        return p
    }

    fun renameProfile(id: String, name: String) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        val n = name.trim()
        if (n.isBlank()) { lastMsg = "Type a profile name"; return }
        if (profiles.any { it.id != id && it.name.equals(n, true) }) { lastMsg = "That profile already exists"; return }
        p.name = n
        save()
        awardEgg("profile_rename")
        lastMsg = "Renamed to $n"
    }

    fun setProfileColor(id: String, colorIdx: Int) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        p.colorIdx = colorIdx
        save()
        awardEgg("profile_color")
    }

    fun setProfileIcon(id: String, icon: String) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        p.icon = icon.ifBlank { "◆" }
        save()
        lastMsg = "${p.name} icon changed"
    }

    fun setProfileNote(id: String, note: String) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        p.note = note.trim().take(240)
        if (p.note.isNotEmpty()) awardEgg("profile_note")
        addLog("PROFILE NOTE", p.name)
        save()
        lastMsg = if (p.note.isEmpty()) "Profile note cleared" else "Note saved on ${p.name}"
    }

    fun moveProfile(id: String, dir: Int): Boolean {
        val idx = profiles.indexOfFirst { it.id == id }
        if (idx < 0) return false
        val j = idx + dir
        if (j !in profiles.indices) {
            lastMsg = if (dir < 0) "Already first" else "Already last"
            return false
        }
        val p = profiles[idx]
        profiles[idx] = profiles[j]
        profiles[j] = p
        awardEgg("profile_moved")
        save()
        lastMsg = "Moved ${p.name} ${if (dir < 0) "up" else "down"}"
        return true
    }

    fun deleteProfile(id: String): Boolean {
        if (profiles.size <= 1) { lastMsg = "Keep at least one profile"; return false }
        val p = profiles.firstOrNull { it.id == id } ?: return false
        profiles.remove(p)
        fields.removeAll { it.profileId == id }
        if (activeProfileId == id) activeProfileId = profiles.first().id
        addLog("PROFILE DELETED", p.name)
        save()
        awardEgg("profile_delete")
        lastMsg = "Profile deleted"
        return true
    }

    fun duplicateProfile(id: String): Profile? {
        val src = profiles.firstOrNull { it.id == id } ?: return null
        var base = "${src.name} copy"
        var n = 2
        while (profiles.any { it.name.equals(base, true) }) {
            base = "${src.name} copy $n"
            n += 1
        }
        val copy = Profile(UUID.randomUUID().toString(), base, src.colorIdx, System.currentTimeMillis(), src.icon, src.note)
        profiles.add(copy)
        for (f in fields.filter { it.profileId == src.id }) {
            fields.add(
                FillField(
                    id = UUID.randomUUID().toString(),
                    profileId = copy.id,
                    key = f.key,
                    label = f.label,
                    value = f.value,
                    group = f.group,
                    colorIdx = f.colorIdx,
                    sensitive = f.sensitive,
                    matchWords = f.matchWords,
                    builtin = f.builtin,
                    optional = f.optional,
                    pinned = f.pinned,
                    note = f.note
                )
            )
        }
        addLog("PROFILE DUPLICATED", base)
        awardEgg("profile_dup")
        save()
        lastMsg = "Duplicated as $base"
        return copy
    }

    // ---------- fields ----------

    fun fieldsOf(profileId: String): List<FillField> = fields.filter { it.profileId == profileId }

    fun filledOf(profileId: String): List<FillField> = fields.filter { it.profileId == profileId && it.isFilled() }

    fun findField(id: String): FillField? = fields.firstOrNull { it.id == id }

    fun filledCount(profileId: String): Int = fields.count { it.profileId == profileId && it.isFilled() && !it.optional }

    fun recentFields(limit: Int = 6): List<FillField> {
        val pid = activeProfile()?.id ?: return emptyList()
        return fields.filter { it.profileId == pid && it.isFilled() && it.lastUsedAt != null }
            .sortedByDescending { it.lastUsedAt ?: 0L }
            .take(limit)
    }

    fun offerSummary(): List<Pair<String, Int>> {
        val counts = LinkedHashMap<String, Int>()
        for (e in log) {
            if (e.action != "SUGGESTED") continue
            val where = appLabel(e.pkg).uppercase()
            counts[where] = (counts[where] ?: 0) + 1
        }
        return counts.entries.sortedByDescending { it.value }.map { Pair(it.key, it.value) }
    }

    fun builtinCount(profileId: String): Int = fields.count { it.profileId == profileId && it.builtin && !it.optional }

    fun optionalCount(profileId: String): Int = fields.count { it.profileId == profileId && it.optional }

    fun optionalFilledCount(profileId: String): Int = fields.count { it.profileId == profileId && it.optional && it.isFilled() }

    fun hasOptionalFields(profileId: String): Boolean = fields.any { it.profileId == profileId && it.optional }

    // Card expiry warning: says when the stored expiry is past or about to pass.
    fun expiryWarning(profileId: String): String {
        val f = fields.firstOrNull { it.profileId == profileId && it.key == FieldKind.CARD_EXPIRY.key && it.isFilled() } ?: return ""
        val raw = f.value.trim()
        val digits = raw.filter { it.isDigit() }
        var mm = 0
        var yy = 0
        if (raw.contains("/") || raw.contains("-")) {
            val parts = raw.split("/", "-").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size == 2) {
                mm = parts[0].toIntOrNull() ?: 0
                yy = parts[1].toIntOrNull() ?: 0
            }
        } else if (digits.length == 4) {
            mm = digits.take(2).toIntOrNull() ?: 0
            yy = digits.takeLast(2).toIntOrNull() ?: 0
        } else if (digits.length >= 5) {
            mm = digits.take(2).toIntOrNull() ?: 0
            yy = digits.takeLast(2).toIntOrNull() ?: 0
        }
        if (mm !in 1..12) return ""
        val year = if (yy < 100) 2000 + yy else yy
        if (year < 2000 || year > 2100) return ""
        val cal = Calendar.getInstance()
        val nowY = cal.get(Calendar.YEAR)
        val nowM = cal.get(Calendar.MONTH) + 1
        val label = "%02d/%04d".format(mm, year)
        return when {
            year < nowY || (year == nowY && mm < nowM) -> "EXPIRED · $label"
            year == nowY && mm == nowM -> "EXPIRES THIS MONTH · $label"
            year == nowY && mm == nowM + 1 -> "EXPIRES NEXT MONTH · $label"
            else -> ""
        }
    }

    fun addOptionalFields(profileId: String): Int {
        var n = 0
        for (k in FieldKind.optionalKinds()) {
            if (fields.any { it.profileId == profileId && it.builtin && it.key == k.key }) continue
            fields.add(
                FillField(
                    id = UUID.randomUUID().toString(),
                    profileId = profileId,
                    key = k.key,
                    label = k.label,
                    value = "",
                    group = k.group,
                    colorIdx = k.colorIdx,
                    sensitive = k.sensitive,
                    builtin = true,
                    optional = true
                )
            )
            n += 1
        }
        if (n > 0) {
            addLog("EXTRAS ADDED", "$n card & address fields")
            save()
            awardEgg("payment_on")
            lastMsg = "Added $n card & address fields"
        } else {
            lastMsg = "Card & address fields already added"
        }
        return n
    }

    fun togglePin(id: String) {
        val f = findField(id) ?: return
        f.pinned = !f.pinned
        save()
        if (f.pinned) awardEgg("field_pinned")
        lastMsg = if (f.pinned) "${f.label} pinned to top" else "${f.label} unpinned"
    }

    fun setFieldNote(id: String, note: String) {
        val f = findField(id) ?: return
        f.note = note.trim().take(300)
        save()
        if (f.note.isNotEmpty()) awardEgg("field_note")
        lastMsg = if (f.note.isEmpty()) "Note cleared" else "Note saved"
    }

    fun moveField(id: String, dir: Int): Boolean {
        val f = findField(id) ?: return false
        val idx = fields.indexOfFirst { it.id == id }
        if (idx < 0) return false
        var j = idx + dir
        while (j in fields.indices && !(fields[j].profileId == f.profileId && fields[j].group == f.group)) {
            j += dir
        }
        if (j !in fields.indices) {
            lastMsg = if (dir < 0) "Already first in ${f.group}" else "Already last in ${f.group}"
            return false
        }
        val other = fields[j]
        fields[idx] = other
        fields[j] = f
        awardEgg("field_moved")
        save()
        lastMsg = "Moved ${f.label} ${if (dir < 0) "up" else "down"}"
        return true
    }

    private fun checkValueEggs(profileId: String) {
        val n = filledCount(profileId)
        val total = builtinCount(profileId)
        if (n >= 1) awardEgg("first_value")
        if (n >= 5) awardEgg("value_5")
        if (n >= 10) awardEgg("value_10")
        if (total > 0 && n >= total) awardEgg("value_all_15")
    }

    fun setFieldValue(id: String, raw: String): Boolean {
        val f = findField(id) ?: return false
        f.value = raw.trim()
        save()
        if (f.value.isNotBlank()) {
            checkValueEggs(f.profileId)
            addLog("SAVED", f.label)
            lastMsg = "Saved ${f.label}"
            feedback(false)
        } else {
            lastMsg = "${f.label} cleared"
        }
        return true
    }

    fun clearFieldValue(id: String) {
        val f = findField(id) ?: return
        if (f.builtin) {
            f.value = ""
            addLog("CLEARED", f.label)
            lastMsg = "${f.label} cleared"
        } else {
            fields.remove(f)
            if (freshFieldId == id) freshFieldId = null
            addLog("DELETED", f.label)
            lastMsg = "Field deleted"
        }
        awardEgg("first_delete")
        save()
    }

    fun addCustomField(profileId: String, label: String, value: String, group: String, matchWords: String, sensitive: Boolean, colorIdx: Int): FillField? {
        val l = label.trim()
        if (l.isBlank()) { lastMsg = "Type a field name"; return null }
        val f = FillField(
            id = UUID.randomUUID().toString(),
            profileId = profileId,
            key = "custom",
            label = l,
            value = value.trim(),
            group = group,
            colorIdx = colorIdx,
            sensitive = sensitive,
            matchWords = matchWords.trim(),
            builtin = false
        )
        fields.add(f)
        freshFieldId = f.id
        val n = incCounter("custom")
        awardEgg("first_custom")
        if (n >= 3) awardEgg("custom_3")
        if (n >= 5) awardEgg("custom_5")
        if (f.value.isNotBlank()) checkValueEggs(profileId)
        addLog("CUSTOM ADDED", l)
        save()
        lastMsg = "Field added: $l"
        return f
    }

    fun updateCustomField(id: String, label: String, group: String, matchWords: String, colorIdx: Int) {
        val f = findField(id) ?: return
        if (f.builtin) return
        if (label.trim().isNotBlank()) f.label = label.trim()
        f.group = group
        f.matchWords = matchWords.trim()
        f.colorIdx = colorIdx
        save()
        lastMsg = "Field updated"
    }

    fun toggleSensitive(id: String) {
        val f = findField(id) ?: return
        f.sensitive = !f.sensitive
        if (f.sensitive) awardEgg("sensitive_on")
        save()
        lastMsg = if (f.sensitive) "Marked sensitive - masked in lists and share card" else "No longer masked"
    }

    fun recordFieldOpen(id: String) {
        val n = incCounter("open_$id")
        if (n >= 3) awardEgg("open_3")
        if (n >= 5) awardEgg("open_5")
    }

    fun copyField(id: String): Boolean {
        val f = findField(id) ?: return false
        if (f.value.isBlank()) { lastMsg = "${f.label} is empty"; return false }
        return try {
            val cm = app.getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("AutoFill", f.value))
            lastSelfCopy = f.value
            lastSelfCopyAt = System.currentTimeMillis()
            f.useCount += 1
            f.lastUsedAt = System.currentTimeMillis()
            addLog("COPIED", f.label)
            val n = incCounter("copy")
            awardEgg("first_copy")
            if (n >= 10) awardEgg("copy_10")
            if (n >= 28) awardEgg("copy_28")
            if (n >= 50) awardEgg("copy_50")
            save()
            lastMsg = "${f.label} copied"
            feedback(false)
            true
        } catch (_: Throwable) {
            lastMsg = "Couldn't copy"
            false
        }
    }

    // ---------- learned candidates ----------

    fun addCandidate(label: String, signal: String, value: String, source: String = "Typed", pkg: String = "") {
        val v = value.trim()
        if (v.isBlank() || v.length > 120) return
        if (fields.any { it.isFilled() && it.value == v }) return
        if (candidates.any { it.value == v }) return
        val lbl = if (label.isNotBlank()) label else VaultUtil.guessLabel(signal)
        candidates.add(0, Candidate(UUID.randomUUID().toString(), lbl, v, signal, source, pkg))
        while (candidates.size > 40) candidates.removeAt(candidates.size - 1)
        awardEgg("first_learn")
        addLog("LEARNED", lbl)
        save()
    }

    fun acceptCandidate(id: String): Boolean {
        val c = candidates.firstOrNull { it.id == id } ?: return false
        val profileId = activeProfileId.ifBlank { profiles.firstOrNull()?.id ?: return false }
        val key = VaultUtil.guessKey(c.signal + " " + c.label, c.value)
        val builtin = fields.firstOrNull { it.profileId == profileId && it.builtin && it.key == key }
        if (builtin != null && builtin.value.isBlank()) {
            builtin.value = c.value
            addLog("LEARNED SAVED", builtin.label)
        } else {
            val words = c.signal.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 3 }.take(4).joinToString(",")
            fields.add(
                FillField(
                    id = UUID.randomUUID().toString(),
                    profileId = profileId,
                    key = "custom",
                    label = c.label,
                    value = c.value,
                    group = "Custom",
                    colorIdx = C.AppColors.indices.random(),
                    sensitive = false,
                    matchWords = words,
                    builtin = false
                )
            )
            addLog("LEARNED SAVED", c.label)
        }
        candidates.remove(c)
        val n = incCounter("learn_saved")
        awardEgg("learn_saved")
        if (n >= 5) awardEgg("learn_5_saved")
        checkValueEggs(profileId)
        save()
        lastMsg = "Saved to ${activeProfile()?.name ?: "vault"}"
        return true
    }

    fun ignoreCandidate(id: String) {
        val c = candidates.firstOrNull { it.id == id } ?: return
        candidates.remove(c)
        save()
        awardEgg("learn_ignored")
        lastMsg = "Ignored"
    }

    fun acceptAllCandidates(): Int {
        val ids = candidates.map { it.id }
        var n = 0
        for (id in ids) if (acceptCandidate(id)) n += 1
        return n
    }

    fun clearCandidates() {
        candidates.clear()
        save()
        awardEgg("learn_clear")
        lastMsg = "Learned list cleared"
    }

    // ---------- redacted share ----------

    fun redactedCard(): String {
        val p = activeProfile() ?: return "AutoFill · no profile"
        val sb = StringBuilder()
        sb.append("AUTOFILL CARD (REDACTED)\n")
        sb.append("Profile: ${p.name}\n")
        val filled = filledOf(p.id)
        if (filled.isEmpty()) {
            sb.append("(no details saved yet)\n")
        } else {
            for (f in filled) {
                sb.append("• ${f.label}: ${FieldMatcher.maskValue(f.key, f.value)}\n")
            }
        }
        sb.append("${filled.size} detail(s), values redacted for sharing")
        return sb.toString()
    }

    fun copyText(label: String, text: String) {
        try {
            val cm = app.getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            lastSelfCopy = text
            lastSelfCopyAt = System.currentTimeMillis()
        } catch (_: Throwable) {
        }
    }

    // ---------- plain CSV ----------

    private fun csvCell(s: String): String {
        val v = s.replace("\"", "\"\"")
        return if (v.contains(",") || v.contains("\"") || v.contains("\n")) "\"$v\"" else v
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQ = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQ) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i += 1
                    } else {
                        inQ = false
                    }
                } else {
                    cur.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQ = true
                    ',' -> {
                        out.add(cur.toString())
                        cur.setLength(0)
                    }
                    else -> cur.append(ch)
                }
            }
            i += 1
        }
        out.add(cur.toString())
        return out
    }

    fun exportCsv(): String? {
        return try {
            val sb = StringBuilder()
            sb.append("profile,label,value,group,sensitive,matchWords\n")
            for (f in fields) {
                if (f.value.isBlank()) continue
                val p = profiles.firstOrNull { it.id == f.profileId }?.name ?: ""
                sb.append(csvCell(p)).append(",").append(csvCell(f.label)).append(",").append(csvCell(f.value)).append(",")
                    .append(csvCell(f.group)).append(",").append(if (f.sensitive) "1" else "0").append(",")
                    .append(csvCell(f.matchWords)).append("\n")
            }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(exportDir, "autofill-fields-$stamp.csv")
            file.writeText(sb.toString())
            addLog("CSV EXPORTED", file.name)
            awardEgg("csv_export")
            save()
            lastMsg = "CSV exported · plain text"
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun importCsv(raw: String): Int? {
        if (raw.isBlank()) return null
        val lines = raw.replace("\r", "").split("\n").filter { it.isNotBlank() }
        if (lines.isEmpty()) return null
        var count = 0
        var start = 0
        val head = lines[0].lowercase()
        if (head.contains("label") && head.contains("value")) start = 1
        val fallbackPid = activeProfileId.ifBlank { profiles.firstOrNull()?.id ?: return null }
        for (i in start until lines.size) {
            val cells = parseCsvLine(lines[i])
            if (cells.size < 2) continue
            val profileName: String
            val label: String
            val value: String
            var group = "Custom"
            var words = ""
            var sensitive = false
            if (cells.size >= 3) {
                profileName = cells[0].trim()
                label = cells[1].trim()
                value = cells[2].trim()
                if (cells.size > 3) group = cells[3].trim().ifBlank { "Custom" }
                if (cells.size > 4) sensitive = cells[4].trim() == "1" || cells[4].trim().equals("true", true)
                if (cells.size > 5) words = cells[5].trim()
            } else {
                profileName = ""
                label = cells[0].trim()
                value = cells[1].trim()
            }
            if (label.isBlank() || value.isBlank()) continue
            val pid = profiles.firstOrNull { it.name.equals(profileName, true) }?.id ?: fallbackPid
            val kind = FieldKind.values().firstOrNull {
                it.label.equals(label, true) || it.key.equals(label.replace(" ", "_"), true)
            }
            val builtin = if (kind != null) fields.firstOrNull { it.profileId == pid && it.builtin && it.key == kind.key } else null
            if (builtin != null) {
                if (builtin.value.isBlank()) {
                    builtin.value = value
                    count += 1
                }
            } else if (fields.none { it.profileId == pid && !it.builtin && it.label.equals(label, true) }) {
                val grp = if (group in FIELD_GROUPS) group else "Custom"
                fields.add(
                    FillField(
                        id = UUID.randomUUID().toString(),
                        profileId = pid,
                        key = "custom",
                        label = label,
                        value = value,
                        group = grp,
                        colorIdx = 4,
                        sensitive = sensitive,
                        matchWords = words,
                        builtin = false
                    )
                )
                count += 1
            }
        }
        if (count > 0) {
            addLog("CSV IMPORTED", "$count row(s)")
            awardEgg("csv_import")
            save()
            lastMsg = "Imported $count row(s) from CSV"
        } else {
            lastMsg = "Nothing new in that CSV"
        }
        return count
    }

    // Label: value lines pasted from a clipboard block. Built-in labels fill their empty fields,
    // unknown labels become custom fields, and anything already filled is left alone.
    fun importBlock(raw: String): String {
        val pid = activeProfile()?.id ?: return "No profile to import into"
        if (raw.isBlank()) return "Paste some lines like Email: you@example.com"
        var filled = 0
        var added = 0
        var skipped = 0
        val lines = raw.replace("\r", "").split("\n")
        for (line0 in lines) {
            var line = line0.trim()
            if (line.isEmpty()) continue
            while (line.isNotEmpty() && (line.startsWith("-") || line.startsWith("•") || line.startsWith("*"))) {
                line = line.substring(1).trim()
            }
            val sep = listOf(line.indexOf(":"), line.indexOf("=")).filter { it > 0 }.minOrNull() ?: continue
            val label = line.substring(0, sep).trim()
            val value = line.substring(sep + 1).trim()
            if (label.isBlank() || value.isBlank()) continue
            val cleanVal = value.take(300)
            val kind = FieldKind.values().firstOrNull { it.label.equals(label, true) }
                ?: FieldKind.values().firstOrNull { it.key.equals(label.lowercase().replace(" ", "_").replace("-", "_"), true) }
            val key = kind?.key ?: FieldMatcher.matchKey(label.lowercase())
            val builtinKind = if (key != null) FieldKind.byKey(key) else null
            if (builtinKind != null) {
                var f = fields.firstOrNull { it.profileId == pid && it.builtin && it.key == builtinKind.key }
                if (f == null && builtinKind.key in FieldKind.OPTIONAL_KEYS) {
                    addOptionalFields(pid)
                    f = fields.firstOrNull { it.profileId == pid && it.builtin && it.key == builtinKind.key }
                }
                if (f == null) {
                    skipped += 1
                    continue
                }
                if (f.value.isBlank()) {
                    f.value = cleanVal
                    filled += 1
                } else {
                    skipped += 1
                }
            } else {
                val existing = fields.firstOrNull { it.profileId == pid && !it.builtin && it.label.equals(label, true) }
                if (existing != null) {
                    if (existing.value.isBlank()) {
                        existing.value = cleanVal
                        filled += 1
                    } else {
                        skipped += 1
                    }
                } else {
                    val words = label.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.take(4).joinToString(",")
                    fields.add(
                        FillField(
                            id = UUID.randomUUID().toString(),
                            profileId = pid,
                            key = "custom",
                            label = label.take(40),
                            value = cleanVal,
                            group = "Custom",
                            colorIdx = 4,
                            sensitive = false,
                            matchWords = words,
                            builtin = false
                        )
                    )
                    added += 1
                }
            }
        }
        val total = filled + added
        val summary = when {
            total == 0 && skipped == 0 -> "No Label: value lines found"
            total == 0 -> "Nothing new · $skipped already filled"
            skipped > 0 -> "Imported $total detail(s) · skipped $skipped already filled"
            else -> "Imported $total detail(s)"
        }
        if (total > 0) {
            checkValueEggs(pid)
            addLog("BLOCK IMPORTED", "$total detail(s)")
            awardEgg("paste_import")
            save()
        }
        lastMsg = summary
        return summary
    }

    // ---------- redacted card as a PNG ----------

    fun renderCardPng(): String? {
        return try {
            val text = redactedCard()
            val lines = text.split("\n")
            val w = 1080
            val pad = 56
            val lineH = 46
            val h = pad * 2 + 120 + lines.size * lineH
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bmp)
            cv.drawColor(android.graphics.Color.parseColor("#080D1A"))
            val frame = android.graphics.Paint().apply {
                color = android.graphics.Color.parseColor("#39C6FF")
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 4f
            }
            cv.drawRect(24f, 24f, (w - 24).toFloat(), (h - 24).toFloat(), frame)
            val gold = android.graphics.Paint().apply {
                color = android.graphics.Color.parseColor("#F4C95D")
                textSize = 42f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                isAntiAlias = true
            }
            cv.drawText("AUTOFILL · SAFE CARD", pad.toFloat(), pad + 34f, gold)
            val body = android.graphics.Paint().apply {
                color = android.graphics.Color.parseColor("#EAF4FF")
                textSize = 28f
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.NORMAL)
                isAntiAlias = true
            }
            var y = pad + 104f
            for (ln in lines) {
                cv.drawText(ln.take(48), pad.toFloat(), y, body)
                y += lineH
            }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(exportDir, "autofill-card-$stamp.png")
            val out = FileOutputStream(file)
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            out.close()
            bmp.recycle()
            addLog("CARD IMAGE", file.name)
            awardEgg("card_png")
            save()
            lastMsg = "Card image ready"
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    // ---------- autofill service callbacks ----------

    fun recordFill(profileName: String, keys: List<String>, packageName: String) {
        val n = incCounter("fill")
        val where = appLabel(packageName)
        addLog("FILLED", "$profileName · ${keys.size} field(s) · $where", packageName)
        val p = profiles.firstOrNull { it.name == profileName }
        if (p != null) {
            for (f in fields) {
                if (f.profileId == p.id && f.key in keys) {
                    f.useCount += 1
                    f.lastUsedAt = System.currentTimeMillis()
                }
            }
        }
        if (n >= 1) awardEgg("first_fill")
        if (n >= 10) awardEgg("fill_10")
        save()
    }

    // Called by the autofill service whenever it puts a suggestion in front of the user.
    fun recordOffer(profileName: String, keys: List<String>, packageName: String, domain: String = "") {
        val where = appLabel(packageName)
        val site = normDomain(domain)
        val pkgTag = if (site.isNotBlank()) "$packageName|$site" else packageName
        val title = "$profileName · ${keys.size} field(s) · $where" + (if (site.isNotBlank()) " · $site" else "")
        val prev = log.firstOrNull()
        if (prev != null && prev.action == "SUGGESTED" && prev.title == title && prev.pkg == pkgTag && System.currentTimeMillis() - prev.at < 8000) return
        val n = incCounter("fill")
        addLog("SUGGESTED", title, pkgTag)
        if (n >= 1) awardEgg("first_fill")
        if (n >= 10) awardEgg("fill_10")
        save()
    }

    // ---------- misc actions ----------

    fun clearAllFields() {
        fields.removeAll { !it.builtin }
        for (f in fields) if (f.builtin) f.value = ""
        candidates.clear()
        freshFieldId = null
        addLog("CLEARED ALL", "vault")
        save()
        awardEgg("clear_all")
        lastMsg = "All fields cleared"
    }

    fun clearLog() {
        log.clear()
        save()
        awardEgg("log_cleared")
        lastMsg = "Activity log cleared"
    }

    // ---------- backup ----------

    private fun deriveKey(pass: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pass.toCharArray(), salt, PBKDF2_ITER, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun exportBackup(password: String): String? {
        return try {
            val root = JSONObject()
            root.put("app", "autofill")
            root.put("version", 1)
            root.put("createdAt", System.currentTimeMillis())
            val pr = JSONArray()
            for (p in profiles) pr.put(p.toJson())
            root.put("profiles", pr)
            root.put("activeProfileId", activeProfileId)
            val fl = JSONArray()
            for (f in fields) {
                val o = JSONObject()
                o.put("id", f.id)
                o.put("profileId", f.profileId)
                o.put("key", f.key)
                o.put("label", f.label)
                o.put("value", f.value)
                o.put("group", f.group)
                o.put("colorIdx", f.colorIdx)
                o.put("sensitive", f.sensitive)
                o.put("matchWords", f.matchWords)
                o.put("builtin", f.builtin)
                o.put("optional", f.optional)
                o.put("pinned", f.pinned)
                o.put("note", f.note)
                o.put("createdAt", f.createdAt)
                o.put("useCount", f.useCount)
                fl.put(o)
            }
            root.put("fields", fl)
            val ar = JSONObject()
            for ((k, v) in appRules) ar.put(k, v)
            root.put("appRules", ar)
            val plain = root.toString().toByteArray(Charsets.UTF_8)
            val salt = ByteArray(16).also { token.nextBytes(it) }
            val iv = ByteArray(12).also { token.nextBytes(it) }
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plain)
            val out = JSONObject()
            out.put("app", "autofill")
            out.put("version", 1)
            out.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            out.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            out.put("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val f = File(exportDir, "autofill-backup-$stamp.afill")
            f.writeText(out.toString())
            lastBackupAt = System.currentTimeMillis()
            save()
            awardEgg("export_1")
            f.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun importBackup(raw: String, password: String): Int? {
        return try {
            val outer = JSONObject(raw)
            if (outer.optString("app") != "autofill") return null
            val salt = Base64.decode(outer.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(outer.getString("iv"), Base64.NO_WRAP)
            val ct = Base64.decode(outer.getString("ct"), Base64.NO_WRAP)
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(ct), Charsets.UTF_8)
            val inner = JSONObject(plain)
            var count = 0
            val pr = inner.optJSONArray("profiles")
            if (pr != null) {
                for (i in 0 until pr.length()) {
                    val p = Profile.fromJson(pr.getJSONObject(i))
                    if (profiles.none { it.id == p.id || it.name.equals(p.name, true) }) {
                        profiles.add(p)
                        count += 1
                    }
                }
            }
            val fl = inner.optJSONArray("fields")
            if (fl != null) {
                for (i in 0 until fl.length()) {
                    val o = fl.getJSONObject(i)
                    val f = FillField(
                        id = o.optString("id"),
                        profileId = o.optString("profileId"),
                        key = o.optString("key", "custom"),
                        label = o.optString("label", "Field"),
                        value = o.optString("value", ""),
                        group = o.optString("group", "Custom"),
                        colorIdx = o.optInt("colorIdx", 0),
                        sensitive = o.optBoolean("sensitive", false),
                        matchWords = o.optString("matchWords", ""),
                        builtin = o.optBoolean("builtin", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        useCount = o.optInt("useCount", 0),
                        optional = o.optBoolean("optional", false),
                        pinned = o.optBoolean("pinned", false),
                        note = o.optString("note", "")
                    )
                    val profileExists = profiles.any { it.id == f.profileId }
                    if (!profileExists) continue
                    val dupBuiltin = f.builtin && fields.any { it.profileId == f.profileId && it.builtin && it.key == f.key }
                    val dupCustom = !f.builtin && fields.any { it.id == f.id || (it.profileId == f.profileId && it.label.equals(f.label, true)) }
                    if (dupBuiltin) {
                        val existing = fields.first { it.profileId == f.profileId && it.builtin && it.key == f.key }
                        if (existing.value.isBlank() && f.value.isNotBlank()) existing.value = f.value
                    } else if (!dupCustom) {
                        fields.add(f)
                        count += 1
                    }
                }
            }
            val ar = inner.optJSONObject("appRules")
            if (ar != null) for (k in ar.keys()) appRules[k] = ar.optString(k, "ASK")
            val dr = inner.optJSONObject("domainRules")
            if (dr != null) for (k in dr.keys()) domainRules[k] = dr.optString(k, "ASK")
            if (profiles.isNotEmpty() && profiles.none { it.id == activeProfileId }) activeProfileId = profiles[0].id
            if (count > 0) awardEgg("import_1")
            save()
            count
        } catch (_: Throwable) {
            null
        }
    }

    // ---------- eggs ----------

    fun incCounter(key: String): Int {
        val n = (counters[key] ?: 0) + 1
        counters[key] = n
        return n
    }

    fun counter(key: String): Int = counters[key] ?: 0

    fun markFilterChip(idx: Int) {
        val mask = (counters["filter_mask"] ?: 0) or (1 shl (idx % 16))
        counters["filter_mask"] = mask
        var n = 0
        for (i in 0 until 16) if ((mask shr i) and 1 == 1) n += 1
        if (n >= 4) awardEgg("filter_4")
    }

    fun awardEgg(id: String) {
        if (eggsFound.containsKey(id)) return
        val egg = Eggs.byId(id) ?: return
        eggsFound[id] = System.currentTimeMillis()
        eggFxTitle = egg.name
        eggFxSub = Eggs.reaction(id)
        eggFxTick += 1
        confettiTick += 1
        lastMsg = "\uD83E\uDD5A ${eggsFound.size}/${Eggs.total()} eggs found"
        feedback(true)
        val found = eggsFound.size
        if (found >= 3) awardEgg("egg_3_found")
        if (found >= 10) awardEgg("egg_10_found")
        if (found >= 28) awardEgg("egg_28_found")
        if (found >= 50) awardEgg("egg_50_found")
        if (found >= 100) awardEgg("egg_100_found")
        if (eggsFound.size >= Eggs.total()) awardEgg("egg_all_found")
        save()
    }

    fun checkDateEggs() {
        val cal = Calendar.getInstance()
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (month == 8 && day == 28) awardEgg("date_birthday")
        if (dow == Calendar.FRIDAY) awardEgg("date_friday")
        if (month == 1 && day == 1) awardEgg("date_newyear")
        if (day == 28) awardEgg("date_28")
        if (hour in 0..4) awardEgg("date_midnight")
        if (hour == 10 && minute == 10) awardEgg("date_1010")
        if (hour == 3) awardEgg("date_3am")
        if (dow == Calendar.SATURDAY) awardEgg("date_weekend")
        if (day == 1) awardEgg("date_first_day")
        if (month == 7) awardEgg("date_summer")
    }
}
