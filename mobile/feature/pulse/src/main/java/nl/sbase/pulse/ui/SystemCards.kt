package nl.sbase.pulse.ui

import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Moon
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.PowerOff
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.ShieldAlert
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.Shutdown
import nl.sbase.pulse.SystemUpdate
import nl.sbase.pulse.waitingTime

/** When the machine switches itself off at night. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShutdownCard(now: Instant, modifier: Modifier = Modifier) {
    val api = rememberApi()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val online = rememberOnline()
    val state by rememberDoc(PulseDocs.shutdown)
    val schedule = state.data ?: return
    val notices = LocalNotices.current
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    fun save(done: String, block: suspend () -> Unit) {
        busy = true
        haptics.tick()
        actions.live({ busy = false }) {
            block()
            notices.say(t(done))
        }
    }
    SbCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Lucide.Moon, null, Modifier.padding(top = 2.dp).size(20.dp), tint = Sb.colors.muted)
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(t("Server Shutdown"), Modifier.semantics { heading() }, style = Sb.type.title)
                    Text(
                        when {
                            !schedule.enabled -> t("Automatic server shutdown is disabled")
                            schedule.isBlocked -> t("Server shutdown is blocked for tonight")
                            else -> t("pulse.shutdown.next", "time" to schedule.time, "wait" to waitingTime(schedule.minutesLeft(now)))
                        },
                        style = Sb.type.text, color = Sb.colors.muted,
                    )
                }
                ShutdownBadge(schedule)
            }
            Row(
                Modifier.graphicsLayer { alpha = if (online && !busy) 1f else 0.5f }.tap(enabled = online && !busy, label = t("Afsluitingstijd"), shape = Small) { picking = true }
                    .background(Sb.colors.inset).border(1.dp, Sb.colors.field, Small).height(44.dp).padding(horizontal = 12.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.Clock, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                Text(schedule.time, Modifier.semantics { contentDescription = "${t("Afsluitingstijd")}: ${schedule.time}" }, style = Sb.type.text.copy(fontFamily = Fonts.mono, fontSize = 16.sp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (schedule.enabled) SbButton(
                    t(if (schedule.isBlocked) "Unblock Shutdown" else "Block Tonight"),
                    { save(if (schedule.isBlocked) "Shutdown unblocked" else "Shutdown blocked for tonight") { api.block(!schedule.isBlocked) } },
                    kind = ButtonKind.Outline, icon = if (schedule.isBlocked) Lucide.LockOpen else Lucide.ShieldAlert, enabled = online && !busy,
                )
                SbButton(
                    t(if (schedule.enabled) "Uitschakelen" else "Inschakelen"), { save("Shutdown schedule updated") { api.schedule(!schedule.enabled) } },
                    kind = ButtonKind.Outline, icon = Lucide.Power, enabled = online && !busy,
                )
            }
            Text(t("Minecraft player warnings and safe shutdown active"), style = Sb.type.text.copy(fontSize = 12.8.sp), color = Sb.colors.muted)
        }
    }
    if (picking) {
        val (hour, minute) = schedule.time.split(":").map { it.toIntOrNull() ?: 0 }.let { it.first() to (it.getOrNull(1) ?: 0) }
        val clock = rememberTimePickerState(hour, minute, is24Hour = true)
        SbDialog(t("Afsluitingstijd"), t("app.save"), { picking = false }, content = { TimePicker(clock) }) {
            picking = false
            save("Shutdown schedule updated") { api.schedule("%02d:%02d".format(clock.hour, clock.minute)) }
        }
    }
}

@Composable
private fun ShutdownBadge(schedule: Shutdown) {
    val isActive = schedule.enabled && !schedule.isBlocked
    val style = Sb.type.small.copy(fontWeight = FontWeight.Medium)
    Row(
        (if (isActive) Modifier.background(Sb.colors.positive.copy(alpha = 0.15f), CircleShape) else Modifier.border(1.dp, Border, CircleShape))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        if (isActive) Box(Modifier.size(6.dp).background(Sb.colors.positive, CircleShape))
        else if (schedule.enabled) Icon(Lucide.ShieldAlert, null, Modifier.size(12.dp), tint = Sb.colors.text)
        Text(
            t(if (isActive) "Active" else if (schedule.enabled) "Blocked" else "Disabled"), style = style,
            color = if (isActive) Sb.colors.positive else if (schedule.enabled) Sb.colors.text else Sb.colors.muted,
        )
    }
}

private enum class Power(val refused: String, val waiting: String) {
    Reboot("pulse.rebootRefused", "pulse.app.rebooting"), Off("pulse.shutdownRefused", "Shutdown initiated")
}

/** Updating, restarting and switching off the machine. Every one of them is asked first. */
@Composable
internal fun SystemCard(modifier: Modifier = Modifier) {
    val core = LocalCore.current
    val api = rememberApi()
    val actions = rememberActions()
    val notices = LocalNotices.current
    var question by remember { mutableStateOf<Question?>(null) }
    val online = rememberOnline()
    val state by rememberDoc(PulseDocs.update)
    val update = state.data ?: SystemUpdate()
    var starting by remember { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf<Power?>(null) }
    if (update.isRunning) Poll(1_500, PulseDocs.update)

    // The machine acts after it answered: only later it can tell that it refused, or that it is back.
    LaunchedEffect(requested) {
        val power = requested ?: return@LaunchedEffect
        while (true) {
            delay(2_000)
            if (core.store.refresh(PulseDocs.shutdown) != null) continue
            val request = core.store.peek(PulseDocs.shutdown)?.powerRequest
            if (request != null && !request.failed) continue
            if (request != null) notices.error(t(power.refused)) else notices.say(t("pulse.app.isBack"))
            requested = null
            break
        }
    }

    fun power(power: Power) {
        starting = true
        actions.live({ starting = false }) {
            try {
                if (power == Power.Reboot) api.reboot() else api.shutDownNow()
                requested = power
            } catch (error: ApiException) {
                // The connection can break because the machine goes down; then asking further tells how it went.
                if (error.isOffline && online) requested = power else throw error
            }
        }
    }

    fun ask(title: String, text: String, button: String, icon: ImageVector, danger: Boolean = true, action: () -> Unit) {
        question = Question(t(title), t(text), t(button), icon, danger, action)
    }

    SbCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val free = online && !starting && requested == null
            Text(t("Systeemacties"), Modifier.semantics { heading() }, style = Sb.type.title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(t(if (update.isRunning) "Bijwerken..." else "Systeem bijwerken"), {
                    ask(
                        "Systeem bijwerken?", "Dit voert een systeemupdate (dnf) uit op de server. Dit kan enkele minuten duren.", "Bijwerken starten", Lucide.Download,
                        danger = false,
                    ) {
                        starting = true
                        actions.live({ starting = false }) { api.startUpdate() }
                    }
                }, kind = ButtonKind.Outline, icon = Lucide.Download, enabled = free && !update.isRunning)
                SbButton(t("Herstarten"), {
                    ask(
                        "Server herstarten?",
                        "Alle Minecraft-servers worden gestopt en daarna wordt de hele server opnieuw opgestart. Deze pagina is tijdelijk niet bereikbaar.",
                        "Nu herstarten", Lucide.RotateCw,
                    ) { power(Power.Reboot) }
                }, kind = ButtonKind.Outline, icon = Lucide.RotateCw, enabled = free && !update.isRunning)
                RedButton(t("Nu afsluiten"), Lucide.PowerOff, {
                    ask(
                        "Shut down server now?", "This will immediately stop all Minecraft servers and power off the Fedora host. This cannot be undone.",
                        "Shutdown Now", Lucide.PowerOff,
                    ) { power(Power.Off) }
                }, enabled = free && !update.isRunning)
            }
            requested?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Turning(Modifier.padding(top = 2.dp))
                    Text(t(it.waiting), style = Sb.type.text)
                }
            }
            if (update.status != "idle") UpdateProgress(update)
        }
    }
    question?.let { Asking(it) { question = null } }
}

/** `animate-spin`. */
@Composable
private fun Turning(modifier: Modifier) {
    val turn = if (Sb.reducedMotion) null else rememberInfiniteTransition(label = "spin")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "spin")
    Icon(Lucide.RotateCw, null, modifier.size(16.dp).graphicsLayer { rotationZ = turn?.value ?: 0f }, tint = Sb.colors.muted)
}
