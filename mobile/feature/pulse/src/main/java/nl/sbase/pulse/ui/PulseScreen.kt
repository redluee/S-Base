package nl.sbase.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ArrowRightLeft
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.UserCheck
import com.composables.icons.lucide.X
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.core
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Confirm
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LastKnown
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.pulse.Glance
import nl.sbase.pulse.PASSWORD_MIN
import nl.sbase.pulse.PulseApi
import nl.sbase.pulse.PulseChanges
import nl.sbase.pulse.PulseDocs
import nl.sbase.pulse.PulseUser
import nl.sbase.pulse.Stats
import nl.sbase.pulse.USERNAME_MAX
import nl.sbase.pulse.emailProblem
import nl.sbase.pulse.found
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

/** [startUser] is the account that is open from the start. */
@Composable
fun PulseScreen(startUser: Long? = null) {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val online = rememberOnline()
    val now = rememberNow()
    val self = LocalCore.current.session.credentials.collectAsStateWithLifecycle().value.account
    val glance by rememberDoc(PulseDocs.glance)
    val stats by rememberDoc(PulseDocs.stats)
    val users by rememberDoc(PulseDocs.users)
    val modules by rememberDoc(PulseDocs.modules)
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(startUser) }
    val list = rememberLazyListState(if (startUser != null) USERS else 0)
    Poll(5_000, PulseDocs.glance)

    SbScreen("Pulse") { room ->
        PullRefresh(users.refreshing, {
            actions.refresh(PulseDocs.users, PulseDocs.glance, PulseDocs.stats, PulseDocs.shutdown, PulseDocs.update, PulseDocs.modules)
        }) {
            LazyColumn(Modifier.imePadding().padding(horizontal = 16.dp), list, contentPadding = room) {
                item("machine") {
                    Column(Modifier.padding(top = 16.dp)) {
                        Text(t("User Management & Monitoring"), style = Sb.type.text, color = Sb.colors.muted)
                        Box(Modifier.padding(top = 32.dp, bottom = 12.dp)) { Head(t("Systeem")) }
                        ImpersonationBar(Modifier.padding(bottom = 16.dp))
                        LastKnown(glance, t("pulse.app.needsConnection"), Modifier.padding(bottom = 16.dp))
                        Figures(stats.data, glance.data)
                    }
                }
                item("shutdown") { ShutdownCard(now, Modifier.padding(top = 16.dp)) }
                item("actions") { SystemCard(Modifier.padding(top = 16.dp)) }
                item("find") {
                    val rows = users.data.orEmpty()
                    Column(Modifier.padding(top = 40.dp, bottom = if (adding) 16.dp else 12.dp), Arrangement.spacedBy(12.dp)) {
                        Head(t("Gebruikers"), t("{count} van {total} gebruikers", "count" to rows.found(query).size, "total" to rows.size).takeIf { users.data != null })
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SbField(
                                query, { query = it }, t("Zoek gebruikers"), placeholder = t("Search users..."), showLabel = false,
                                keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                                leading = { Icon(Lucide.Search, null, Modifier.size(16.dp), tint = Sb.colors.muted) },
                                trailing = if (query.isEmpty()) null else ({
                                    SbIconButton(Lucide.X, t("Clear"), { query = "" }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp)
                                }),
                            )
                            SbButton(
                                t(if (adding) "Close form" else "Add user"), { adding = !adding }, Modifier.fillMaxWidth(), ButtonKind.Primary,
                                if (adding) Lucide.X else Lucide.Plus, enabled = online || adding,
                            )
                        }
                        if (adding) NewUserForm({ adding = false }) {
                            query = it.username
                            open = it.userId
                            notices.say(t("User created"))
                        }
                    }
                }
                item("users") {
                    Loaded(users, { actions.refresh(PulseDocs.users) }) { all ->
                        val rows = all.found(query)
                        if (rows.isEmpty()) SbCard(padding = PaddingValues(40.dp)) {
                            Text(t("No users found."), Modifier.fillMaxWidth(), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
                        } else SbCard(padding = PaddingValues(0.dp)) {
                            rows.forEachIndexed { index, user ->
                                key(user.userId) {
                                    if (index > 0) Line()
                                    UserRow(user, now, user.userId == self?.id, open == user.userId, modules.data.orEmpty()) {
                                        open = user.userId.takeIf { open != user.userId }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The place of the heading above the accounts in the list. */
private const val USERS = 3

private val FAINT = Color.White.copy(alpha = 0.02f)

/** The four figures of the web, and how busy the machine is. */
@Composable
private fun Figures(stats: Stats?, glance: Glance?) {
    fun known(value: Int?, unit: String = "") = value?.let { "$it$unit" } ?: "–"
    SbCard(padding = PaddingValues(0.dp)) {
        Cells(t("Total Users") to known(stats?.totalUsers), t("Active Users") to known(stats?.activeUsers))
        Box(Modifier.fillMaxWidth().height(1.dp).background(FAINT))
        Cells(t("Paused Accounts") to known(stats?.pausedUsers), t("Total Permissions") to known(stats?.totalPermissions))
        Line()
        Cells(
            t("pulse.app.memory") to known(glance?.memoryPercent, "%"), t("pulse.app.load") to known(glance?.loadPercent, "%"),
            t("pulse.app.uptime") to (glance?.let { uptime(it.uptimeSeconds) } ?: "–"), isSmall = true,
        )
    }
}

@Composable
private fun Cells(vararg figures: Pair<String, String>, isSmall: Boolean = false) = Row(
    if (isSmall) Modifier else Modifier.drawBehind { drawRect(FAINT, Offset((size.width - 1.dp.toPx()) / 2, 0f), Size(1.dp.toPx(), size.height)) },
) {
    for ((label, value) in figures) Column(
        Modifier.weight(1f).semantics(true) { }.padding(start = 16.dp, top = 12.dp, end = if (isSmall) 0.dp else 16.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = caption, color = Sb.colors.muted, maxLines = if (isSmall) 1 else 2, overflow = TextOverflow.Ellipsis)
        Text(
            value, style = Sb.type.title.copy(fontSize = if (isSmall) 16.sp else 24.sp, lineHeight = 1.33.em, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
    }
}

/** Pausing ends every session of the user, so that is asked first. */
internal fun togglePause(user: PulseUser, isSelf: Boolean, confirm: Confirm, submit: (nl.sbase.core.store.Change) -> Unit) {
    if (user.paused) submit(PulseChanges.paused(user, false))
    else confirm(t("pulse.app.pauseTitle", "name" to user.username), t(if (isSelf) "pulse.app.pauseSelf" else "pulse.app.pauseText"), t("Pause Account")) {
        submit(PulseChanges.paused(user, true))
    }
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
    val online = rememberOnline()
    Column(
        modifier.fillMaxWidth().enter(Entrance(150, Motion.Ease, y = (-4).dp)).background(Tw.amber500.copy(alpha = 0.15f), Small)
            .border(1.dp, Tw.amber500.copy(alpha = 0.3f), Small).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val box = RoundedCornerShape(8.dp)
            Box(Modifier.size(20.dp).background(Tw.amber500.copy(alpha = 0.2f), box).border(1.dp, Tw.amber500.copy(alpha = 0.4f), box), Alignment.Center) {
                Icon(Lucide.UserCheck, null, Modifier.size(14.dp), tint = Tw.amber400)
            }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(Color(0xFFFEF3C6))) { append(t("Test mode active") + ": ") }
                    withStyle(SpanStyle(Tw.zinc300)) {
                        append(t("You are currently logged in as {username} (impersonated by {admin})", "username" to account.username, "admin" to account.impersonatedBy.orEmpty()))
                    }
                },
                Modifier.weight(1f, false), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), textAlign = TextAlign.Center,
            )
        }
        val free = online && !busy
        Row(
            Modifier.graphicsLayer { alpha = if (free) 1f else 0.5f }.tap(enabled = free, shape = Small) {
                busy = true
                actions.live({ busy = false }) {
                    api.stopImpersonating()
                    navigate("/pulse")
                }
            }.background(Tw.amber500).heightIn(min = 44.dp).padding(horizontal = 12.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Icon(Lucide.ArrowRightLeft, null, Modifier.size(12.dp), tint = Tw.zinc950)
            Text(t(if (busy) "Returning to admin..." else "Stop impersonation"), style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Tw.zinc950)
        }
    }
}

/** Needs a connection: the password is sent at once and never kept on the phone. */
@Composable
internal fun NewUserForm(onClose: () -> Unit, onCreated: (PulseUser) -> Unit) {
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
    SbCard {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Create user"), Modifier.semantics { heading() }, style = Sb.type.title.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    t("No invitation email is sent. Add this email to Cloudflare Zero Trust and assign module access after creation."), style = Sb.type.text,
                    color = Sb.colors.muted,
                )
            }
            SbField(
                username, { username = it.take(USERNAME_MAX) }, t("Username"), error = problems[0]?.takeIf { tried }?.let { t(it) }, enabled = !busy,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            SbField(
                email, { email = it.take(254) }, t("Email Address"), error = problems[1]?.takeIf { tried }?.let { t(it) }, enabled = !busy,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            SbField(
                password, { password = it }, t("Initial password"), error = problems[2]?.takeIf { tried }?.let { t(it) }, enabled = !busy,
                visual = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                actions = KeyboardActions { create() },
                trailing = {
                    SbIconButton(
                        if (visible) Lucide.EyeOff else Lucide.Eye, t(if (visible) "pulse.app.hide" else "pulse.app.show"), { visible = !visible },
                        tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
                    )
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(t(if (busy) "Creating..." else "Create user"), ::create, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = !busy)
                SbButton(t("Cancel"), onClose, Modifier.fillMaxWidth(), ButtonKind.Outline, enabled = !busy)
            }
        }
    }
}
