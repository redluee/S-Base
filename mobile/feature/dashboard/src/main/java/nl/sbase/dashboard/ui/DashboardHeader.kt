package nl.sbase.dashboard.ui

import nl.sbase.core.ui.TwScale
import nl.sbase.core.ui.TwDark
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.Popover
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowRightLeft
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import nl.sbase.core.ui.icons.Settings
import com.composables.icons.lucide.User
import kotlin.math.roundToInt
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.net.Account
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SyncHint
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.CoverStore
import nl.sbase.dashboard.Signal

/** Tailwind in the theme around the caller, which over the photo is dark in the light theme as well. */
private val tw: TwScale @Composable get() = if (Sb.colors.isLight) Tw else TwDark

internal val HEADER = 80.dp
private val CONTROL = 44.dp

/** The sign and name of the app, and the round buttons of the start page. */
@Composable
internal fun TopRow(account: Account, hasTiles: Boolean, editing: Boolean, covers: CoverStore, onSearch: () -> Unit, onEdit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(HEADER), Alignment.CenterStart) {
        // As on the web, a narrow screen shows the sign without the name.
        val named = maxWidth >= 328.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo()
            if (named) Text("S-Base", Modifier.padding(start = 8.dp), style = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            RoundSyncHint()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasTiles) {
                    RoundButton(Lucide.Search, t("dashboard.search.open"), onClick = onSearch)
                    RoundButton(Lucide.LayoutDashboard, t("dashboard.layout.edit"), on = editing, onClick = onEdit)
                }
                CoverMenu(covers)
                Box {
                    val color = if (account.isImpersonated) tw.amber500 else Sb.colors.accent
                    RoundControl(t("common.accountMenu", "username" to account.username), { menu = true }) {
                        Box(
                            Modifier.size(24.dp).background(color.copy(alpha = if (account.isImpersonated) 0.15f else 0.1f), CircleShape)
                                .border(1.dp, color.copy(alpha = if (account.isImpersonated) 0.4f else 0.2f), CircleShape),
                            Alignment.Center,
                        ) { Icon(Lucide.User, null, Modifier.size(14.dp), tint = if (account.isImpersonated) tw.amber400 else color) }
                    }
                    if (menu) SbTheme { AccountMenu(account) { menu = false } }
                }
            }
        }
    }
}

@Composable
internal fun RoundButton(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    val ink by animateColorAsState(if (on) Sb.colors.accent else tw.zinc300, tween(150, easing = Motion.InOut), label = "control")
    RoundControl(label, onClick, on) { Icon(icon, null, Modifier.size(18.dp), tint = ink) }
}

/** `headerControl`. */
@Composable
private fun RoundControl(label: String, onClick: () -> Unit, on: Boolean = false, content: @Composable () -> Unit) {
    val edge by animateColorAsState(if (on) Sb.colors.accent else Sb.colors.line, tween(150, easing = Motion.InOut), label = "controlEdge")
    val zinc900 = tw.zinc900
    Box(
        Modifier.size(CONTROL).tap(shape = CircleShape, scale = 1f, onTap = onClick).background(zinc900).border(1.dp, edge, CircleShape)
            .semantics {
                contentDescription = label
                if (on) stateDescription = t("dashboard.layout.hint")
            },
        Alignment.Center,
    ) { content() }
}

/** The hint about the connection as one more round button, without leaving a gap when there is nothing to tell. */
@Composable
private fun RoundSyncHint() = Box(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = CONTROL.roundToPx(), maxHeight = CONTROL.roundToPx()))
        layout(if (placeable.width > 0) placeable.width + 8.dp.roundToPx() else 0, placeable.height) { placeable.place(0, 0) }
    }.background(tw.zinc900, CircleShape).border(1.dp, Sb.colors.line, CircleShape),
) { SyncHint() }

