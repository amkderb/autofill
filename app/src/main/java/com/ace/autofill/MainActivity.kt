package com.ace.autofill

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

sealed interface Route {
    data class FieldEdit(val id: String) : Route
    data object AddField : Route
    data object LearnReview : Route
    data object Backup : Route
    data object ChangePin : Route
    data object EggsLog : Route
    data object PallyShare : Route
    data object AppRules : Route
    data object PasteDetails : Route
}

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableStateOf(0)
    private lateinit var store: VaultStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        store = VaultStore.get(applicationContext)
        setContent { Root(store, resumeTick) }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
        store.checkDateEggs()
    }

    override fun onStop() {
        super.onStop()
        if (store.hasVault && store.lockOnLeave) store.lock()
    }
}

@Composable
fun Root(store: VaultStore, resumeTick: Int) {
    var splash by remember { mutableStateOf(true) }
    // Stay in setup until it finishes: createVault() flips hasVault/unlocked at once, and
    // without this the recovery-code stage was swapped out before the user could see it.
    var inSetup by remember { mutableStateOf(!store.hasVault) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        when {
            inSetup || !store.hasVault -> SetupFlow(store) {
                inSetup = false
                store.lastMsg = "[SYSTEM] Vault created"
            }
            !store.unlocked -> LockScreen(store)
            else -> Shell(store, resumeTick)
        }
    }
    AnimatedVisibility(
        visible = splash,
        exit = fadeOut(tween(340))
    ) {
        SplashOverlay { splash = false }
    }
}

@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val store = runCatching { VaultStore.get(LocalContext.current) }.getOrNull()
    val scale = remember { androidx.compose.animation.core.Animatable(0.72f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(280))
        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f))
        delay(620)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(C.Bg)
            .clickable {
                if (store != null) {
                    val n = store.incCounter("splash_tap")
                    if (n >= 5) store.awardEgg("splash_tap_5")
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultIcon(120, glow = true)
            Spacer(Modifier.height(14.dp))
            Text("AUTOFILL", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = 3.sp)
            Spacer(Modifier.height(4.dp))
            Text("[ SYSTEM READY… ]", color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(10.dp))
            Text("ARISE.", color = C.Mint.copy(alpha = 0.5f), fontSize = 10.sp, letterSpacing = 4.sp)
        }
    }
}

@Composable
fun Shell(store: VaultStore, resumeTick: Int) {
    var tab by remember { mutableStateOf(0) }
    var stack by remember { mutableStateOf(listOf<Route>()) }
    val visitedTabs = remember { mutableSetOf<Int>() }
    var eggVisible by remember { mutableStateOf(false) }
    val current = stack.lastOrNull()

    fun push(r: Route) { stack = stack + r }
    fun pop() {
        if (stack.isNotEmpty()) {
            stack = stack.dropLast(1)
            val n = store.incCounter("back")
            if (n >= 5) store.awardEgg("back_5")
        }
    }

    BackHandler(enabled = stack.isNotEmpty()) { pop() }

    LaunchedEffect(tab) {
        visitedTabs.add(tab)
        if (visitedTabs.size >= 4) store.awardEgg("tabs_all")
    }

    LaunchedEffect(store.lastMsg) {
        val m = store.lastMsg
        if (m.isNotEmpty()) {
            delay(4200)
            if (store.lastMsg == m) store.lastMsg = ""
        }
    }

    LaunchedEffect(store.eggFxTick) {
        if (store.eggFxTick > 0) {
            eggVisible = true
            delay(4500)
            eggVisible = false
        }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (current == null) {
                    when (tab) {
                        0 -> FieldsScreen(store, onOpen = { push(Route.FieldEdit(it)) }, onAdd = { push(Route.AddField) }, onLearn = { push(Route.LearnReview) }, onPaste = { push(Route.PasteDetails) }, onShare = { push(Route.PallyShare) }, onBackup = { push(Route.Backup) })
                        1 -> ProfilesScreen(store)
                        2 -> ActivityScreen(store)
                        else -> SettingsScreen(store, onNav = { push(it) })
                    }
                } else {
                    when (current) {
                        is Route.FieldEdit -> FieldEditScreen(store, current.id, onBack = { pop() })
                        is Route.AddField -> AddFieldScreen(store, onBack = { pop() })
                        is Route.LearnReview -> LearnReviewScreen(store, onBack = { pop() })
                        is Route.Backup -> BackupScreen(store, onBack = { pop() })
                        is Route.ChangePin -> ChangePinScreen(store, onBack = { pop() })
                        is Route.EggsLog -> EggsLogScreen(store, onBack = { pop() })
                        is Route.PallyShare -> PallyShareScreen(store, onBack = { pop() })
                        is Route.AppRules -> AppRulesScreen(store, onBack = { pop() })
                        is Route.PasteDetails -> PasteDetailsScreen(store, onBack = { pop() })
                        else -> {}
                    }
                }
            }
            if (stack.isEmpty()) BottomNav(tab) { tab = it }
        }

        // toast banner
        AnimatedVisibility(
            visible = store.lastMsg.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = 86.dp),
            enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { it / 2 }
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(4.dp)).background(C.Card2)
                    .border(1.dp, C.Mint, RoundedCornerShape(4.dp)).padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(store.lastMsg, color = C.Mint, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }

        // egg found overlay
        AnimatedVisibility(
            visible = eggVisible,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(tween(180)) + scaleIn(tween(260), initialScale = 0.7f),
            exit = fadeOut(tween(280))
        ) {
            Box(
                Modifier.padding(24.dp).clip(RoundedCornerShape(4.dp)).background(C.Card)
                    .border(1.5.dp, C.Gold, RoundedCornerShape(4.dp)).padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("\uD83E\uDD5A EGG FOUND", color = C.Gold, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.2.sp)
                    Spacer(Modifier.padding(2.dp))
                    Text(store.eggFxTitle, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.padding(2.dp))
                    Text(store.eggFxSub, color = C.Mint, fontSize = 12.sp, textAlign = TextAlign.Center)
                    Text("${store.eggsFound.size}/${Eggs.total()} eggs found", color = C.Muted, fontSize = 10.sp)
                }
            }
        }

        ConfettiOverlay(store.confettiTick)
    }
}
