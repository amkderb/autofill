package com.ace.autofill

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfilesScreen(store: VaultStore) {
    val rev = store.rev
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(3) }
    var newIcon by remember { mutableStateOf(PROFILE_ICONS[0]) }
    var editId by remember { mutableStateOf("") }
    var editName by remember { mutableStateOf("") }
    var editNote by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PROFILES", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text("${store.profiles.size} PROFILE(S)", color = C.Muted, fontSize = 11.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.Mint) {
                SectionTitle("NEW PROFILE", color = C.Mint)
                KField(newName, { newName = it }, "Profile name", "New profile name")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    for (i in C.ColorNames.indices) {
                        PChip(C.ColorNames[i], newColor == i, C.byIdx(i)) { newColor = i }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("ICON", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    for (ic in PROFILE_ICONS) {
                        PChip(ic, newIcon == ic, C.Gold) { newIcon = ic }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PButton("ADD PROFILE", modifier = Modifier.fillMaxWidth()) {
                    if (store.addProfile(newName, newColor, newIcon) != null) {
                        newName = ""
                        newColor = (newColor + 1) % C.AppColors.size
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Each profile has its own 15 built-in fields plus its own custom fields. Switch any time; autofill offers every profile that matches.", color = C.Dim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("YOUR PROFILES", right = "TAP SWITCH TO ACTIVATE")
            for (p in store.profiles.toList()) {
                val col = C.byIdx(p.colorIdx)
                val active = p.id == store.activeProfileId
                KCard(accent = if (active) C.Gold else col) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(28.dp).background(col))
                        Spacer(Modifier.width(9.dp))
                        KindBadge(p.icon.ifBlank { "◆" }, p.colorIdx, 26)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name.uppercase(), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                                if (active) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("ACTIVE", color = C.Gold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                }
                            }
                            Text("${store.filledCount(p.id)} / ${store.builtinCount(p.id)} built-in fields filled", color = C.Muted, fontSize = 10.sp)
                            if (p.note.isNotBlank()) {
                                Text("NOTE · ${p.note}", color = C.Gold, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!active) {
                            SmallBtn("SWITCH", C.Mint) { store.switchProfile(p.id) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        SmallBtn("RENAME", C.Gold) {
                            editId = if (editId == p.id) "" else p.id
                            editName = p.name
                            editNote = p.note
                        }
                        Spacer(Modifier.width(6.dp))
                        SmallBtn("MOVE UP", C.Mint) { store.moveProfile(p.id, -1) }
                        Spacer(Modifier.width(6.dp))
                        SmallBtn("MOVE DOWN", C.Mint) { store.moveProfile(p.id, 1) }
                        Spacer(Modifier.width(6.dp))
                        SmallBtn("DUPLICATE", C.Violet) { store.duplicateProfile(p.id) }
                        Spacer(Modifier.width(6.dp))
                        SmallBtn("DELETE", C.Danger) { store.deleteProfile(p.id) }
                    }
                    if (editId == p.id) {
                        Spacer(Modifier.height(8.dp))
                        KField(editName, { editName = it }, "Profile name", "Rename profile field")
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            for (i in C.ColorNames.indices) {
                                PChip(C.ColorNames[i], p.colorIdx == i, C.byIdx(i)) { store.setProfileColor(p.id, i) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            for (ic in PROFILE_ICONS) {
                                PChip(ic, p.icon == ic, C.byIdx(p.colorIdx)) { store.setProfileIcon(p.id, ic) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        PButton("SAVE RENAME", modifier = Modifier.fillMaxWidth()) {
                            store.renameProfile(p.id, editName)
                            editId = ""
                        }
                        Spacer(Modifier.height(8.dp))
                        KField(editNote, { editNote = it }, "Profile note (optional)", "Profile note", multiline = true)
                        Spacer(Modifier.height(6.dp))
                        PGhostButton("SAVE NOTE", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                            store.setProfileNote(p.id, editNote)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActivityScreen(store: VaultStore) {
    val rev = store.rev
    var filter by remember { mutableStateOf("ALL") }
    val entries = store.log.filter { e ->
        when (filter) {
            "SUGGESTED" -> e.action == "SUGGESTED"
            "SAVED" -> e.action == "SAVED"
            "COPIED" -> e.action == "COPIED"
            else -> true
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "ACTIVITY", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                modifier = Modifier.weight(1f).combinedClickable(onClick = {}, onLongClick = { store.awardEgg("lp_activity") })
            )
            PGhostButton("CLEAR LOG", onClick = { store.clearLog() })
        }
        Text("Autofill & usage log · ${store.log.size} events", color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp)) {
            val filters = listOf("ALL", "SUGGESTED", "SAVED", "COPIED")
            for (f in filters) {
                PChip(f, filter == f, C.Mint) {
                    filter = f
                    if (f != "ALL") store.awardEgg("log_filter")
                }
            }
        }
        val offered = store.offerSummary()
        KCard(accent = C.Violet) {
            Column(
                Modifier.fillMaxWidth().combinedClickable(
                    onClick = { store.awardEgg("usage_view") },
                    onLongClick = { store.awardEgg("usage_view") }
                )
            ) {
                Text("WHERE AUTOFILL WAS OFFERED", color = C.Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(2.dp))
                if (offered.isEmpty()) {
                    Text("NO SUGGESTIONS YET · nothing has asked for your details", color = C.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(offered.take(4).joinToString(" · ") { "${it.first} ${it.second}" }, color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("apps and sites where AutoFill showed a suggestion", color = C.Dim, fontSize = 9.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (store.log.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultIcon(54)
                Spacer(Modifier.height(8.dp))
                Text("No activity yet", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Saves, copies, fills and profile switches show up here", color = C.Muted, fontSize = 11.sp)
            }
        } else if (entries.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultIcon(50)
                Spacer(Modifier.height(8.dp))
                Text("NO MATCHING EVENTS", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Nothing under $filter yet", color = C.Muted, fontSize = 11.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(entries) { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(3.dp)).background(C.Card)
                            .border(1.dp, C.Border, RoundedCornerShape(3.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(3.dp).height(26.dp).background(if (e.action.contains("COPIED") || e.action.contains("FILLED")) C.Mint else C.Gold))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.action, color = C.Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                            Text(if (e.title.isBlank()) "(vault)" else e.title, color = C.Text, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (e.pkg.isNotBlank()) {
                                Text("APP · ${store.appLabel(e.pkg).uppercase()}", color = C.Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(VaultUtil.timeAgo(e.at), color = C.Dim, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(store: VaultStore, onNav: (Route) -> Unit) {
    val rev = store.rev
    val ctx = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var verTaps by remember { mutableStateOf(0) }
    val bioAvail = remember { hasBiometric(ctx) }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        Text(
            "SETTINGS", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp,
            modifier = Modifier.padding(bottom = 10.dp).combinedClickable(onClick = {}, onLongClick = { store.awardEgg("lp_settings") })
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle("SECURITY")
            KCard {
                PButton("LOCK NOW", modifier = Modifier.fillMaxWidth()) { store.lock() }
                Spacer(Modifier.height(8.dp))
                SwitchRow("Instant lock when leaving", "Locks as soon as the app leaves the screen or the phone sleeps", store.lockOnLeave) { store.changeLockOnLeave(it) }
                if (bioAvail) {
                    SwitchRow("Fingerprint unlock", "Use the sensor instead of your PIN", store.biometricOn) { store.setBiometric(it) }
                    SwitchRow("Fingerprint before copying", "Copying a masked field asks for your print first", store.bioCopy) { store.changeBioCopy(it) }
                } else {
                    Text("Fingerprint unlock is not available on this phone (no enrolled fingerprint).", color = C.Dim, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                PGhostButton("CHANGE PIN", modifier = Modifier.fillMaxWidth()) { onNav(Route.ChangePin) }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("AUTOFILL")
            KCard(accent = if (store.autofillOn) C.Mint else C.Orange) {
                Text(
                    if (store.autofillOn) "Autofill service: ON" else "Autofill service: OFF",
                    color = if (store.autofillOn) C.Mint else C.Orange, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                SwitchRow("Offer autofill suggestions", "Android shows an AutoFill chip on forms; nothing fills until you tap it", store.autofillOn) { store.setAutofill(it) }
                Spacer(Modifier.height(4.dp))
                Text("Always asks: AutoFill never types into a form by itself. You tap the suggestion (and pick the profile) every time.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                PButton("OPEN AUTOFILL SETTINGS", modifier = Modifier.fillMaxWidth()) {
                    try {
                        val i = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                            putExtra("android.provider.extra.AUTOFILL_SERVICE", ComponentName(ctx, AutoFillService::class.java))
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        ctx.startActivity(i)
                    } catch (_: Throwable) {
                        try {
                            ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Throwable) {
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Or: Android Settings → Passwords & accounts → Autofill → AutoFill", color = C.Dim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("APP RULES")
            KCard {
                Text("Per-app autofill rules: ask every time (default), quick fill with one tap, or never offer on that app. Every rule still asks before anything fills.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                PGhostButton("APP RULES (${store.appRules.size})", modifier = Modifier.fillMaxWidth(), fg = C.Mint) { onNav(Route.AppRules) }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("LEARN NEW FIELDS")
            KCard(accent = if (store.learnOn) C.Mint else C.Border) {
                Text(
                    if (store.learnOn) "Field learner: ON" else "Field learner: OFF",
                    color = if (store.learnOn) C.Mint else C.Orange, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                SwitchRow("Learn as I type", "The accessibility helper notices new text in form fields and offers to save it - never saves by itself", store.learnOn) { store.setLearn(it) }
                Spacer(Modifier.height(4.dp))
                Text("Forms you submit through AutoFill also offer their new fields here, and turning the helper on adds typed fields from other apps. You review and approve each one.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    PGhostButton("OPEN ACCESSIBILITY SETTINGS", modifier = Modifier.weight(1f), fg = C.Mint) {
                        try {
                            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Throwable) {
                            store.lastMsg = "Couldn't open settings"
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    PGhostButton("LEARNED (${store.candidates.size})", modifier = Modifier.weight(1f), fg = C.Gold) { onNav(Route.LearnReview) }
                }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("FEEDBACK")
            KCard {
                SwitchRow("Vibration & sound", "Small buzz and beep when a detail saves or copies", store.feedbackOn) { store.setFeedback(it) }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("ASK PALLY · REDACTED SHARE", color = C.Gold)
            KCard(accent = C.Gold) {
                Text("Make a safe copy of your profile with every value masked, ready to send to Pally when you want help with a form or a detail.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                PGhostButton("OPEN SHARE CARD", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { onNav(Route.PallyShare) }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("EASTER EGGS", color = C.Violet)
            KCard(accent = C.Violet) {
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onNav(Route.EggsLog) }, onLongClick = { store.awardEgg("lp_counter") }), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("EGGS FOUND", color = C.Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text("${store.eggsFound.size} / ${Eggs.total()}", color = C.Gold, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    }
                    PGhostButton("EGGS LOG", fg = C.Gold, onClick = { onNav(Route.EggsLog) })
                }
                Spacer(Modifier.height(4.dp))
                Text("One egg is featured every day with a hint. Found ones get scratched off the log, so no repeats.", color = C.Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("BACKUP & DATA")
            KCard {
                Text(
                    "Last backup: ${if (store.lastBackupAt == 0L) "never" else VaultUtil.fullDate(store.lastBackupAt)}",
                    color = if (store.backupDue()) C.Orange else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                PGhostButton("ENCRYPTED BACKUP", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { onNav(Route.Backup) }
                Spacer(Modifier.height(8.dp))
                if (!confirmClear) {
                    PGhostButton("CLEAR ALL FIELDS", modifier = Modifier.fillMaxWidth(), fg = C.Danger) { confirmClear = true }
                } else {
                    Text("CLEAR EVERYTHING?", color = C.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        PButton("YES, CLEAR ALL", modifier = Modifier.weight(1f), bg = C.Danger, fg = C.Text) {
                            store.clearAllFields()
                            confirmClear = false
                        }
                        Spacer(Modifier.width(8.dp))
                        PGhostButton("CANCEL", modifier = Modifier.weight(1f)) { confirmClear = false }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            Box(
                Modifier.fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            verTaps += 1
                            if (verTaps >= 7) store.awardEgg("version_7")
                            if (verTaps >= 14) store.awardEgg("version_14")
                        },
                        onLongClick = { store.awardEgg("version_long") }
                    ).padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("AUTOFILL v1.4", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("System interface · on-phone only · no internet permission · no account · never Google Play", color = C.Dim, fontSize = 9.sp, textAlign = TextAlign.Center)
                    Text("// every field already knows its place", color = C.Dim, fontSize = 9.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BackupScreen(store: VaultStore, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var expPw by remember { mutableStateOf("") }
    var expPath by remember { mutableStateOf("") }
    var expErr by remember { mutableStateOf("") }
    var importRaw by remember { mutableStateOf("") }
    var importName by remember { mutableStateOf("") }
    var impPw by remember { mutableStateOf("") }
    var impErr by remember { mutableStateOf("") }
    var impMsg by remember { mutableStateOf("") }
    var csvPath by remember { mutableStateOf("") }
    var csvRaw by remember { mutableStateOf("") }
    var csvMsg by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                importRaw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                importName = uri.lastPathSegment ?: "backup file"
                impErr = if (importRaw.isEmpty()) "That file is empty" else ""
                impMsg = ""
            } catch (_: Throwable) {
                impErr = "Couldn't read that file"
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        val titleMod = Modifier.combinedClickable(onClick = {}, onLongClick = { store.awardEgg("lp_backup_title") })
        ScreenHeader("ENCRYPTED BACKUP", onBack = onBack, titleModifier = titleMod)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.Mint) {
                SectionTitle("EXPORT", color = C.Mint)
                Text("Write an encrypted copy of every profile and field to a file. It opens only with the backup password you type here - nobody can reset it.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                KField(expPw, { expPw = it; expErr = "" }, "Backup password (min 4)", "Export password field", secret = true)
                if (expErr.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(expErr, color = C.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                PButton("EXPORT BACKUP", modifier = Modifier.fillMaxWidth()) {
                    if (expPw.length < 4) {
                        expErr = "Use at least 4 characters"
                    } else {
                        val p = store.exportBackup(expPw)
                        if (p == null) {
                            expErr = "Couldn't write the backup"
                        } else {
                            expPath = p
                            expErr = ""
                            store.lastMsg = "[SYSTEM] Backup saved"
                        }
                    }
                }
                if (expPath.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Saved backup:", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(File(expPath).name, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(expPath, color = C.Dim, fontSize = 9.sp)
                    Spacer(Modifier.height(8.dp))
                    PGhostButton("SHARE BACKUP", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                        try {
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(expPath))
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            store.awardEgg("backup_share")
                            ctx.startActivity(Intent.createChooser(i, "Share backup"))
                        } catch (_: Throwable) {
                            store.lastMsg = "Couldn't share"
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            KCard(accent = C.Gold) {
                SectionTitle("IMPORT")
                Text("Pick an AutoFill .afill backup and enter its password. Profiles and fields merge into this vault; nothing already here is deleted.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                PGhostButton("CHOOSE BACKUP FILE", modifier = Modifier.fillMaxWidth()) { picker.launch(arrayOf("*/*")) }
                if (importName.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("File: $importName", color = C.Mint, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    KField(impPw, { impPw = it; impErr = "" }, "Backup password", "Import password field", secret = true)
                    Spacer(Modifier.height(8.dp))
                    PButton("IMPORT & MERGE", modifier = Modifier.fillMaxWidth()) {
                        val n = store.importBackup(importRaw, impPw)
                        if (n == null) {
                            impErr = "Wrong password or not an AutoFill backup"
                        } else {
                            impMsg = "Imported $n item(s)"
                            impErr = ""
                            importRaw = ""
                        }
                    }
                }
                if (impErr.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(impErr, color = C.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (impMsg.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(impMsg, color = C.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            KCard(accent = C.Orange) {
                SectionTitle("PLAIN CSV · MOVE TO A PC", color = C.Orange)
                Text("A plain .csv of your saved fields that any spreadsheet opens - not encrypted, so every value is readable. Share it only with yourself and delete it when done.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                PButton("EXPORT CSV", modifier = Modifier.fillMaxWidth(), bg = C.Gold, fg = C.Ink) {
                    val cp = store.exportCsv()
                    if (cp == null) {
                        csvMsg = "Couldn't write the CSV"
                    } else {
                        csvPath = cp
                        csvMsg = "CSV saved"
                    }
                }
                if (csvPath.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Saved CSV:", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(File(csvPath).name, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    PGhostButton("SHARE CSV", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                        try {
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(csvPath))
                            val i = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            store.awardEgg("backup_share")
                            ctx.startActivity(Intent.createChooser(i, "Share CSV"))
                        } catch (_: Throwable) {
                            store.lastMsg = "Couldn't share"
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("IMPORT CSV", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                KField(csvRaw, { csvRaw = it; csvMsg = "" }, "Paste CSV rows here", "CSV import field", multiline = true)
                Text("Rows: profile,label,value,group,sensitive,matchWords - or just label,value. Profiles match by name; new labels become custom fields; empty built-in fields get filled.", color = C.Dim, fontSize = 10.sp)
                Spacer(Modifier.height(6.dp))
                PButton("IMPORT CSV", modifier = Modifier.fillMaxWidth()) {
                    val n = store.importCsv(csvRaw)
                    csvMsg = if (n == null) "Nothing to import" else "Imported $n row(s)"
                    if (n != null && n > 0) csvRaw = ""
                }
                if (csvMsg.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(csvMsg, color = C.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ChangePinScreen(store: VaultStore, onBack: () -> Unit) {
    var stage by remember { mutableStateOf("old") }
    var oldPin by remember { mutableStateOf("") }
    var newPin1 by remember { mutableStateOf("") }
    var newPin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(newPin1) {
        if (stage == "new" && newPin1.length == 6) {
            newPin2 = ""
            error = ""
            stage = "confirm"
        }
    }
    LaunchedEffect(newPin2) {
        if (stage == "confirm" && newPin2.length == 6) {
            if (newPin2 != newPin1) {
                error = "PINs didn't match - start again"
                newPin1 = ""
                newPin2 = ""
                stage = "new"
            } else if (store.changePin(oldPin, newPin1)) {
                store.lastMsg = "[SYSTEM] PIN changed"
                onBack()
            } else {
                error = "Old PIN was wrong"
                oldPin = ""
                newPin1 = ""
                newPin2 = ""
                stage = "old"
            }
        }
    }
    when (stage) {
        "old" -> PinEntry(
            title = "ENTER CURRENT PIN",
            sub = "Check it is you before changing",
            pin = oldPin,
            error = error,
            onDigit = { if (oldPin.length < 6) oldPin += it },
            onBackspace = { oldPin = oldPin.dropLast(1) },
            onBack = onBack
        )
        "new" -> PinEntry(
            title = "CHOOSE A NEW PIN",
            sub = "6 new digits for your vault",
            pin = newPin1,
            error = error,
            onDigit = { if (newPin1.length < 6) newPin1 += it },
            onBackspace = { newPin1 = newPin1.dropLast(1) },
            onBack = { stage = "old"; newPin1 = ""; error = "" }
        )
        else -> PinEntry(
            title = "CONFIRM NEW PIN",
            sub = "Type the same 6 digits again",
            pin = newPin2,
            error = error,
            onDigit = { if (newPin2.length < 6) newPin2 += it },
            onBackspace = { newPin2 = newPin2.dropLast(1) },
            onBack = { stage = "new"; newPin2 = ""; newPin1 = ""; error = "" }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EggsLogScreen(store: VaultStore, onBack: () -> Unit) {
    LaunchedEffect(Unit) { store.awardEgg("egg_log_open") }
    val daily = Eggs.daily(store.eggsFound.keys)
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader("EGGS", onBack = onBack, right = "${store.eggsFound.size}/${Eggs.total()}")
        KCard(accent = C.Violet) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(
                    onClick = { store.awardEgg("hint_tap") },
                    onLongClick = { store.awardEgg("lp_hint") }
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("EGG OF THE DAY", color = C.Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(3.dp))
                    if (daily != null) Text("HINT: ${daily.hint}", color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    else Text("All ${Eggs.total()} eggs found!", color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Find eggs in any order - each one is scratched off the log the moment you find it. The daily hint only picks from eggs you have not found yet.", color = C.Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(Eggs.all) { egg ->
                val ts = store.eggsFound[egg.id]
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 5.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (ts != null) C.Card else C.Bg2)
                        .border(1.dp, if (ts != null) C.Gold.copy(alpha = 0.5f) else C.Border, RoundedCornerShape(3.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (ts != null) "\u2713" else "?", color = if (ts != null) C.Gold else C.Dim, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (ts != null) egg.name else "???",
                        color = if (ts != null) C.Text else C.Muted,
                        fontSize = 12.sp, fontWeight = if (ts != null) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (ts != null) Text(VaultUtil.shortDate(ts), color = C.Dim, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun AppRulesScreen(store: VaultStore, onBack: () -> Unit) {
    val rev = store.rev
    val pkgs = store.knownAppPackages()
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader("APP RULES", onBack = onBack, right = "${store.appRules.size} set")
        Text(
            "Choose how AutoFill behaves in each app. Every option still asks before anything fills - quick fill just shows one ready profile.",
            color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp)
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (pkgs.isEmpty()) {
                KCard(accent = C.Gold) {
                    Text("NO APPS SEEN YET", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "When a form in another app asks AutoFill for a fill, or the field learner catches a detail there, that app shows up here with its rule. Default rule: ask every time.",
                        color = C.Muted, fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
            } else {
                for (pkg in pkgs) {
                    val mode = store.appRule(pkg)
                    KCard(accent = if (mode == "OFF") C.Orange else if (mode == "QUICK") C.Gold else C.Mint) {
                        Text(store.appLabel(pkg).uppercase(), color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(pkg, color = C.Dim, fontSize = 10.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            PChip("ASK EVERY TIME", mode == "ASK", C.Mint) { store.setAppRule(pkg, "ASK") }
                            PChip("QUICK FILL", mode == "QUICK", C.Gold) { store.setAppRule(pkg, "QUICK") }
                            PChip("NEVER HERE", mode == "OFF", C.Orange) { store.setAppRule(pkg, "OFF") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            KCard(accent = C.Violet) {
                Text("HOW EACH RULE WORKS", color = C.Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text("ASK EVERY TIME - shows every profile that matches; you tap the one to use.", color = C.Muted, fontSize = 11.sp)
                Text("QUICK FILL - shows one suggestion for the active profile, one tap to apply.", color = C.Muted, fontSize = 11.sp)
                Text("NEVER HERE - AutoFill shows nothing in that app.", color = C.Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("WEB DOMAINS · BROWSERS", color = C.Mint)
            val domains = store.knownDomains()
            if (domains.isEmpty()) {
                KCard(accent = C.Gold) {
                    Text("NO SITES SEEN YET", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "When a form inside a browser asks AutoFill for a fill, the site's domain shows up here with its own rule. A site rule wins over the browser app's rule.",
                        color = C.Muted, fontSize = 11.sp
                    )
                }
            } else {
                for (d in domains) {
                    val dmode = store.domainRule(d).ifBlank { "ASK" }
                    KCard(accent = if (dmode == "OFF") C.Orange else if (dmode == "QUICK") C.Gold else C.Mint) {
                        Text(d.uppercase(), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            PChip("ASK EVERY TIME", dmode == "ASK", C.Mint) { store.setDomainRule(d, "ASK") }
                            PChip("QUICK FILL", dmode == "QUICK", C.Gold) { store.setDomainRule(d, "QUICK") }
                            PChip("NEVER HERE", dmode == "OFF", C.Orange) { store.setDomainRule(d, "OFF") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
