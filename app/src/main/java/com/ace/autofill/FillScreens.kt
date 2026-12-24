package com.ace.autofill

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

private val SEARCH_EGG_PAIRS = listOf(
    "pally" to "q_pally", "ace" to "q_ace", "egg" to "q_egg", "vault" to "q_vault",
    "arise" to "q_arise", "42" to "q_42", "hello" to "q_hello", "hi" to "q_hello",
    "banana" to "q_banana", "pizza" to "q_pizza", "giza" to "q_giza", "egypt" to "q_egypt",
    "2012" to "q_2012", "august" to "q_august", "school" to "q_school", "homework" to "q_homework",
    "github" to "q_github", "email" to "q_email", "phone" to "q_phone", "autofill" to "q_fill",
    "fill" to "q_fill", "secret" to "q_secret", "monarch" to "q_monarch", "shadow" to "q_shadow",
    "konami" to "q_konami", "universe" to "q_universe", "goal" to "q_goal", "pingpong" to "q_pingpong",
    "ping pong" to "q_pingpong", "dance" to "q_dance", "code" to "q_code", "password" to "q_password",
    "s" to "q_monarch2"
)

private fun checkSearchEggs(store: VaultStore, q: String) {
    val s = q.trim().lowercase()
    if (s.isEmpty()) return
    for ((word, id) in SEARCH_EGG_PAIRS) {
        if (s == word || (word.length >= 4 && s.contains(word))) {
            store.awardEgg(id)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FieldsScreen(
    store: VaultStore,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onLearn: () -> Unit,
    onPaste: () -> Unit,
    onShare: () -> Unit,
    onBackup: () -> Unit
) {
    val rev = store.rev
    val profile = store.activeProfile()
    var query by remember { mutableStateOf("") }
    var groupFilter by remember { mutableStateOf("ALL") }
    var allProfiles by remember { mutableStateOf(false) }
    var titleTaps by remember { mutableStateOf(0) }
    var emptyTaps by remember { mutableStateOf(0) }
    val activeId = profile?.id ?: ""

    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "AUTOFILL", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                modifier = Modifier.weight(1f).combinedClickable(
                    onClick = {
                        titleTaps += 1
                        if (titleTaps == 3) store.awardEgg("title_3")
                        if (titleTaps == 5) store.awardEgg("title_5")
                        if (titleTaps == 7) store.awardEgg("title_7")
                        if (titleTaps == 10) store.awardEgg("title_10")
                        if (titleTaps == 13) store.awardEgg("title_13")
                        if (titleTaps == 15) store.awardEgg("title_15")
                        if (titleTaps == 21) store.awardEgg("title_21")
                        if (titleTaps == 28) store.awardEgg("title_28")
                        if (titleTaps == 33) store.awardEgg("title_33")
                        if (titleTaps == 50) store.awardEgg("title_50")
                        if (titleTaps >= 100) store.awardEgg("title_100")
                    },
                    onLongClick = { store.awardEgg("title_long") }
                )
            )
            PGhostButton("ASK PALLY", fg = C.Gold, onClick = {
                store.awardEgg("share_open")
                onShare()
            })
        }
        Spacer(Modifier.height(4.dp))

        // profile switcher chips
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            for (p in store.profiles.toList()) {
                PChip(p.name.uppercase(), p.id == store.activeProfileId, C.byIdx(p.colorIdx)) {
                    store.switchProfile(p.id)
                }
            }
        }

        // active profile summary
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "PROFILE: ${(profile?.name ?: "-").uppercase()}",
                color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                modifier = Modifier.weight(1f).combinedClickable(
                    onClick = {},
                    onLongClick = { store.awardEgg("lp_profile_chip") }
                )
            )
            Text(
                "${store.filledCount(activeId)} / ${store.builtinCount(activeId)} FILLED",
                color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }
        val readyFrac by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (store.builtinCount(activeId) > 0) store.filledCount(activeId).toFloat() / store.builtinCount(activeId) else 0f,
            animationSpec = androidx.compose.animation.core.tween(600), label = "readyBar"
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("QUEST · DETAILS READY", color = C.Mint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("${store.filledCount(activeId)}/${store.builtinCount(activeId)}", color = C.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(C.Card2)) {
            Box(
                Modifier.fillMaxWidth(readyFrac.coerceIn(0.001f, 1f)).height(4.dp)
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(C.Mint, C.Gold)))
            )
        }
        Spacer(Modifier.height(6.dp))

        KCard(accent = if (store.autofillOn) C.Mint else C.Orange) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KindBadge("⚡", if (store.autofillOn) 0 else 5, 30)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (store.autofillOn) "AUTOFILL SERVICE: ARMED" else "AUTOFILL SERVICE: PAUSED",
                        color = if (store.autofillOn) C.Mint else C.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Android shows a suggestion - you tap to approve. It never fills by itself.",
                        color = C.Muted, fontSize = 10.sp
                    )
                }
            }
        }
        val expiryWarn = store.expiryWarning(activeId)
        if (expiryWarn.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            KCard(accent = C.Orange) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KindBadge("◷", 3, 30)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("CARD EXPIRY WARNING", color = C.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(expiryWarn, color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val recent = store.recentFields(6)
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SectionTitle("QUICK COPY", right = "${recent.size} recent", color = C.Mint)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 2.dp)) {
                for (rf in recent) {
                    PChip("${rf.label.uppercase()} · ${rf.masked().take(18)}", false, C.Mint) {
                        store.awardEgg("quick_copy")
                        store.copyField(rf.id)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (store.candidates.isNotEmpty()) {
            KCard(accent = C.Gold) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("LEARNED ${store.candidates.size} NEW FIELD(S)", color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Save the ones that belong to ${profile?.name ?: "this profile"}?", color = C.Muted, fontSize = 11.sp)
                    }
                    SmallBtn("REVIEW", C.Gold) { onLearn() }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            KField(query, {
                query = it
                checkSearchEggs(store, it)
                if (it.trim().length >= 3 && store.fieldsOf(activeId).none { f -> f.label.contains(it.trim(), true) || f.value.contains(it.trim(), true) }) {
                    store.awardEgg("search_empty")
                }
            }, "Search fields", "Search fields", modifier = Modifier.weight(1f))
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                SmallBtn("CLEAR", C.Mint) { query = "" }
            }
        }
        Spacer(Modifier.height(6.dp))

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp)) {
            PChip("ALL", groupFilter == "ALL", C.Mint) {
                groupFilter = "ALL"
                store.markFilterChip(0)
            }
            for ((i, g) in FIELD_GROUPS.withIndex()) {
                PChip(g.uppercase(), groupFilter == g, C.byIdx(i)) {
                    groupFilter = g
                    store.markFilterChip(i + 1)
                }
            }
            PChip("ALL PROFILES", allProfiles, C.Violet) {
                allProfiles = !allProfiles
                if (allProfiles) store.awardEgg("search_all")
            }
        }
        Spacer(Modifier.height(4.dp))

        val q = query.trim()
        val listScroll = rememberScrollState()
        LaunchedEffect(q, groupFilter, allProfiles, activeId) { listScroll.scrollTo(0) }
        val across = allProfiles && q.isNotEmpty()
        val pool = if (across) store.fields.toList() else store.fieldsOf(activeId)
        val list = pool.filter { f ->
            (across || groupFilter == "ALL" || f.group == groupFilter) &&
                (q.isEmpty() || f.label.contains(q, true) || f.value.contains(q, true) || f.matchWords.contains(q, true))
        }
        fun tagOf(f: FillField): String = if (across) (store.profiles.firstOrNull { it.id == f.profileId }?.name ?: "") else ""
        Column(Modifier.weight(1f).verticalScroll(listScroll).padding(bottom = 24.dp)) {
            if (store.filledCount(activeId) == 0 && q.isEmpty() && groupFilter == "ALL") {
                KCard(accent = C.Gold) {
                    Column(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                emptyTaps += 1
                                if (emptyTaps >= 5) store.awardEgg("empty_tap_5")
                            },
                            onLongClick = { store.awardEgg("lp_empty") }
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("NOTHING SAVED YET", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text("Tap any field below to add your details. Each profile keeps its own.", color = C.Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (list.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    VaultIcon(54)
                    Spacer(Modifier.height(8.dp))
                    Text("NO FIELDS HERE", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Try another search or group", color = C.Muted, fontSize = 11.sp)
                }
            } else {
                val pinnedList = list.filter { it.pinned }
                if (pinnedList.isNotEmpty()) {
                    SectionTitle("PINNED ★", right = "${pinnedList.size} pinned", color = C.Gold)
                    for (f in pinnedList) {
                        FieldRow(store, f, onOpen, tagOf(f))
                        Spacer(Modifier.height(6.dp))
                    }
                }
                val rest = list.filter { !it.pinned }
                val groupsInOrder = FIELD_GROUPS.filter { g -> rest.any { it.group == g } } + rest.map { it.group }.filter { it !in FIELD_GROUPS }.distinct()
                for (g in groupsInOrder) {
                    val inGroup = rest.filter { it.group == g }
                    if (inGroup.isEmpty()) continue
                    SectionTitle(g.uppercase(), right = "${inGroup.count { it.isFilled() }} filled", color = C.byIdx(FIELD_GROUPS.indexOf(g).coerceAtLeast(0)))
                    for (f in inGroup) {
                        FieldRow(store, f, onOpen, tagOf(f))
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(C.Emerald, C.Mint)))
                    .combinedClickable(
                        onClick = { onAdd() },
                        onLongClick = {
                            store.awardEgg("lp_fab")
                            onAdd()
                        }
                    ).padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("＋ ADD FIELD", color = C.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.8.sp)
            }
            Spacer(Modifier.height(8.dp))
            PGhostButton("LEARNED FIELDS (${store.candidates.size})", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { onLearn() }
            Spacer(Modifier.height(8.dp))
            PGhostButton("PASTE DETAILS", modifier = Modifier.fillMaxWidth(), fg = C.Mint) { onPaste() }
            if (!store.hasOptionalFields(activeId)) {
                Spacer(Modifier.height(8.dp))
                PGhostButton("＋ ADD CARD & ADDRESS FIELDS", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
                    store.addOptionalFields(activeId)
                }
            }
            if (store.backupDue() && q.isEmpty() && groupFilter == "ALL") {
                Spacer(Modifier.height(8.dp))
                KCard(accent = C.Orange) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("BACKUP REMINDER", color = C.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(
                                if (store.lastBackupAt == 0L) "No encrypted backup yet" else "Last backup ${VaultUtil.timeAgo(store.lastBackupAt)}",
                                color = C.Muted, fontSize = 10.sp
                            )
                        }
                        SmallBtn("BACKUP NOW", C.Gold) { onBackup() }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun markFilter(store: VaultStore, idx: Int) {
    store.markFilterChip(idx)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FieldRow(store: VaultStore, f: FillField, onOpen: (String) -> Unit, profileTag: String = "") {
    val col = C.byIdx(f.colorIdx)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(C.Card)
            .border(1.dp, if (f.isFilled()) col.copy(alpha = 0.55f) else C.Border, RoundedCornerShape(3.dp))
            .combinedClickable(
                onClick = {
                    store.recordFieldOpen(f.id)
                    onOpen(f.id)
                },
                onLongClick = { store.awardEgg("lp_field_row") }
            ).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KindBadge(if (f.builtin) (FieldKind.byKey(f.key)?.glyph ?: "◆") else "✎", f.colorIdx, 32)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.label.uppercase(), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
                if (f.builtin) {
                    val rk = FieldKind.byKey(f.key)?.rank ?: "C"
                    Spacer(Modifier.width(6.dp))
                    RankBadge(rk, col, 16)
                }
                if (f.sensitive) {
                    Spacer(Modifier.width(6.dp))
                    Text("MASKED", color = C.Gold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                if (f.pinned) {
                    Spacer(Modifier.width(6.dp))
                    Text("★", color = C.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                if (f.note.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text("NOTE", color = C.Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                if (profileTag.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(profileTag.uppercase(), color = C.Violet, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (f.isFilled()) f.masked() else "Tap to add",
                color = if (f.isFilled()) C.Mint else C.Dim, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (f.isFilled()) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(3.dp)).background(C.Card2)
                    .border(1.dp, C.Border, RoundedCornerShape(3.dp)).clickScale { store.copyField(f.id) }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .semantics { contentDescription = "Copy ${f.label}" }
            ) {
                Text("COPY", color = C.Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FieldEditScreen(store: VaultStore, id: String, onBack: () -> Unit) {
    val rev = store.rev
    val f = store.findField(id)
    if (f == null) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            ScreenHeader("FIELD", onBack = onBack)
            Text("This field no longer exists.", color = C.Muted, fontSize = 12.sp)
        }
        return
    }
    var value by remember(id) { mutableStateOf(f.value) }
    var label by remember(id) { mutableStateOf(f.label) }
    var matchWords by remember(id) { mutableStateOf(f.matchWords) }
    var group by remember(id) { mutableStateOf(f.group) }
    var colorIdx by remember(id) { mutableStateOf(f.colorIdx) }
    var note by remember(id) { mutableStateOf(f.note) }
    var bioMsg by remember(id) { mutableStateOf("") }
    val editCtx = LocalContext.current

    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader(f.label.uppercase(), onBack = onBack, right = f.group.uppercase())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.byIdx(f.colorIdx)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KindBadge(if (f.builtin) (FieldKind.byKey(f.key)?.glyph ?: "◆") else "✎", f.colorIdx, 36)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.label, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (f.builtin && f.optional) "Optional field · autofilled when a form asks"
                            else if (f.builtin) "Built-in field · autofilled when a form asks"
                            else "Custom field · autofilled when a form mentions your match words",
                            color = C.Muted, fontSize = 10.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                KField(value, { value = it }, "Value", "Field value", secret = f.sensitive)
                val valueCheck = if (f.builtin) FieldMatcher.checkValue(f.key, value) else ""
                if (valueCheck.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(valueCheck, color = C.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (f.builtin && f.key == FieldKind.BIRTHDAY.key && value.trim().isNotEmpty() && valueCheck.isEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Split forms get day, month and year filled separately", color = C.Mint, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                PButton("SAVE VALUE", modifier = Modifier.fillMaxWidth()) {
                    store.setFieldValue(f.id, value)
                    onBack()
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    PGhostButton("COPY VALUE", modifier = Modifier.weight(1f), fg = C.Mint) {
                        val act = editCtx.findActivity()
                        if (store.bioCopy && f.sensitive && hasBiometric(editCtx) && act != null && Build.VERSION.SDK_INT >= 28) {
                            showFingerprintPrompt(act, { store.copyField(f.id) }, { msg -> bioMsg = msg })
                        } else {
                            bioMsg = ""
                            store.copyField(f.id)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    PGhostButton(if (f.builtin) "CLEAR VALUE" else "DELETE FIELD", modifier = Modifier.weight(1f), fg = C.Danger) {
                        store.clearFieldValue(f.id)
                        onBack()
                    }
                }
                Spacer(Modifier.height(6.dp))
                SwitchRow("Mask this field", "Hides the value in lists and the redacted share card", f.sensitive) {
                    store.toggleSensitive(f.id)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    PGhostButton(if (f.pinned) "UNPIN FIELD" else "PIN TO TOP", modifier = Modifier.weight(1f), fg = C.Gold) {
                        store.togglePin(f.id)
                    }
                    Spacer(Modifier.width(8.dp))
                    PGhostButton("MOVE UP", modifier = Modifier.weight(1f), fg = C.Mint) {
                        store.moveField(f.id, -1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                PGhostButton("MOVE DOWN", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
                    store.moveField(f.id, 1)
                }
                Spacer(Modifier.height(8.dp))
                KField(note, { note = it }, "Note (optional)", "Field note", multiline = true)
                Spacer(Modifier.height(6.dp))
                PGhostButton("SAVE NOTE", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                    store.setFieldNote(f.id, note)
                }
                if (bioMsg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(bioMsg, color = C.Danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!f.builtin) {
                KCard(accent = C.Gold) {
                    SectionTitle("CUSTOM FIELD")
                    KField(label, { label = it }, "Field label", "Field label")
                    Spacer(Modifier.height(6.dp))
                    KField(matchWords, { matchWords = it }, "Match words", "Match words")
                    Text("Comma-separated words a form uses, e.g. passport, id number", color = C.Dim, fontSize = 10.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("GROUP", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        for ((i, g) in FIELD_GROUPS.withIndex()) {
                            PChip(g.uppercase(), group == g, C.byIdx(i)) { group = g }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("COLOUR", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        for (i in C.ColorNames.indices) {
                            PChip(C.ColorNames[i], colorIdx == i, C.byIdx(i)) { colorIdx = i }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PButton("UPDATE FIELD", modifier = Modifier.fillMaxWidth()) {
                        store.updateCustomField(f.id, label, group, matchWords, colorIdx)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            KCard {
                Text("USAGE", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text("Copied or autofilled ${f.useCount} time(s)", color = C.Text, fontSize = 12.sp)
                Text(
                    if (f.lastUsedAt != null) "Last used ${VaultUtil.fullDate(f.lastUsedAt!!)}" else "Not used yet",
                    color = C.Muted, fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
                Text("Value is encrypted on this phone (AES-256-GCM) and only leaves the vault when you copy it, share the redacted card, or approve an autofill.", color = C.Dim, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun AddFieldScreen(store: VaultStore, onBack: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var matchWords by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("Custom") }
    var colorIdx by remember { mutableStateOf(4) }
    var sensitive by remember { mutableStateOf(false) }
    val profile = store.activeProfile()
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader("ADD FIELD", onBack = onBack, right = (profile?.name ?: "").uppercase())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.Gold) {
                Text("[NEW DETAIL]", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                KField(label, { label = it }, "Field name", "New field label")
                Spacer(Modifier.height(8.dp))
                KField(value, { value = it }, "Value", "Field value")
                Spacer(Modifier.height(8.dp))
                KField(matchWords, { matchWords = it }, "Match words (optional)", "Match words")
                Text("Words this field's form label or hint contains, comma separated", color = C.Dim, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                Text("GROUP", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    for ((i, g) in FIELD_GROUPS.withIndex()) {
                        PChip(g.uppercase(), group == g, C.byIdx(i)) { group = g }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("COLOUR", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    for (i in C.ColorNames.indices) {
                        PChip(C.ColorNames[i], colorIdx == i, C.byIdx(i)) { colorIdx = i }
                    }
                }
                Spacer(Modifier.height(4.dp))
                SwitchRow("Mask this field", "Hides the value in lists and the share card", sensitive) { sensitive = it }
                Spacer(Modifier.height(8.dp))
                PButton("SAVE FIELD", modifier = Modifier.fillMaxWidth()) {
                    if (label.trim().isBlank()) {
                        store.lastMsg = "Type a field name first"
                    } else {
                        val p = store.activeProfile()
                        if (p != null) {
                            store.addCustomField(p.id, label, value, group, matchWords, sensitive, colorIdx)
                            onBack()
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Custom fields live in the active profile (${profile?.name ?: "-"}). Switch profile to add one somewhere else.", color = C.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun LearnReviewScreen(store: VaultStore, onBack: () -> Unit) {
    val rev = store.rev
    val profile = store.activeProfile()
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader("LEARNED FIELDS", onBack = onBack, right = "${store.candidates.size}")
        Text(
            "Things you typed or a form tried to save that are not in the vault yet. Save the ones that belong to ${profile?.name ?: "this profile"}, or ignore them. Nothing is saved without you.",
            color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp)
        )
        if (store.candidates.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultIcon(58)
                Spacer(Modifier.height(8.dp))
                Text("NOTHING LEARNED YET", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(
                    "When you type into a form, AutoFill can notice new details and offer them here. Turn the field learner on in Settings, and forms you submit through autofill are captured too.",
                    color = C.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                PButton("SAVE ALL", modifier = Modifier.weight(1f)) { store.acceptAllCandidates() }
                Spacer(Modifier.width(8.dp))
                PGhostButton("CLEAR LIST", modifier = Modifier.weight(1f), fg = C.Danger) { store.clearCandidates() }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(store.candidates.toList()) { c ->
                    KCard(accent = C.Gold) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            KindBadge("✎", 4, 30)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.label.uppercase(), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(c.value, color = C.Mint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${c.source}${if (c.pkg.isNotBlank()) " · " + store.appLabel(c.pkg) else ""} · ${VaultUtil.timeAgo(c.at)}", color = C.Dim, fontSize = 10.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth()) {
                            PButton("SAVE", modifier = Modifier.weight(1f)) { store.acceptCandidate(c.id) }
                            Spacer(Modifier.width(8.dp))
                            PGhostButton("IGNORE", modifier = Modifier.weight(1f)) { store.ignoreCandidate(c.id) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PallyShareScreen(store: VaultStore, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val rev = store.rev
    LaunchedEffect(Unit) { store.awardEgg("share_open") }
    val card = store.redactedCard()
    var imgPath by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        val titleMod = Modifier.combinedClickable(onClick = {}, onLongClick = { store.awardEgg("lp_share") })
        ScreenHeader("ASK PALLY", onBack = onBack, titleModifier = titleMod)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.Gold) {
                Text("[REDACTED SHARE CARD]", color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                Text("A safe copy of your active profile for asking Pally for help: every value is masked, so it shows what you keep without revealing the details.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(C.Bg2)
                        .border(1.dp, C.Border, RoundedCornerShape(3.dp)).padding(12.dp)
                ) {
                    Text(card, color = C.Text, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            PButton("COPY REDACTED CARD", modifier = Modifier.fillMaxWidth()) {
                store.copyText("AutoFill redacted", card)
                store.awardEgg("share_copy")
                store.lastMsg = "Redacted card copied"
            }
            Spacer(Modifier.height(8.dp))
            PGhostButton("SHARE CARD", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                try {
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, card)
                    }
                    store.awardEgg("share_share")
                    ctx.startActivity(Intent.createChooser(i, "Share redacted card"))
                } catch (_: Throwable) {
                    store.lastMsg = "Couldn't share"
                }
            }
            Spacer(Modifier.height(8.dp))
            PGhostButton("SHARE AS IMAGE (PNG)", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
                val pngPath = store.renderCardPng()
                if (pngPath == null) {
                    store.lastMsg = "Couldn't draw the card image"
                } else {
                    imgPath = pngPath
                    try {
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(pngPath))
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(i, "Share card image"))
                    } catch (_: Throwable) {
                        store.lastMsg = "Card image saved"
                    }
                }
            }
            if (imgPath.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Image saved: ${File(imgPath).name}", color = C.Mint, fontSize = 10.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text("The full values never leave the vault here. The active profile is ${store.activeProfile()?.name ?: "-"}; switch profile on the FIELDS tab to make another card.", color = C.Dim, fontSize = 10.sp)
        }
    }
}

@Composable
fun PasteDetailsScreen(store: VaultStore, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var raw by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val profile = store.activeProfile()
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        ScreenHeader("PASTE DETAILS", onBack = onBack, right = (profile?.name ?: "").uppercase())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            KCard(accent = C.Mint) {
                Text("[FORM BLOCK]", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                Text("Paste a block of Label: value lines (one per line) and AutoFill fills matching fields in ${profile?.name ?: "this profile"}. Unknown labels become custom fields. Fields already filled are left alone.", color = C.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                KField(raw, { raw = it; msg = "" }, "Paste details field", "Paste details field", multiline = true)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    PGhostButton("IMPORT FROM CLIPBOARD", modifier = Modifier.weight(1f), fg = C.Gold) {
                        try {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
                            if (text.isBlank()) {
                                msg = "Clipboard is empty"
                            } else {
                                raw = text.take(4000)
                                msg = "Pasted ${text.length} characters"
                            }
                        } catch (_: Throwable) {
                            msg = "Couldn't read the clipboard"
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PButton("IMPORT BLOCK", modifier = Modifier.fillMaxWidth()) {
                    msg = store.importBlock(raw)
                    if (msg.startsWith("Imported")) raw = ""
                }
                if (msg.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(msg, color = if (msg.startsWith("Imported")) C.Mint else C.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text("Example:\nEmail: you@example.com\nPhone: +20 100 000 0000\nPassport: A1234567", color = C.Dim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text("Imports into the active profile: ${profile?.name ?: "-"}. Switch profile on the FIELDS tab to fill another one.", color = C.Muted, fontSize = 11.sp)
        }
    }
}
