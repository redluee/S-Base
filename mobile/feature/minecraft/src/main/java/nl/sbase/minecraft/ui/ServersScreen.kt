package nl.sbase.minecraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Box
import com.composables.icons.lucide.FolderDown
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Power
import nl.sbase.minecraft.controlsServers

/** Whether the user may do everything, or only look and start. */
@Composable
internal fun rememberFullAccess(): Boolean {
    val credentials by LocalCore.current.session.credentials.collectAsStateWithLifecycle()
    return credentials.account?.controlsServers == true
}

@Composable
fun ServersScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val api = rememberApi()
    val online = rememberOnline()
    val full = rememberFullAccess()
    val servers by rememberDoc(MinecraftDocs.servers)
    val starting = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    Poll(10_000, MinecraftDocs.servers)

    SbScreen(
        t("Lobby Control"), large = true,
        actions = {
            if (full) OverflowMenu(
                listOf(
                    MenuItem(t("Templates"), Lucide.Box) { navigate("$HOME/templates") },
                    MenuItem(t("Import Server"), Lucide.FolderDown) { navigate("$HOME/import") },
                ),
            )
        },
        fab = if (full) ({ SbFab(Lucide.Plus, t("New Server"), { navigate("$HOME/new") }) }) else null,
    ) { room ->
        PullRefresh(servers.refreshing, { actions.refresh(MinecraftDocs.servers) }) {
            Loaded(servers, { actions.refresh(MinecraftDocs.servers) }) { rows ->
                LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item("age") { LastKnown(servers) }
                    if (rows.isEmpty()) item("empty") { NoServers(full, navigate) }
                    items(rows.sortedByDescending { it.online }, { it.slug }) { server ->
                        ServerCard(
                            server, Modifier.animateItem(), { navigate("$HOME/${server.slug}") },
                            onStart = if (server.online || !online) null else ({
                                haptics.confirm()
                                starting[server.slug] = true
                                actions.live({ starting.remove(server.slug) }) { api.power(server.slug, Power.Start) }
                            }),
                            busy = server.slug in starting,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoServers(full: Boolean, navigate: (String) -> Unit) = EmptyState(
    if (full) t("No servers yet.") else t("minecraft.app.noAccess"),
    text = if (full) null else t("Je hebt momenteel geen toegang tot specifieke servers. Neem contact op met de beheerder."),
    icon = Lucide.Gamepad2,
) {
    if (full) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("Create your first server"), { navigate("$HOME/new") }, kind = ButtonKind.Primary, icon = Lucide.Plus)
        SbButton(t("Import Server"), { navigate("$HOME/import") }, kind = ButtonKind.Ghost, icon = Lucide.FolderDown)
    }
}

@Composable
private fun ServerCard(server: McServer, modifier: Modifier, onOpen: () -> Unit, onStart: (() -> Unit)?, busy: Boolean) {
    SbCard(modifier, onClick = onOpen) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(server.displayName, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(server.slug, style = Sb.type.small, color = Sb.colors.muted)
            }
            StatusPill(server.online, if (busy) t("minecraft.app.starting") else t(if (server.online) "Online" else "Offline"))
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) { EnginePills(server.engine, server.mcVersion) }
            if (onStart != null) SbIconButton(Lucide.Play, t("minecraft.app.startServer", "name" to server.displayName), onStart, tint = Running, fill = Sb.colors.raised, enabled = !busy, size = 44.dp, iconSize = 18.dp)
        }
    }
}
