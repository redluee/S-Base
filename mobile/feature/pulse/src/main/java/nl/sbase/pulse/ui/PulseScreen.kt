package nl.sbase.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.UserPlus
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Confirm
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LastKnown
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.pulse.Glance
import nl.sbase.pulse.PulseApi
import nl.sbase.pulse.PulseChanges
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.PulseUser
import nl.sbase.pulse.Stats
import nl.sbase.pulse.found
import nl.sbase.pulse.lastSeen
import nl.sbase.pulse.uptime

@Composable
internal fun rememberApi(): PulseApi = LocalCore.current.let { core -> remember(core) { PulseApi(core) } }

/** The time, for "3 minuten geleden". */
@Composable
internal fun rememberNow(): Instant {
    val now by produceState(Instant.now()) {
        while (true) {
            delay(30_000)
            value = Instant.now()
        }
    }
    return now
}

@Composable
fun PulseScreen() {
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    val online = rememberOnline()
    val confirm = rememberConfirm()
    val now = rememberNow()
    val self = LocalCore.current.session.credentials.collectAsStateWithLifecycle().value.account
    val glance by rememberDoc(PulseDocs.glance)
    val stats by rememberDoc(PulseDocs.stats)
    val users by rememberDoc(PulseDocs.users)
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    Poll(5_000, PulseDocs.glance)

    SbScreen("Pulse", large = true, fab = if (online) ({ SbFab(Lucide.UserPlus, t("Add user"), { adding = true }) }) else null) { room ->
        PullRefresh(users.refreshing, {
            actions.refresh(PulseDocs.users, PulseDocs.glance, PulseDocs.stats, PulseDocs.shutdown, PulseDocs.update, PulseDocs.modules)
        }) {
            LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item("machine") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ImpersonationBar()
                        LastKnown(glance, t("pulse.app.needsConnection"))
                        MachineCard(glance.data, stats.data)
                    }
                }
                item("shutdown") { ShutdownCard(now) }
                item("actions") { SystemCard() }
                item("users") {
                    SectionTitle(
                        t("Gebruikers") + (users.data?.let { " (${it.size})" }.orEmpty()), Modifier.padding(top = 10.dp),
                    )
                    SearchField(query, { query = it }, t("Search users..."), Modifier.padding(top = 8.dp))
                }
                item("state") {
                    Loaded(users, { actions.refresh(PulseDocs.users) }) { if (it.found(query).isEmpty()) EmptyState(t("No users found.")) }
                }
                items(users.data.orEmpty().found(query), { it.userId }, { "user" }) { user ->
                    UserRow(user, now, user.userId == self?.id, confirm, Modifier.animateItem()) { navigate("/pulse/users/${user.userId}") }
                }
            }
        }
    }
    if (adding) NewUserSheet({ adding = false }) { navigate("/pulse/users/${it.userId}") }
}