/** `components/user-menu.tsx`, with the pages that only the app has. */
@Composable
private fun AccountMenu(account: Account, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    val api = LocalCore.current.api
    val actions = rememberActions()
    Popover(t("common.accountMenu", "username" to account.username), 224.dp, onClose, Entrance.FromTop, Tw.zinc900, Tw.zinc800, 14.dp) {
        val line = Sb.type.small.copy(lineHeight = 16.sp)
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) {
            Text(t("Logged in as"), style = line, color = Tw.zinc400)
            Text(account.username, Modifier.padding(top = 2.dp), style = line.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc100, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val admin = account.impersonatedBy
            if (account.isImpersonated && admin != null) Text(
                t("by {admin}", "admin" to admin),
                Modifier.padding(top = 4.dp).background(Tw.amber500.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                    .border(1.dp, Tw.amber500.copy(alpha = 0.2f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal), color = Tw.amber400,
            )
        }
        if (account.isImpersonated) MenuRow(Lucide.ArrowRightLeft, t("Stop impersonation"), Tw.amber400) {
            onClose()
            actions.live {
                api.request("POST", "/auth/stop-impersonate")
                api.me()
                navigate("/pulse")
            }
        }
        for ((icon, key, route) in listOf(Triple(Lucide.Settings, "dashboard.app.settings", "/settings"), Triple(Lucide.RefreshCw, "dashboard.app.sync", "/sync"))) {
            MenuRow(icon, t(key), Tw.zinc300) {
                onClose()
                navigate(route)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun MenuRow(icon: ImageVector, text: String, color: Color, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, null, role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(14.dp), tint = color)
    Text(text, style = Sb.type.small.copy(lineHeight = 16.sp, fontWeight = FontWeight.Medium), color = color)
}

/** The sign of S-Base, from `frontend/public/logo.svg`. */
@Composable
private fun Logo() {
    val dark = !Sb.colors.isLight
    // On the photo in the light theme the sign is that of the dark theme.
    val color = if (!dark || !Look.isLight) Look.mark() else if (Look.APP in Look.appearance.accents) Look.accent(null, false) else Color(0xFF00BFA5)
    Canvas(Modifier.size(48.dp, 18.dp).semantics { contentDescription = "S-Base" }) {
        val unit = size.width / 256f
        val y = size.height / 2
        drawCircle(color, 24.5f * unit, Offset(60f * unit, y), style = Stroke(19f * unit))
        drawCircle(color, 34f * unit, Offset(196f * unit, y))
        drawRect(color, Offset(93f * unit, y - 8f * unit), Size(102f * unit, 16f * unit))
    }
}

/** The date, the greeting, and what wants attention, at the bottom of the room they get over the cover. */
@Composable
internal fun Greeting(arrival: Arrival, greeting: String, date: String, width: Dp, room: Dp, bottom: Dp, signals: @Composable () -> Unit) =
    Column(Modifier.heightIn(min = room).fillMaxWidth().padding(bottom = bottom), Arrangement.Bottom) {
        Text(date, Modifier.arrives(arrival, Entrance.Heading, 0), style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 20.sp), color = tw.zinc200)
        val size = (width.value * 0.055f).coerceIn(34f, 60f)
        Text(
            greeting, Modifier.padding(top = 6.dp, bottom = 16.dp).trimmed(size.sp).arrives(arrival, Entrance.Heading, 40).semantics { heading() },
            style = Sb.type.display.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.025).em),
        )
        signals()
    }

/** A line height below that of the font still keeps its full height at the first and last line; CSS cuts it off there too. */
private fun Modifier.trimmed(size: TextUnit) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val extra = (size.toPx() * (SPACE_GROTESK_HEIGHT - 1.05f)).roundToInt()
    layout(placeable.width, placeable.height - extra) { placeable.place(0, -extra / 2) }
}

private const val SPACE_GROTESK_HEIGHT = 1.276f

/** The few things that want attention; they scroll sideways when they do not fit. */
@Composable
internal fun Signals(signals: List<Signal>, modifier: Modifier, edge: Dp, onOpen: (String, Rect) -> Unit) {
    val label = t("dashboard.signals")
    Row(
        // Wider than the page, up to the sides of the screen.
        Modifier.layout { measurable, constraints ->
            val extra = (edge * 2).roundToPx()
            val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
        }.then(modifier).horizontalScroll(rememberScrollState()).padding(horizontal = edge).semantics { contentDescription = label },
        Arrangement.spacedBy(8.dp),
    ) {
        for (signal in signals) {
            val module = Modules.byId(signal.module) ?: continue
            var bounds by remember { mutableStateOf(Rect.Zero) }
            Row(
                Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }.clip(CircleShape).clickable(null, null, role = Role.Button) { onOpen(signal.module, bounds) }
                    .background(tw.black.copy(alpha = 0.65f)).border(1.dp, tw.white.copy(alpha = 0.15f), CircleShape)
                    .heightIn(min = 44.dp).padding(start = 14.dp, end = 16.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(module.icon, null, Modifier.size(16.dp), tint = if (signal.urgent) Sb.colors.danger else Look.identity(module.id, Sb.colors.isLight))
                Text(signal.text, style = Sb.type.label.copy(letterSpacing = 0.em), maxLines = 1)
            }
        }
    }
}
