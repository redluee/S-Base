package nl.sbase.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CloudDownload
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import nl.sbase.core.ui.icons.Settings
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.User
import java.time.Instant
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Credentials
import nl.sbase.core.net.Gate
import nl.sbase.core.store.Pending
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm

/** What still has to reach the server, and what it refused. */
@Composable
fun SyncScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val confirm = rememberConfirm()
    val pending by core.store.pending.collectAsStateWithLifecycle()
    val gate by core.session.gate.collectAsStateWithLifecycle()
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val sending by core.sync.isSending.collectAsStateWithLifecycle()
    val (refused, waiting) = pending.partition { it.isRefused }
    SbScreen(t("shell.sync")) { room ->
        LazyColumn(contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            if (gate != Gate.Open) item("gate") {
                SbCard {
                    Text(t(if (gate == Gate.Access) "shell.syncAccess" else "shell.syncLogin"), style = Sb.type.text)
                    SbButton(t("shell.login"), { navigate("/login") }, Modifier.padding(top = 12.dp), ButtonKind.Primary, Lucide.LogIn)
                }
            }
            if (pending.isEmpty() && gate == Gate.Open) item("done") {
                EmptyState(t(if (online) "shell.syncAllDone" else "app.offline"), icon = Lucide.CircleCheck)
            }
            if (refused.isNotEmpty()) {
                item("refusedTitle") { SectionTitle(t("shell.syncRefusedTitle")) }
                items(refused, { it.row.seq }) { item ->
                    PendingRow(item, item.row.error) {
                        SbIconButton(Lucide.RefreshCw, t("app.retry"), { core.scope.launch { core.store.retry(item.row.seq) } })
                        SbIconButton(Lucide.Trash2, t("app.delete"), {
                            confirm(t("shell.syncDiscard"), t("shell.syncDiscardText"), t("app.discard")) {
                                core.scope.launch { core.store.discard(item.row.seq) }
                            }
                        }, tint = Sb.colors.danger)
                    }
                }
            }
            if (waiting.isNotEmpty()) {
                item("waitingTitle") {
                    SectionTitle(t("shell.syncWaitingTitle")) {
                        if (online && gate == Gate.Open) SbButton(t("shell.now"), core.sync::now, kind = ButtonKind.Ghost, busy = sending)
                    }
                }
                items(waiting, { it.row.seq }) { item ->
                    PendingRow(item, t(if (online && gate == Gate.Open) "shell.syncSending" else "shell.syncWaiting")) {}
                }
            }
        }
    }
}

@Composable
private fun PendingRow(item: Pending, detail: String?, actions: @Composable () -> Unit) {
    val module = Modules.byId(item.change.module)
    val at = Instant.ofEpochMilli(item.row.createdAt)
    SbCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        SbRow(
            item.change.label.ifBlank { t("shell.syncUnnamed", "module" to (module?.title ?: item.change.module)) },
            detail = listOfNotNull(detail, Dates.relative(at.atZone(Dates.zone).toLocalDate()) + " " + Dates.time(at)).joinToString(" · "),
            leading = module?.let { { ModuleBadge(it, size = 36.dp) } },
            trailing = { actions() },
        )
    }
}

/** A row starts a little to the right of a switch, for its pressed ground. */
private val FLUSH = Modifier.offset(x = (-4).dp)

