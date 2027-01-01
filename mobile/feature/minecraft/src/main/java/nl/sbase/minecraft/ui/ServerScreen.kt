package nl.sbase.minecraft.ui

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Square
import kotlinx.coroutines.launch
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Players
import nl.sbase.minecraft.Power
import nl.sbase.minecraft.ServerStatus

/** One server: its state with the big buttons, who is playing, and the console. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerScreen(slug: String) {
    val actions = rememberActions()
    val full = rememberFullAccess()
    val server by rememberDoc(MinecraftDocs.server(slug))
    val status by rememberDoc(MinecraftDocs.status(slug))
    val players by rememberDoc(MinecraftDocs.players(slug))
    val console by rememberDoc(MinecraftDocs.console(slug))
    val failure by rememberDoc(MinecraftDocs.failure(slug))
    var showsConsole by rememberSaveable { mutableStateOf(false) }
    Poll(5_000, MinecraftDocs.status(slug), MinecraftDocs.players(slug), MinecraftDocs.console(slug))
    if (status.data?.online == false) Poll(5_000, MinecraftDocs.failure(slug))

    SbScreen(server.data?.displayName.orEmpty(), maxWidth = 1100.dp, actions = { server.data?.let { ServerMenu(it, full) } }) { room ->
        Loaded(server, { actions.refresh(MinecraftDocs.server(slug)) }) { data ->
            BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
                val wide = maxWidth >= 840.dp
                val typing = WindowInsets.isImeVisible
                val bottom = if (typing) 8.dp else room.calculateBottomPadding()
                Column(Modifier.padding(horizontal = 16.dp)) {
                    AnimatedVisibility(!typing || wide) {
                        Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LastKnown(status)
                            StatusCard(data, status, full)
                            val lines = failure.data?.lines.orEmpty()
                            if (status.data?.online == false && lines.isNotEmpty()) FailureCard(lines)
                            if (!wide) Segmented(
                                listOf(false to "${t("Players")} (${status.data?.playerCount ?: 0})", true to t("Console")), showsConsole, { showsConsole = it },
                            )
                        }
                    }
                    val list: @Composable (Modifier) -> Unit = { modifier ->
                        PlayerList(slug, players.data ?: Players(), full, status.data?.online == true, PaddingValues(bottom = bottom), modifier)
                    }
                    val log: @Composable (Modifier) -> Unit = { modifier ->
                        ConsoleView(slug, console.data?.lines.orEmpty(), full && status.data?.online == true, full, modifier.padding(bottom = bottom))
                    }
                    when {
                        wide -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            log(Modifier.weight(2f))
                            list(Modifier.weight(1f))
                        }
                        showsConsole -> log(Modifier.weight(1f))
                        else -> list(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerMenu(server: McServer, full: Boolean) {
    val clipboard = LocalClipboard.current
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val api = rememberApi()
    val actions = rememberActions()
    val online = rememberOnline()
    var renaming by remember { mutableStateOf(false) }
    OverflowMenu(
        listOfNotNull(
            MenuItem(t("minecraft.app.rename"), Lucide.FileText, enabled = online) { renaming = true }.takeIf { full },
            MenuItem(t("Copy server path"), Lucide.Copy) {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(server.displayName, server.serverDir)))
                    notices.say(t("Copied!"))
                }
            }.takeIf { server.serverDir.isNotEmpty() },
        ),
    )
    if (renaming) TextDialog(t("minecraft.app.rename"), t("Server name"), t("app.save"), { renaming = false }, start = server.displayName, max = 64) { name ->
        actions.live { api.rename(server.slug, name) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusCard(server: McServer, state: DocState<ServerStatus>, full: Boolean) {
    val navigate = LocalNavigate.current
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
    SbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EnginePills(server.engine, server.mcVersion)
                Text(server.slug, Modifier.padding(top = 6.dp), style = Sb.type.small, color = Sb.colors.muted)
            }
            StatusPill(
                status.online,
                when (busy) {
                    Power.Start -> t("minecraft.app.starting")
                    Power.Stop -> t("minecraft.app.stopping")
                    Power.Restart -> t("minecraft.app.restarting")
                    null -> if (status.online) "${status.playerCount} ${t("Online").lowercase()}" else t("Offline")
                },
            )
        }
        val enabled = online && busy == null && state.data != null
        if (!status.online) SbButton(
            t("Start"), { run(Power.Start) }, Modifier.padding(top = 14.dp).fillMaxWidth(), ButtonKind.Primary, Lucide.Play, enabled, busy == Power.Start,
        )
        else if (full) Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbButton(t("Stop"), { careful(Power.Stop) }, Modifier.weight(1f), ButtonKind.Danger, Lucide.Square, enabled, busy == Power.Stop)
            SbButton(t("Restart"), { careful(Power.Restart) }, Modifier.weight(1f), ButtonKind.Default, Lucide.RotateCw, enabled, busy == Power.Restart)
        }
        if (full || server.hasMap) FlowRow(
            Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (full) {
                SbButton(t("Properties"), { navigate("$HOME/${server.slug}/properties") }, kind = ButtonKind.Outline, icon = Lucide.FileText, compact = true)
                SbButton(t("File Manager"), { navigate("$HOME/${server.slug}/files") }, kind = ButtonKind.Outline, icon = Lucide.Folder, compact = true)
            }
            if (server.hasMap) SbButton(t("World Map"), { navigate("$HOME/${server.slug}/map") }, kind = ButtonKind.Outline, icon = Lucide.Map, compact = true)
        }
    }
}

@Composable
private fun FailureCard(lines: List<String>) = SbCard {
    Text(t("Server failed to start"), style = Sb.type.title, color = Sb.colors.danger)
    SelectionContainer(Modifier.padding(top = 8.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
        Text(lines.joinToString("\n"), style = Sb.type.small.copy(fontFamily = FontFamily.Monospace), color = Sb.colors.subtle)
    }
}