@Composable
private fun MachineCard(glance: Glance?, stats: Stats?) = SbCard {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Meter(t("pulse.app.memory"), glance?.memoryPercent, Modifier.weight(1f))
        Meter(t("pulse.app.load"), glance?.loadPercent, Modifier.weight(1f))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Text(glance?.let { uptime(it.uptimeSeconds) } ?: "–", style = Sb.type.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Text(t("pulse.app.uptime"), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Count(t("pulse.app.total"), stats?.totalUsers, Modifier.weight(1f))
        Count(t("Active"), stats?.activeUsers, Modifier.weight(1f))
        Count(t("Paused"), stats?.pausedUsers, Modifier.weight(1f))
        Count(t("pulse.app.permissions"), stats?.totalPermissions, Modifier.weight(1f))
    }
}

@Composable
private fun Meter(label: String, percent: Int?, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    val color = when {
        percent == null || percent < 75 -> Sb.colors.accent
        percent < 90 -> Sb.colors.warning
        else -> Sb.colors.danger
    }
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        ProgressRing((percent ?: 0) / 100f, Modifier.size(64.dp), color, 5.dp)
        Text(percent?.let { "$it%" } ?: "–", style = Sb.type.label)
    }
    Text(label, Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
}

@Composable
private fun Count(label: String, value: Int?, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value?.toString() ?: "–", style = Sb.type.number)
    Text(label, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
}

@Composable
private fun UserRow(user: PulseUser, now: Instant, isSelf: Boolean, confirm: Confirm, modifier: Modifier, onOpen: () -> Unit) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val online = rememberOnline()
    val impersonate = rememberImpersonate()
    SwipeRow(
        modifier,
        toRight = SwipeAction(Lucide.LogIn, Sb.colors.accent, t("Login as user"), leaves = false) { impersonate(user) }.takeIf { online && !isSelf && !user.paused },
        toLeft = SwipeAction(if (user.paused) Lucide.Play else Lucide.Pause, Sb.colors.warning, t(if (user.paused) "Unpause Account" else "Pause Account"), leaves = false) {
            haptics.confirm()
            togglePause(user, isSelf, confirm) { actions.submit(it) }
        },
    ) {
        SbCard(onClick = onOpen, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            SbRow(
                user.username, detail = "${t("Laatst online")}: ${lastSeen(user.lastLoginAt, now)}",
                leading = { Initial(user) },
                trailing = {
                    if (isSelf) Pill(t("pulse.app.you"))
                    if (user.paused) Pill(t("Paused"), color = Sb.colors.warning)
                    Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.subtle)
                },
            )
        }
    }
}

/** Pausing ends every session of the user, so that is asked first. */
internal fun togglePause(user: PulseUser, isSelf: Boolean, confirm: Confirm, submit: (nl.sbase.core.store.Change) -> Unit) {
    if (user.paused) submit(PulseChanges.paused(user, false))
    else confirm(t("pulse.app.pauseTitle", "name" to user.username), t(if (isSelf) "pulse.app.pauseSelf" else "pulse.app.pauseText"), t("Pause Account")) {
        submit(PulseChanges.paused(user, true))
    }
}

@Composable
internal fun Initial(user: PulseUser, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val colors = listOf(0xFF7DD3FC, 0xFFFDBA74, 0xFFA5B4FC, 0xFF86EFAC, 0xFFF9A8D4, 0xFFFDE047)
    val color = if (user.paused) Sb.colors.muted else Color(colors[Math.floorMod(user.username.hashCode(), colors.size)])
    Box(
        Modifier.size(size).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center,
    ) { Text(user.username.take(1).uppercase(), style = Sb.type.title, color = color) }
}

/** Asks, and then moves the app to the account of another user. */
@Composable
internal fun rememberImpersonate(): (PulseUser) -> Unit {
    val api = rememberApi()
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    val confirm = rememberConfirm()
    return { user ->
        confirm(t("pulse.app.impersonateTitle", "name" to user.username), t("pulse.app.impersonateText"), t("Login as user"), danger = false) {
            actions.live {
                api.impersonate(user.userId)
                navigate("/dashboard")
            }
        }
    }
}

/**
 * Tells that an admin is working as someone else, with the way back. Shows nothing otherwise, so it can stand on any
 * page: the other user often cannot open Pulse.
 */
@Composable
fun ImpersonationBar(modifier: Modifier = Modifier) {
    val account = LocalCore.current.session.credentials.collectAsStateWithLifecycle().value.account ?: return
    if (!account.isImpersonated) return
    val api = rememberApi()
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var busy by remember { mutableStateOf(false) }
    SbCard(modifier) {
        Text(
            t("You are currently logged in as {username} (impersonated by {admin})", "username" to account.username, "admin" to account.impersonatedBy.orEmpty()),
            style = Sb.type.text, color = Sb.colors.warning,
        )
        SbButton(t("Stop impersonation"), {
            busy = true
            actions.live({ busy = false }) {
                api.stopImpersonating()
                navigate("/pulse")
            }
        }, Modifier.padding(top = 10.dp).fillMaxWidth(), ButtonKind.Default, Lucide.LogOut, rememberOnline(), busy)
    }
}