@Composable
fun SettingsScreen(lock: AppLock) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    val pending by core.store.pending.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    SbScreen(t("shell.settings")) { room ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(room).padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SbCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val accent = Sb.colors.accent
                    Box(Modifier.size(40.dp).background(accent.copy(alpha = 0.1f), CircleShape).border(1.dp, accent.copy(alpha = 0.2f), CircleShape), Alignment.Center) {
                        Icon(Lucide.User, null, Modifier.size(20.dp), tint = accent)
                    }
                    Column {
                        Text(credentials.account?.username.orEmpty(), style = Sb.type.title)
                        Text(listOfNotNull(credentials.account?.email, credentials.server).joinToString("\n"), style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
            }
            SbCard {
                ThemeRow()
                SbRow(t("appearance.accents"), FLUSH.padding(top = 4.dp), detail = t("shell.accentsText"), onClick = { navigate("/settings/colors") }, trailing = { AccentDots() })
            }
            SbCard {
                SbSwitch(
                    t("shell.lock"), lock.isOn, { if (lock.isPossible) lock.set(it) else notices.error(t("shell.lockNone")) },
                    detail = t("shell.lockText"),
                )
                SbRow(t("shell.advanced"), FLUSH, detail = credentials.serviceId.ifBlank { null }, onClick = { editing = true })
                SbRow(t("shell.sync"), FLUSH, detail = if (pending.isEmpty()) t("shell.syncAllDone") else t("shell.syncWaitingTitle") + ": ${pending.size}", onClick = { navigate("/sync") })
            }
            SbCard {
                Text(t("shell.offlineDataText"), style = Sb.type.text, color = Sb.colors.muted)
                SbButton(t("shell.offlineData"), {
                    loading = true
                    actions.live({ loading = false }) {
                        core.sync.run(everything = true)
                        if (!core.online.isOnline.value) throw ApiException(ApiException.OFFLINE, 0)
                        notices.say(t("shell.offlineDone"))
                    }
                }, Modifier.padding(top = 12.dp).fillMaxWidth(), icon = Lucide.CloudDownload, busy = loading)
            }
            SbButton(t("shell.logout"), {
                val unsent = if (pending.isEmpty()) "" else " " + t("shell.logoutUnsent", "count" to pending.size)
                confirm(t("shell.logout"), t("shell.logoutText") + unsent, t("shell.logout")) { core.scope.launch { logout(core) } }
            }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.LogOut)
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            Text(t("shell.version", "version" to version), Modifier.align(Alignment.CenterHorizontally), style = Sb.type.small, color = Sb.colors.subtle)
        }
    }
    if (editing) ServiceTokenSheet(credentials) { editing = false }
}

@Composable
private fun ServiceTokenSheet(credentials: Credentials, onClose: () -> Unit) {
    val core = LocalCore.current
    var id by remember { mutableStateOf(credentials.serviceId) }
    var secret by remember { mutableStateOf(credentials.serviceSecret) }
    SbSheet(onClose, title = t("shell.advanced"), unsaved = id != credentials.serviceId || secret != credentials.serviceSecret) { close ->
        Text(t("shell.advancedText"), style = Sb.type.small, color = Sb.colors.muted)
        SbField(id, { id = it }, t("shell.serviceId"), keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next))
        SbField(
            secret, { secret = it }, t("shell.serviceSecret"), visual = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        )
        SbButton(t("app.save"), {
            core.session.update { it.copy(serviceId = id.trim(), serviceSecret = secret.trim()) }
            core.session.open()
            core.sync.now()
            onClose()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
    }
}

/** Forgets the user and their data. Unsent changes stay until the same user is back. */
private suspend fun logout(core: Core) {
    val owner = core.session.owner
    runCatching { core.api.request("GET", "/auth/logout") }
    core.session.update { Credentials(server = it.server, serviceId = it.serviceId, serviceSecret = it.serviceSecret) }
    core.session.open()
    Look.forget()
    if (owner != null) core.store.clear(owner)
    core.context.filesDir.resolve("opened").deleteRecursively()
    coil3.SingletonImageLoader.get(core.context).run {
        memoryCache?.clear()
        diskCache?.clear()
    }
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
    }
}

/** A plain start page, for as long as there is no dashboard. */
@Composable
fun ModuleList() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    SbScreen("S-Base", actions = { SbIconButton(Lucide.Settings, t("shell.settings"), { navigate("/settings") }) }) { room ->
        LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Modules.openTo(credentials.account ?: return@LazyColumn), { it.id }) { module ->
                SbCard(onClick = { navigate(module.href) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ModuleBadge(module)
                        Column {
                            Text(module.title, style = Sb.type.title)
                            Text(module.subtitle, style = Sb.type.small, color = Sb.colors.muted)
                        }
                    }
                }
            }
        }
    }
}
