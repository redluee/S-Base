package nl.sbase.pulse.ui

import nl.sbase.core.ui.Tw
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.Pen
import nl.sbase.core.ui.icons.Sparkles
import com.composables.icons.lucide.X
import java.time.Instant
import nl.sbase.core.net.Account
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.pulse.MODULE
import nl.sbase.pulse.ModuleInfo
import nl.sbase.pulse.PulseChanges
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.PulseUser
import nl.sbase.pulse.emailProblem
import nl.sbase.pulse.lastSeen
import nl.sbase.pulse.toggled

private const val MONITOR = "minecraft:monitor"

/** One account: `user-row.tsx`. Opens in place, with the address, what it may open, and pausing it. */
@Composable
internal fun UserRow(user: PulseUser, now: Instant, isSelf: Boolean, isOpen: Boolean, modules: List<ModuleInfo>, onToggle: () -> Unit) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val notices = LocalNotices.current
    val impersonate = rememberImpersonate()
    val online = rememberOnline()
    fun pause() {
        haptics.confirm()
        togglePause(user, isSelf, confirm) {
            actions.submit(it)
            notices.say(t(if (user.paused) "Account geactiveerd" else "Account gepauzeerd"))
        }
    }
    Column {
        SwipeRow(
            toRight = SwipeAction(Lucide.LogIn, Sb.colors.accent, t("Login as user"), leaves = false) { impersonate(user) }.takeIf { online && !isSelf && !user.paused },
            toLeft = SwipeAction(if (user.paused) Lucide.LockOpen else Lucide.Lock, Sb.colors.warning, t(if (user.paused) "Unpause Account" else "Pause Account"), leaves = false, run = ::pause),
            radius = 0.dp,
        ) {
            val turn by animateFloatAsState(if (isOpen) 180f else 0f, tween(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut), label = "chevron")
            Row(
                Modifier.fillMaxWidth().background(Sb.colors.surface).tap(shape = RectangleShape, scale = 1f, onTap = onToggle)
                    .semantics { stateDescription = t(if (isOpen) "pulse.app.open" else "pulse.app.closed") }
                    .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            user.username, Modifier.weight(1f, false), style = Sb.type.title.copy(fontWeight = FontWeight.Medium),
                            color = if (user.paused) Sb.colors.muted else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (user.paused) Row(
                            Modifier.border(1.dp, Border, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                        ) {
                            Icon(Lucide.Lock, null, Modifier.size(12.dp), tint = Sb.colors.muted)
                            Text(t("Paused"), style = Sb.type.small, color = Sb.colors.muted)
                        }
                    }
                    val seen = lastSeen(user.lastLoginAt, now)
                    Text(seen, Modifier.semantics { contentDescription = "${t("Laatst online")}: $seen" }, style = Sb.type.text.copy(fontSize = 12.8.sp), color = Sb.colors.muted)
                }
                Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
            }
        }
        if (isOpen) Column(Modifier.background(if (Sb.colors.isLight) Sb.colors.inset else Color.Black.copy(alpha = 0.3f))) {
            Line()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp), Arrangement.spacedBy(24.dp)) {
                Address(user) {
                    actions.submit(PulseChanges.email(user, it))
                    notices.say(t("E-mailadres bijgewerkt"))
                }
                ModuleAccess(user, modules)
                if (MONITOR in user.modules) ServerAccess(user)
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Line()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isSelf) SbButton(t("Login as user"), { impersonate(user) }, kind = ButtonKind.Outline, icon = Lucide.LogIn, enabled = online && !user.paused)
                        if (user.paused) SbButton(t("Unpause Account"), ::pause, kind = ButtonKind.Outline, icon = Lucide.LockOpen)
                        else RedButton(t("Pause Account"), Lucide.Lock, ::pause)
                    }
                }
            }
        }
    }
}

@Composable
private fun Part(icon: ImageVector, title: String, detail: String? = null, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Row(Modifier.semantics(true) { heading() }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.muted)
            Text(title, style = caption, color = Sb.colors.muted)
        }
        if (detail != null) Text(detail, style = Sb.type.small.copy(fontFamily = Fonts.mono), color = Sb.colors.muted)
    }
    content()
}

