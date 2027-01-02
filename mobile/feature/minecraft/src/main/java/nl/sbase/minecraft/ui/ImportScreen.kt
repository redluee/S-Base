package nl.sbase.minecraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.FileCode
import com.composables.icons.lucide.FolderDown
import com.composables.icons.lucide.FolderSearch
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.ShieldAlert
import kotlinx.coroutines.flow.first
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Found
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.Identity
import nl.sbase.minecraft.Inspection
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.toServerSlug

/** Takes over a server folder that already exists on the machine. */
@Composable
fun ImportScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val api = rememberApi()
    val online = rememberOnline()
    val found by rememberDoc(MinecraftDocs.found)
    var byHand by rememberSaveable { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf("") }
    var inspection by remember { mutableStateOf<Inspection?>(null) }
    var identity by remember { mutableStateOf(Identity()) }
    var version by rememberSaveable { mutableStateOf("") }
    var engine by rememberSaveable { mutableStateOf("vanilla") }
    var javaArgs by rememberSaveable { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun apply(result: Inspection, slug: String? = null) {
        folder = result.serverDir
        inspection = result
        if (!result.isValid) return
        val name = result.detectedDisplayName?.ifBlank { null } ?: result.folderName
        val suggested = slug?.ifBlank { null } ?: toServerSlug(name)
        identity = Identity(name, suggested, ownSlug = suggested != toServerSlug(name))
        engine = result.detectedEngine
        result.detectedVersion?.let { version = it }
    }

    fun inspect() {
        if (folder.isBlank() || looking) return
        looking = true
        actions.live({ looking = false }) { apply(api.inspect(folder.trim())) }
    }
    LaunchedEffect(found.data) {
        val rows = found.data ?: return@LaunchedEffect
        if (rows.isEmpty()) byHand = true
        else if (folder.isEmpty()) rows.first().let { apply(it.inspection, it.suggestedSlug) }
    }

    SbScreen(t("Import Server")) { room ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = room.calculateBottomPadding()),
            Arrangement.spacedBy(32.dp),
        ) {
            LastKnown(found)
            Text(t("Import an existing Minecraft server folder from the host machine"), style = Sb.type.small, color = Tw.zinc400)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Tw.zinc900).border(1.dp, Mc.edge, RoundedCornerShape(14.dp)).padding(4.dp)) {
                IconTab(t("Scan servers directory"), Lucide.FolderSearch, !byHand, Modifier.weight(1f), solid = true, count = found.data?.size?.takeIf { it > 0 }) { byHand = false }
                IconTab(t("Custom path"), Lucide.HardDrive, byHand, Modifier.weight(1f), solid = true) { byHand = true }
            }
            if (byHand) Panel(padding = 20.dp, gap = 16.dp) {
                SbField(
                    folder, { folder = it.take(500) }, t("Folder path on server"), placeholder = t("e.g. /home/minecraft/servers/my-server"), textStyle = Sb.type.mono.copy(fontSize = 16.sp),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                    actions = KeyboardActions { inspect() },
                )
                McButton(t(if (looking) "Inspecting..." else "Inspect folder"), ::inspect, icon = Lucide.Search, enabled = online && folder.isNotBlank(), busy = looking)
                Text(t("Enter the absolute file system path of the existing Minecraft server folder on your server."), style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal), color = Tw.zinc500)
            } else Panel(padding = 20.dp, gap = 16.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Detected unlinked servers"), Modifier.weight(1f).semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.Bold), color = Tw.zinc200)
                    SbButton(t("Search"), { actions.refresh(MinecraftDocs.found) }, kind = ButtonKind.Outline, compact = true, busy = found.refreshing, enabled = online)
                }
                val rows = found.data
                if (rows.isNullOrEmpty()) Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), Alignment.Center) {
                    when {
                        rows != null -> Text(t("No unlinked servers found in servers directory"), style = Sb.type.small, color = Tw.zinc500, textAlign = TextAlign.Center)
                        found.isLoading -> Spin(24.dp, Tw.zinc500)
                        else -> Text(found.error?.userMessage().orEmpty(), style = Sb.type.small, color = Tw.red400, textAlign = TextAlign.Center)
                    }
                }
                for (item in rows.orEmpty()) FoundCard(item, item.serverDir == folder) { apply(item.inspection, item.suggestedSlug) }
            }
            inspection?.let { InspectionCard(it) }
            Panel(gap = 24.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(t("Configure & Import"), Modifier.semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.Bold), color = Tw.zinc100)
                    Line(Mc.edge)
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { IdentityFields(identity) { identity = it } }
                VersionAndEngine({ version }, { version = it }, engine) { engine = it }
                Line(Mc.edge)
                MemoryPicker(javaArgs, engine, { javaArgs = it })
                if (!byHand) SbField(
                    folder, { folder = it.take(500) }, t("Folder path on server"), textStyle = Sb.type.mono.copy(fontSize = 16.sp),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                )
                Line(Mc.edge)
                McButton(
                    t(if (busy) "Importing server..." else "Import Server"), {
                        busy = true
                        actions.live({ busy = false }) {
                            api.import(identity, engine, version, javaArgs, folder.trim())
                            navigate("$HOME/${identity.slug}")
                        }
                    },
                    Modifier.align(Alignment.End), icon = Lucide.FolderDown, enabled = online && identity.isValid && version.isNotBlank() && folder.isNotBlank(), busy = busy,
                )
            }
        }
    }
}

