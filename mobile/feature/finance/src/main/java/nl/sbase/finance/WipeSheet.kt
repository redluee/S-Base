package nl.sbase.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics

private const val HOLD_MS = 2000

/** Live only: a wipe that waits in a queue could remove what was imported in the meantime. */
internal suspend fun wipe(core: Core, ledger: Ledger) {
    core.api.request("POST", "/finance/settings/reset", body("confirmation" to "DELETE_FINANCE"))
    refreshAll(core, ledger)
}

/** Type the word, then hold the button for two seconds. */
@Composable
internal fun WipeSheet(scene: Scene, onClose: () -> Unit) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val word = t("finance.settings.confirmWord")
    var text by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val progress = remember { Animatable(0f) }
    val isTyped = text.trim().equals(word, ignoreCase = true)
    val enabled = isTyped && !deleting && online

    SbSheet(onClose, title = t("finance.settings.wipe.title")) { close ->
        fun run() {
            deleting = true
            error = null
            haptics.confirm()
            core.scope.launch {
                try {
                    wipe(core, scene.hub.ledger)
                    notices.say(t("finance.settings.resetSuccess"))
                    close()
                    scene.go(FinanceTab.Overview)
                } catch (failure: ApiException) {
                    error = failure.userMessage()
                    progress.snapTo(0f)
                } finally {
                    deleting = false
                }
            }
        }
        Text(
            t(
                "finance.settings.wipe.intro", "accounts" to Money.count(scene.data.accounts.size), "balances" to Money.count(scene.data.observations.size),
                "subscriptions" to Money.count(scene.subscriptions?.entries?.size ?: 0),
            ) + " " + t("finance.settings.wipe.caption") + ".",
            style = Sb.type.text, color = Fin.soft,
        )
        SbField(
            text, { text = it }, t("finance.settings.wipe.confirmLabel", "word" to word), enabled = !deleting,
            keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        )
        if (!online) Hint(t("finance.settings.wipe.offline"))
        Box(
            Modifier.fillMaxWidth().height(58.dp).alpha(if (enabled || deleting) 1f else 0.45f).clip(CircleShape).background(Sb.colors.dangerSurface)
                .semantics {
                    role = Role.Button
                    if (!enabled) disabled()
                    onLongClick(t("finance.settings.wipe.title")) {
                        if (enabled) run()
                        enabled
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onPress = {
                        keyboard?.hide()
                        holding = true
                        haptics.lift()
                        val fill = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                            holding = false
                            run()
                        }
                        tryAwaitRelease()
                        holding = false
                        if (!deleting && fill.isActive) {
                            fill.cancel()
                            scope.launch { progress.animateTo(0f, spring()) }
                        }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(if (deleting) 1f else progress.value).fillMaxHeight().background(Sb.colors.danger.copy(alpha = 0.3f)))
            Text(
                when {
                    deleting -> t("finance.settings.wipe.deleting")
                    !isTyped -> t("finance.settings.wipe.typeFirst", "word" to word)
                    holding -> t("finance.settings.wipe.holding")
                    else -> t("finance.settings.wipe.hold")
                },
                style = Sb.type.label.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = Sb.colors.danger,
            )
        }
        Text(t("finance.settings.wipe.holdHelp"), Modifier.fillMaxWidth(), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
        error?.let { Hint(it, error = true) }
    }
}