@Composable
private fun Address(user: PulseUser, onSave: (String) -> Unit) = Part(Lucide.Mail, t("Email Address")) {
    var typing by rememberSaveable { mutableStateOf(false) }
    if (typing) {
        var text by rememberSaveable { mutableStateOf(user.email.orEmpty()) }
        var tried by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        val problem = if (text.isBlank()) null else emailProblem(text)
        val save = {
            tried = true
            if (problem == null) {
                typing = false
                if (text.trim() != user.email.orEmpty()) onSave(text)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SbField(
                text, { text = it.take(254) }, t("Email Address"), Modifier.widthIn(max = 320.dp).focusRequester(focus), placeholder = t("Email Address"),
                error = if (tried && problem != null) t(problem) else null, showLabel = false,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
            )
            Box(
                Modifier.size(48.dp, 44.dp).tap(shape = Small, onTap = save).background(Sb.colors.accent).semantics { contentDescription = t("Opslaan") }, Alignment.Center,
            ) { Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.onAccent) }
            Box(
                Modifier.size(48.dp, 44.dp).tap(shape = Small) { typing = false }.semantics { contentDescription = t("Sluiten") }, Alignment.Center,
            ) { Icon(Lucide.X, null, Modifier.size(16.dp), tint = Sb.colors.muted) }
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (user.email != null) Text(user.email, Modifier.weight(1f, false), style = Sb.type.text)
        else Text(t("Geen e-mailadres"), Modifier.weight(1f, false), style = Sb.type.text.copy(fontStyle = FontStyle.Italic), color = Sb.colors.muted)
        Box(
            Modifier.size(44.dp).tap(shape = Small) { typing = true }.semantics { contentDescription = t("Email bewerken") }, Alignment.Center,
        ) { Icon(Lucide.Pen, null, Modifier.size(16.dp), tint = Sb.colors.muted) }
    }
}

@Composable
private fun ModuleAccess(user: PulseUser, modules: List<ModuleInfo>) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val notices = LocalNotices.current
    fun toggle(name: String) {
        val save = {
            actions.submit(PulseChanges.modules(user, user.modules.toggled(name)))
            notices.say(t("Module toegang bijgewerkt"))
        }
        // Taking away this page from yourself cannot be undone from here; giving it away hands over everything.
        if (name == MODULE) confirm(
            t(if (MODULE in user.modules) "pulse.app.takeAdmin" else "pulse.app.giveAdmin", "name" to user.username), t("pulse.app.adminText"), t("pulse.app.change"),
        ) { save() }
        else save()
    }
    Part(Lucide.Sparkles, t("Module Access")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (module in modules.ifEmpty { user.modules.map { ModuleInfo(moduleName = it) } }) {
                Access(module.moduleAlias ?: module.moduleName, module.moduleName in user.modules) { toggle(module.moduleName) }
            }
        }
    }
}

/** Someone who may only watch sees the chosen servers, not all of them. */
@Composable
private fun ServerAccess(user: PulseUser) {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val servers by rememberDoc(PulseDocs.gameServers)
    val count = user.mcServers.size
    Part(Lucide.Gamepad2, t("Minecraft Server Monitor-toegang"), t(if (count == 1) "pulse.serversSelectedOne" else "pulse.serversSelected", "count" to count)) {
        if (servers.data.isNullOrEmpty()) Text(t("Geen Minecraft servers gevonden."), style = Sb.type.text.copy(fontStyle = FontStyle.Italic), color = Sb.colors.muted)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (server in servers.data.orEmpty()) Access(server.displayName, server.slug in user.mcServers, "(${server.slug})") {
                actions.submit(PulseChanges.servers(user, user.mcServers.toggled(server.slug)))
                notices.say(t("Server toegang bijgewerkt"))
            }
        }
    }
}

/** A checkbox in a button. */
@Composable
private fun Access(text: String, isOn: Boolean, detail: String? = null, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    val spec = tween<Color>(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut)
    val accent = Sb.colors.accent
    val edge by animateColorAsState(if (isOn) accent.copy(alpha = 0.5f) else Border, spec, label = "edge")
    val fill by animateColorAsState(accent.copy(alpha = if (isOn) 0.1f else 0f), spec, label = "fill")
    val ink by animateColorAsState(if (isOn) Sb.colors.text else Sb.colors.muted, spec, label = "ink")
    Row(
        Modifier.tap(role = Role.Checkbox, shape = Small) {
            haptics.tick()
            onToggle()
        }.semantics { toggleableState = ToggleableState(isOn) }.background(fill).border(1.dp, edge, Small).heightIn(min = 44.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        val box = RoundedCornerShape(4.dp)
        Box(
            Modifier.size(16.dp).then(if (isOn) Modifier.background(accent, box) else Modifier.border(1.dp, Tw.white.copy(alpha = 0.25f), box)), Alignment.Center,
        ) { if (isOn) Icon(Lucide.Check, null, Modifier.size(12.dp), tint = Sb.colors.onAccent) }
        Text(text, style = Sb.type.text, color = ink)
        if (detail != null) Text(detail, style = Sb.type.small.copy(fontFamily = Fonts.mono), color = ink.copy(alpha = ink.alpha * 0.6f))
    }
}
