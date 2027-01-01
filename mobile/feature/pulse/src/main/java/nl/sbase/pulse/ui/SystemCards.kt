package nl.sbase.pulse.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PowerOff
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.ShieldOff
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.SystemUpdate
import nl.sbase.pulse.UPDATE_STEPS
import nl.sbase.pulse.waitingTime

/** When the machine switches itself off at night. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShutdownCard(now: Instant) {
    val api = rememberApi()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val online = rememberOnline()
    val state by rememberDoc(PulseDocs.shutdown)
    val schedule = state.data ?: return
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    fun save(block: suspend () -> Unit) {
        busy = true
        haptics.tick()
        actions.live({ busy = false }, block)
    }
    SbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Server Shutdown"), Modifier.weight(1f), style = Sb.type.title)
            when {
                !schedule.enabled -> Pill(t("Disabled"))
                schedule.isBlocked -> Pill(t("Blocked"), color = Sb.colors.warning)
                else -> Pill(t("Active"), color = Sb.colors.accent)
            }
        }
        Text(
            when {
                !schedule.enabled -> t("Automatic server shutdown is disabled")
                schedule.isBlocked -> t("Server shutdown is blocked for tonight")
                else -> t("pulse.shutdown.next", "time" to schedule.time, "wait" to waitingTime(schedule.minutesLeft(now)))
            },
            Modifier.padding(top = 2.dp, bottom = 6.dp), style = Sb.type.small, color = Sb.colors.muted,
        )
        SbSwitch(t("pulse.app.everyNight"), schedule.enabled, { save { api.schedule(it) } }, enabled = online && !busy)
        SbRow(
            t("Afsluitingstijd"), onClick = if (online && !busy) ({ picking = true }) else null,
            leading = { Icon(Lucide.Clock, null, Modifier.size(20.dp), tint = Sb.colors.muted) },
            trailing = { Text(schedule.time, style = Sb.type.number) },
        )
        if (schedule.enabled) SbButton(
            t(if (schedule.isBlocked) "Unblock Shutdown" else "Block Tonight"), { save { api.block(!schedule.isBlocked) } },
            Modifier.padding(top = 8.dp).fillMaxWidth(), ButtonKind.Outline, if (schedule.isBlocked) Lucide.ShieldOff else Lucide.ShieldAlert, online, busy,
        )
        Text(t("Minecraft player warnings and safe shutdown active"), Modifier.padding(top = 10.dp), style = Sb.type.small, color = Sb.colors.muted)
    }
    if (picking) {
        val (hour, minute) = schedule.time.split(":").map { it.toIntOrNull() ?: 0 }.let { it.first() to (it.getOrNull(1) ?: 0) }
        val clock = rememberTimePickerState(hour, minute, is24Hour = true)
        SbDialog(t("Afsluitingstijd"), t("app.save"), { picking = false }, content = { TimePicker(clock) }) {
            picking = false
            save { api.schedule("%02d:%02d".format(clock.hour, clock.minute)) }
        }
    }
}

private enum class Power(val refused: String, val waiting: String) {
    Reboot("pulse.rebootRefused", "pulse.app.rebooting"), Off("pulse.shutdownRefused", "Shutdown initiated")
}

/** Updating, restarting and switching off the machine. Every one of them is asked first. */
@Composable
internal fun SystemCard() {
    val core = LocalCore.current
    val api = rememberApi()
    val actions = rememberActions()
    val notices = LocalNotices.current
    val confirm = rememberConfirm()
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

    SbCard {
        Text(t("Systeemacties"), style = Sb.type.title)
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val free = online && !starting && requested == null
            SbButton(t(if (update.isRunning) "Bijwerken..." else "Systeem bijwerken"), {
                confirm(
                    t("Systeem bijwerken?"), t("Dit voert een systeemupdate (dnf) uit op de server. Dit kan enkele minuten duren."), t("Bijwerken starten"), danger = false,
                ) {
                    starting = true
                    actions.live({ starting = false }) { api.startUpdate() }
                }
            }, Modifier.fillMaxWidth(), ButtonKind.Default, Lucide.Download, free && !update.isRunning, update.isRunning)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(t("Herstarten"), {
                    confirm(
                        t("Server herstarten?"),
                        t("Alle Minecraft-servers worden gestopt en daarna wordt de hele server opnieuw opgestart. Deze pagina is tijdelijk niet bereikbaar."),
                        t("Nu herstarten"),
                    ) { power(Power.Reboot) }
                }, Modifier.weight(1f), ButtonKind.Outline, Lucide.RotateCw, free && !update.isRunning)
                SbButton(t("Nu afsluiten"), {
                    confirm(
                        t("Shut down server now?"),
                        t("This will immediately stop all Minecraft servers and power off the Fedora host. This cannot be undone."), t("Shutdown Now"),
                    ) { power(Power.Off) }
                }, Modifier.weight(1f), ButtonKind.Danger, Lucide.PowerOff, free && !update.isRunning)
            }
            if (update.isRunning) Text(t("pulse.updateRunning"), style = Sb.type.small, color = Sb.colors.muted)
            requested?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Sb.colors.warning, strokeWidth = 2.dp)
                    Text(t(it.waiting), style = Sb.type.small, color = Sb.colors.subtle)
                }
            }
            if (update.status != "idle") UpdateProgress(update)
        }
    }
}

@Composable
private fun UpdateProgress(update: SystemUpdate) {
    var log by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (update.isRunning) Steps(update)
        if (update.status == "success") Result(Lucide.Check, t(if (update.phase == "nothing") "Niets bij te werken" else "Bijgewerkt"), null)
        if (update.status == "failed") Result(Lucide.CircleAlert, t("Bijwerken mislukt"), update.error ?: t("Onbekende fout"))
        SbButton(t(if (log) "Log verbergen" else "Log tonen"), { log = !log }, kind = ButtonKind.Ghost, compact = true)
        AnimatedVisibility(log) {
            SelectionContainer(Modifier.heightIn(max = 260.dp)) {
                LazyColumn(reverseLayout = true) {
                    if (update.log.isEmpty()) item { Text(t("Nog geen uitvoer."), style = Sb.type.small, color = Sb.colors.muted) }
                    items(update.log.asReversed()) { Text(it, style = Sb.type.small.copy(fontFamily = FontFamily.Monospace), color = Sb.colors.subtle) }
                }
            }
        }
    }
}

@Composable
private fun Steps(update: SystemUpdate) {
    val current = UPDATE_STEPS.indexOfFirst { it.first == update.phase }
    if (current < 0) Text(t("Bezig met voorbereiden..."), style = Sb.type.small, color = Sb.colors.muted)
    UPDATE_STEPS.forEachIndexed { index, (_, label) ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                if (index < current) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                if (index == current) CircularProgressIndicator(Modifier.size(14.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
            }
            Text(t(label), style = if (index == current) Sb.type.label else Sb.type.small, color = if (index == current) Sb.colors.text else Sb.colors.muted)
        }
    }
    update.progress?.takeIf { it.total > 0 }?.let {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressBar(it.current.toFloat() / it.total, Modifier.weight(1f))
            Text("${it.current}/${it.total}", style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}

@Composable
private fun Result(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String?) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(icon, null, Modifier.size(20.dp), tint = if (detail == null) Sb.colors.accent else Sb.colors.danger)
    Column {
        Text(title, style = Sb.type.label)
        if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.muted)
    }
}
