package nl.sbase.minecraft.ui

import nl.sbase.minecraft.controlsServers
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Box
import com.composables.icons.lucide.FolderDown
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Power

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
    val starting = remember { mutableStateMapOf<String, Boolean>() }
    Poll(10_000, MinecraftDocs.servers)

    SbScreen(t("Lobby Control")) { room ->
        PullRefresh(servers.refreshing, { actions.refresh(MinecraftDocs.servers) }) {
            Loaded(servers, { actions.refresh(MinecraftDocs.servers) }) { rows ->
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = room.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (full) item("actions") { Ways(navigate) }
                    if (!online || servers.error?.isOffline == true) item("age") { LastKnown(servers) }
                    if (rows.isEmpty()) item("empty") { NoServers(full, navigate) }
                    items(rows, { it.slug }) { server ->
                        ServerCard(
                            server, { navigate("$HOME/${server.slug}") },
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
private fun Ways(navigate: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    McButton(t("Import Server"), { navigate("$HOME/import") }, look = Look.Dark, icon = Lucide.FolderDown, tint = Sb.colors.accent)
    McButton(t("Templates"), { navigate("$HOME/templates") }, look = Look.Dark, icon = Lucide.Box)
    McButton(t("New Server"), { navigate("$HOME/new") }, icon = Lucide.Plus)
}

@Composable
private fun NoServers(full: Boolean, navigate: (String) -> Unit) = NothingHere(
    Lucide.Gamepad2, if (full) t("No servers yet.") else t("Je hebt momenteel geen toegang tot specifieke servers. Neem contact op met de beheerder."),
) {
    if (full) FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), itemVerticalAlignment = Alignment.CenterVertically) {
        Way(t("Create your first server")) { navigate("$HOME/new") }
        Text("•", style = Sb.type.text, color = Tw.zinc600)
        Way(t("Import Server")) { navigate("$HOME/import") }
    }
}

@Composable
private fun Way(text: String, onTap: () -> Unit) = Box(Modifier.heightIn(min = 44.dp).tap(scale = 1f, onTap = onTap), Alignment.Center) {
    Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.accent)
}

@Composable
private fun ServerCard(server: McServer, onOpen: () -> Unit, onStart: (() -> Unit)?, busy: Boolean) {
    val shape = RoundedCornerShape(18.dp)
    val colors = remember { listOf(Mc.sky950.copy(alpha = 0.4f), Tw.zinc900.copy(alpha = 0.8f), Mc.cyan950.copy(alpha = 0.3f)) }
    Box(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(colors)).border(1.dp, Mc.edge, shape).tap(shape = shape, scale = 1f, onTap = onOpen)) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                IconTile(Lucide.Gamepad2, 40.dp, Mc.sky500, Tw.sky400, glow = 8.dp)
                Column(Modifier.weight(1f)) {
                    Text(server.displayName, Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = Tw.zinc100)
                    Text(server.slug, style = Sb.type.small, color = Tw.zinc400)
                }
                StatusBadge(server.online, if (busy) t("minecraft.app.starting") else t(if (server.online) "Online" else "Offline"))
            }
            EngineTags(server.engine, server.mcVersion)
        }
        if (onStart != null) SbIconButton(
            Lucide.Play, t("minecraft.app.startServer", "name" to server.displayName), onStart, Modifier.align(Alignment.BottomEnd).padding(8.dp),
            tint = Tw.emerald400, enabled = !busy, size = 44.dp, iconSize = 16.dp,
        )
    }
}