@Composable
private fun FoundCard(item: Found, chosen: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (chosen) Sb.colors.accent.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.3f))
            .border(1.dp, if (chosen) Sb.colors.accent.copy(alpha = 0.5f) else Mc.thin, shape).tap(role = Role.RadioButton, shape = shape, scale = 1f, onTap = onPick)
            .semantics { selected = chosen }.padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(item.inspection.detectedDisplayName ?: item.folderName, style = Sb.type.text.copy(fontWeight = FontWeight.Bold), color = Tw.zinc100)
                Text(item.folderName, style = monoText(), color = Tw.zinc400)
            }
            if (chosen) Box(Modifier.size(20.dp).background(Sb.colors.accent, CircleShape), Alignment.Center) {
                Icon(Lucide.Check, t("minecraft.app.chosen"), Modifier.size(14.dp), tint = Tw.zinc950)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EngineTags(item.inspection.detectedEngine, item.inspection.detectedVersion.orEmpty())
            if (item.inspection.hasWorld) Tag(t("World"), edge = false, weight = 400)
        }
    }
}

@Composable
private fun InspectionCard(result: Inspection) {
    val color = if (result.isValid) Tw.emerald500 else Tw.red500
    val ink = if (result.isValid) Tw.emerald400 else Tw.red400
    Panel(padding = 16.dp, gap = 12.dp, fill = (if (result.isValid) Tw.emerald950 else Mc.red950).copy(alpha = 0.2f), edge = color.copy(alpha = 0.3f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (result.isValid) Lucide.CircleCheck else Lucide.CircleAlert, null, Modifier.size(16.dp), tint = ink)
            Text(t(if (result.isValid) "Valid server folder" else "Invalid server folder"), style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1)
            Text(result.serverDir, Modifier.weight(1f), style = monoText(), color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!result.isValid) result.error?.let { Text(t(it), style = Sb.type.small, color = Tw.red300) }
        else {
            Line()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact(Lucide.FileCode, t(if (result.hasProperties) "Properties found" else "No properties found"), Modifier.weight(1f))
                Fact(Lucide.HardDrive, t(if (result.hasWorld) "World directory found" else "No world directory found"), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact(Lucide.Check, t(if (result.hasJar) "Jar file found" else "No jar file found"), Modifier.weight(1f))
                Fact(Lucide.ShieldAlert, t(if (result.eulaAccepted) "EULA accepted" else "EULA is accepted on import"), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.accent)
    Text(text, style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal), color = Tw.zinc300)
}
