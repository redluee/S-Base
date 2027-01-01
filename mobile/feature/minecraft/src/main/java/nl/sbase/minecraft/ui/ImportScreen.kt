package nl.sbase.minecraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.FolderDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Search
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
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

    SbScreen(t("Import Server"), bottom = {
        SbButton(
            t("Import Server"), {
                busy = true
                actions.live({ busy = false }) {
                    api.import(identity, engine, version, javaArgs, folder.trim())
                    navigate("$HOME/${identity.slug}")
                }
            },
            Modifier.imePadding().navigationBarsPadding().padding(16.dp).fillMaxWidth(), ButtonKind.Primary, Lucide.FolderDown,
            enabled = online && identity.isValid && version.isNotBlank() && folder.isNotBlank(), busy = busy,
        )
    }) { room ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = room.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LastKnown(found)
            Text(t("Import an existing Minecraft server folder from the host machine"), style = Sb.type.small, color = Sb.colors.muted)
            Segmented(listOf(false to "${t("Scan servers directory")} (${found.data?.size ?: 0})", true to t("Custom path")), byHand, { byHand = it })
            if (byHand) {
                SbField(
                    folder, { folder = it.take(500) }, t("Folder path on server"), placeholder = t("e.g. /home/minecraft/servers/my-server"),
                    hint = t("Enter the absolute file system path of the existing Minecraft server folder on your server."),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                    actions = KeyboardActions { inspect() },
                )
                SbButton(t("Inspect folder"), ::inspect, Modifier.fillMaxWidth(), icon = Lucide.Search, enabled = online && folder.isNotBlank(), busy = looking)
            } else {
                if (found.isLoading) ListSkeleton(2)
                if (found.data?.isEmpty() == true) Text(t("No unlinked servers found in servers directory"), style = Sb.type.text, color = Sb.colors.muted)
                for (item in found.data.orEmpty()) FoundCard(item, item.serverDir == folder) { apply(item.inspection, item.suggestedSlug) }
                SbButton(t("minecraft.app.searchAgain"), { actions.refresh(MinecraftDocs.found) }, icon = Lucide.Search, compact = true, busy = found.refreshing, enabled = online)
            }
            inspection?.let { InspectionCard(it) }
            SectionTitle(t("Configure & Import"))
            IdentityFields(identity) { identity = it }
            VersionAndEngine(version, { version = it }, engine) { engine = it }
            MemoryPicker(javaArgs, engine, { javaArgs = it })
        }
    }
}

@Composable
private fun FoundCard(item: Found, selected: Boolean, onPick: () -> Unit) = SbCard(onClick = onPick) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.inspection.detectedDisplayName ?: item.folderName, style = Sb.type.title)
            Text(item.folderName, style = Sb.type.small, color = Sb.colors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EnginePills(item.inspection.detectedEngine, item.inspection.detectedVersion.orEmpty())
                if (item.inspection.hasWorld) Pill(t("World"))
            }
        }
        if (selected) Icon(Lucide.Check, t("minecraft.app.chosen"), Modifier.size(22.dp), tint = Sb.colors.accent)
    }
}

@Composable
private fun InspectionCard(result: Inspection) = SbCard {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (result.isValid) Lucide.CircleCheck else Lucide.CircleAlert, null, Modifier.size(20.dp), tint = if (result.isValid) Running else Sb.colors.danger)
        Text(t(if (result.isValid) "Valid server folder" else "Invalid server folder"), style = Sb.type.title)
    }
    Text(result.serverDir, Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
    if (!result.isValid) result.error?.let { Text(t(it), Modifier.padding(top = 8.dp), style = Sb.type.text, color = Sb.colors.danger) }
    else Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Fact(result.hasProperties, "Properties found", "No properties found")
        Fact(result.hasWorld, "World directory found", "No world directory found")
        Fact(result.hasJar, "Jar file found", "No jar file found")
        Fact(result.eulaAccepted, "EULA accepted", "EULA is accepted on import")
    }
}

@Composable
private fun Fact(yes: Boolean, found: String, missing: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (yes) Lucide.Check else Lucide.Minus, null, Modifier.size(16.dp), tint = if (yes) Running else Sb.colors.muted)
    Text(t(if (yes) found else missing), style = Sb.type.text, color = Sb.colors.subtle)
}
