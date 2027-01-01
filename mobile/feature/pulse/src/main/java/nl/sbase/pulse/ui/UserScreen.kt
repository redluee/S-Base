package nl.sbase.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.pulse.MODULE
import nl.sbase.pulse.ModuleInfo
import nl.sbase.pulse.PASSWORD_MIN
import nl.sbase.pulse.PulseChanges
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.PulseUser
import nl.sbase.pulse.USERNAME_MAX
import nl.sbase.pulse.emailProblem
import nl.sbase.pulse.lastSeen
import nl.sbase.pulse.toggled

private const val MONITOR = "minecraft:monitor"

/** One account: address, what it may open, and pausing it. */
@Composable
fun UserScreen(userId: Long) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val online = rememberOnline()
    val impersonate = rememberImpersonate()
    val self = LocalCore.current.session.credentials.collectAsStateWithLifecycle().value.account
    val isSelf = self?.id == userId
    val users by rememberDoc(PulseDocs.users)
    val modules by rememberDoc(PulseDocs.modules)
    val user = users.data?.firstOrNull { it.userId == userId }

    fun toggle(name: String) {
        if (user == null) return
        val change = PulseChanges.modules(user, user.modules.toggled(name))
        // Taking away this page from yourself cannot be undone from here; giving it away hands over everything.
        if (name == MODULE) confirm(
            t(if (MODULE in user.modules) "pulse.app.takeAdmin" else "pulse.app.giveAdmin", "name" to user.username), t("pulse.app.adminText"), t("pulse.app.change"),
        ) { actions.submit(change) }
        else {
            haptics.tick()
            actions.submit(change)
        }
    }

    SbScreen(user?.username.orEmpty()) { room ->
        Loaded(users, { actions.refresh(PulseDocs.users) }) {
            if (user == null) return@Loaded EmptyState(t("pulse.userNotFound"))
            Column(
                Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(room), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Initial(user, 56.dp)
                    Column(Modifier.weight(1f)) {
                        Text(t("Laatst online"), style = Sb.type.small, color = Sb.colors.muted)
                        Text(lastSeen(user.lastLoginAt, rememberNow()), style = Sb.type.text)
                    }
                    if (user.paused) Pill(t("Paused"), color = Sb.colors.warning)
                }
                EmailField(user) { actions.submit(PulseChanges.email(user, it)) }
                SectionTitle(t("Module Access"))
                SbCard { ModuleSwitches(user, modules.data.orEmpty(), ::toggle) }
                if (MONITOR in user.modules) ServerAccess(user)
                if (!isSelf) SbButton(t("Login as user"), { impersonate(user) }, Modifier.fillMaxWidth(), icon = Lucide.LogIn, enabled = online && !user.paused)
                SbButton(
                    t(if (user.paused) "Unpause Account" else "Pause Account"), { togglePause(user, isSelf, confirm) { actions.submit(it) } }, Modifier.fillMaxWidth(),
                    if (user.paused) ButtonKind.Default else ButtonKind.Danger, if (user.paused) Lucide.Play else Lucide.Pause,
                )
            }
        }
    }
}

@Composable
private fun EmailField(user: PulseUser, onSave: (String) -> Unit) {
    var text by rememberSaveable(user.email) { mutableStateOf(user.email.orEmpty()) }
    val changed = text.trim() != user.email.orEmpty()
    val problem = if (text.isBlank()) null else emailProblem(text)
    val save = { if (changed && problem == null) onSave(text) }
    SbField(
        text, { text = it.take(254) }, t("Email Address"), placeholder = t("Geen e-mailadres"), error = if (changed && problem != null) t(problem) else null,
        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
        trailing = if (changed) ({ SbIconButton(Lucide.Check, t("app.save"), save, tint = Sb.colors.accent, enabled = problem == null) }) else null,
    )
}

@Composable
private fun ModuleSwitches(user: PulseUser, modules: List<ModuleInfo>, onToggle: (String) -> Unit) {
    val rows = modules.ifEmpty { user.modules.map { ModuleInfo(moduleName = it) } }
    rows.sortedBy { (it.moduleAlias ?: it.moduleName).lowercase() }.forEachIndexed { index, module ->
        if (index > 0) HairLine()
        SbSwitch(module.moduleAlias ?: module.moduleName, module.moduleName in user.modules, { onToggle(module.moduleName) }, detail = module.description)
    }
}

/** Someone who may only watch sees the chosen servers, not all of them. */
@Composable
private fun ServerAccess(user: PulseUser) {
    val actions = rememberActions()
    val servers by rememberDoc(PulseDocs.gameServers)
    val count = user.mcServers.size
    SectionTitle(t("Minecraft Server Monitor-toegang"), action = {
        Text(t(if (count == 1) "pulse.serversSelectedOne" else "pulse.serversSelected", "count" to count), style = Sb.type.small, color = Sb.colors.muted)
    })
    SbCard {
        if (servers.data.isNullOrEmpty()) Text(t("Geen Minecraft servers gevonden."), style = Sb.type.text, color = Sb.colors.muted)
        for (server in servers.data.orEmpty()) SbSwitch(
            server.displayName, server.slug in user.mcServers, { actions.submit(PulseChanges.servers(user, user.mcServers.toggled(server.slug))) }, detail = server.slug,
        )
    }
}

/** Needs a connection: the password is sent at once and never kept on the phone. */
@Composable
internal fun NewUserSheet(onClose: () -> Unit, onCreated: (PulseUser) -> Unit) {
    val api = rememberApi()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val problems = listOf(
        if (username.isBlank()) "pulse.usernameRequired" else null, emailProblem(email), if (password.length < PASSWORD_MIN) "pulse.passwordTooShort" else null,
    )
    fun create() {
        tried = true
        if (busy || problems.any { it != null }) return
        busy = true
        actions.live({ busy = false }) {
            val user = api.createUser(username, email, password)
            haptics.confirm()
            onClose()
            onCreated(user)
        }
    }
    SbSheet(onClose, title = t("Create user"), unsaved = username.isNotEmpty() || email.isNotEmpty() || password.isNotEmpty()) {
        Text(
            t("No invitation email is sent. Add this email to Cloudflare Zero Trust and assign module access after creation."), style = Sb.type.small, color = Sb.colors.muted,
        )
        SbField(
            username, { username = it.take(USERNAME_MAX) }, t("Username"), error = problems[0]?.takeIf { tried }?.let { t(it) },
            keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        SbField(
            email, { email = it.take(254) }, t("Email Address"), error = problems[1]?.takeIf { tried }?.let { t(it) },
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        SbField(
            password, { password = it }, t("Initial password"), error = problems[2]?.takeIf { tried }?.let { t(it) }, hint = t("pulse.app.passwordHint"),
            visual = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            actions = KeyboardActions { create() },
            trailing = { SbIconButton(if (visible) Lucide.EyeOff else Lucide.Eye, t(if (visible) "pulse.app.hide" else "pulse.app.show"), { visible = !visible }, iconSize = 20.dp) },
        )
        SbButton(t("Create user"), ::create, Modifier.fillMaxWidth(), ButtonKind.Primary, busy = busy)
    }
}
