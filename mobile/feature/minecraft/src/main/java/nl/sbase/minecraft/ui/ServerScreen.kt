package nl.sbase.minecraft.ui

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.TriangleAlert
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Players
import nl.sbase.minecraft.Power
import nl.sbase.minecraft.ServerStatus

/** One server: its state with the buttons, the console and who is playing. */
@Composable
fun ServerScreen(slug: String) {
    val actions = rememberActions()
    val full = rememberFullAccess()
    val server by rememberDoc(MinecraftDocs.server(slug))
    val status by rememberDoc(MinecraftDocs.status(slug))
    val players by rememberDoc(MinecraftDocs.players(slug))
    val console by rememberDoc(MinecraftDocs.console(slug))
    val failure by rememberDoc(MinecraftDocs.failure(slug))
    Poll(5_000, MinecraftDocs.status(slug), MinecraftDocs.players(slug), MinecraftDocs.console(slug))
    if (status.data?.online == false) Poll(5_000, MinecraftDocs.failure(slug))

    SbScreen(t("Lobby Control"), maxWidth = 1100.dp, actions = { if (full) server.data?.let { Rename(it) } }) { room ->
        Loaded(server, { actions.refresh(MinecraftDocs.server(slug)) }) { data ->
            BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
                val wide = maxWidth >= 840.dp
                val running = status.data?.online == true
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = room.calculateBottomPadding()), Arrangement.spacedBy(24.dp),
                ) {
                    LastKnown(status)
                    StatusCard(data, status, full)
                    ServerTabs(data, full, ServerTab.Dashboard)
                    val lines = failure.data?.lines.orEmpty()
                    if (status.data?.online == false && lines.isNotEmpty()) FailureCard(lines)
                    val log: @Composable (Modifier) -> Unit = { ConsoleView(slug, console.data?.lines.orEmpty(), running, full, it) }
                    val list: @Composable (Modifier) -> Unit = { PlayerList(slug, players.data ?: Players(), status.data?.playerCount ?: 0, full, it) }
                    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        log(Modifier.weight(2f))
                        list(Modifier.weight(1f))
                    } else {
                        log(Modifier)
                        list(Modifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun Rename(server: McServer) {
    val api = rememberApi()
    val actions = rememberActions()
    val online = rememberOnline()
    var renaming by remember { mutableStateOf(false) }
    OverflowMenu(listOf(MenuItem(t("minecraft.app.rename"), Lucide.FileText, enabled = online) { renaming = true }))
    if (renaming) TextDialog(t("minecraft.app.rename"), t("Server name"), t("app.save"), { renaming = false }, start = server.displayName, max = 64) { name ->
        actions.live { api.rename(server.slug, name) }
    }
}

internal enum class ServerTab { Dashboard, Map }

/** The pages of a server. */
@Composable
internal fun ServerTabs(server: McServer, full: Boolean, current: ServerTab) {
    val navigate = LocalNavigate.current
    val address = "$HOME/${server.slug}"
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        PageLink(t("Server Dashboard"), null, current == ServerTab.Dashboard) { navigate(address) }
        if (full) {
            PageLink(t("Properties"), Lucide.FileText) { navigate("$address/properties") }
            PageLink(t("File Manager"), Lucide.Folder) { navigate("$address/files") }
        }
        if (server.hasMap || current == ServerTab.Map) PageLink(t("World Map"), Lucide.Map, current == ServerTab.Map, Tw.emerald400) { navigate("$address/map") }
    }
}

@Composable
private fun PageLink(text: String, icon: ImageVector?, here: Boolean = false, tint: Color = Tw.zinc400, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.clip(shape).background(if (here) Tw.zinc800 else Tw.zinc900).border(1.dp, if (!here) Mc.thin else if (icon != null) Tw.emerald500.copy(alpha = 0.2f) else Color.Transparent, shape)
            .tap(!here, role = Role.Tab, scale = 1f, onTap = onTap).semantics { selected = here }.heightIn(min = 44.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = if (here) Tw.zinc100 else Tw.zinc400, maxLines = 1)
    }
}

@Composable
private fun StatusCard(server: McServer, state: DocState<ServerStatus>, full: Boolean) = Panel(padding = 20.dp, gap = 16.dp) {
    val api = rememberApi()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val confirm = rememberConfirm()
    val online = rememberOnline()
    val status = state.data ?: ServerStatus()
    var busy by remember { mutableStateOf<Power?>(null) }
    fun run(power: Power) {
        haptics.confirm()
        busy = power
        actions.live({ busy = null }) { api.power(server.slug, power) }
    }
    // Players are thrown out of the game, so that is asked first.
    fun careful(power: Power) {
        if (status.playerCount == 0) run(power)
        else confirm(
            t(if (power == Power.Stop) "minecraft.app.stopTitle" else "minecraft.app.restartTitle"),
            t("minecraft.app.playersLeave", "count" to status.playerCount), t(if (power == Power.Stop) "Stop" else "Restart"),
        ) { run(power) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Lucide.Gamepad2, 48.dp, Mc.sky500, Tw.sky400, glow = 12.dp)
        Column(Modifier.weight(1f)) {
            Text(server.displayName, Modifier.semantics { heading() }, style = Sb.type.display.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold), color = Tw.zinc100)
            val facts = listOfNotNull<@Composable () -> Unit>(
                { Text(server.slug, style = Sb.type.small, color = Tw.zinc400) },
                { Text("V${server.mcVersion}", style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Sb.colors.accent) },
                { Text(server.engine.uppercase(), style = Sb.type.small, color = Tw.zinc400) },
                if (server.serverDir.isEmpty()) null else ({
                    Text(server.serverDir, Modifier.widthIn(max = 200.dp), style = Sb.type.mono.copy(fontSize = 12.sp), color = Tw.zinc500, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }),
            )
            Facts(*facts.toTypedArray())
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (server.serverDir.isNotEmpty()) CopyPath(server)
        StatusBadge(
            status.online,
            when (busy) {
                Power.Start -> t("minecraft.app.starting")
                Power.Stop -> t("minecraft.app.stopping")
                Power.Restart -> t("minecraft.app.restarting")
                null -> t(if (status.online) "Online" else "Offline")
            },
            large = true,
        )
        val enabled = online && busy == null && state.data != null
        if (!status.online) McButton(t("Start"), { run(Power.Start) }, look = Look.Emerald, icon = Lucide.Play.filled, enabled = enabled, busy = busy == Power.Start)
        else if (full) {
            SbButton(t("Stop"), { careful(Power.Stop) }, kind = ButtonKind.Danger, icon = Lucide.Square.filled, enabled = enabled, busy = busy == Power.Stop)
            SbButton(t("Restart"), { careful(Power.Restart) }, kind = ButtonKind.Outline, icon = Lucide.RotateCw, enabled = enabled, busy = busy == Power.Restart)
        }
    }
}

/** `fill-current` */
internal val ImageVector.filled: ImageVector
    get() = ImageVector.Builder(name, defaultWidth, defaultHeight, viewportWidth, viewportHeight).apply {
        for (node in root) if (node is VectorPath) addPath(
            node.pathData, node.pathFillType, node.name, SolidColor(Color.Black), 1f, node.stroke, node.strokeAlpha, node.strokeLineWidth, node.strokeLineCap, node.strokeLineJoin, node.strokeLineMiter,
        )
    }.build()

@Composable
private fun CopyPath(server: McServer) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableIntStateOf(0) }
    LaunchedEffect(copied) {
        delay(2_000)
        copied = 0
    }
    val shape = RoundedCornerShape(10.dp)
    val color = if (copied > 0) Tw.emerald400 else Color.White
    Row(
        Modifier.clip(shape).background(Sb.colors.inset).border(1.dp, Mc.edge, shape).tap(scale = 1f) {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(server.displayName, server.serverDir)))
                copied++
            }
        }.heightIn(min = 44.dp).padding(horizontal = 10.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(if (copied > 0) Lucide.Check else Lucide.Copy, null, Modifier.size(16.dp), tint = color)
        Text(t(if (copied > 0) "Copied!" else "Copy server path"), style = Sb.type.text.copy(fontSize = 12.8.sp, fontWeight = FontWeight.Medium), color = color, maxLines = 1)
    }
}

@Composable
private fun FailureCard(lines: List<String>) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Tw.red500.copy(alpha = 0.1f)).border(1.dp, Tw.red500.copy(alpha = 0.2f), shape).padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.TriangleAlert, null, Modifier.size(20.dp), tint = Tw.red400)
            Text(t("Server failed to start"), style = Sb.type.title.copy(fontWeight = FontWeight.Bold), color = Tw.red400)
        }
        SelectionContainer(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Mc.red950.copy(alpha = 0.5f)).heightIn(max = 160.dp)
                .verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp),
        ) { Text(lines.joinToString("\n"), style = monoText(12).copy(lineHeight = 1.333.em), color = Tw.red300, softWrap = false) }
    }
}
