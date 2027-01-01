package nl.sbase.minecraft.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.Input
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.PROPERTIES
import nl.sbase.minecraft.Property
import nl.sbase.minecraft.Section
import nl.sbase.minecraft.customKeys

private const val CUSTOM = "custom"

/**
 * All of `server.properties`. Switches are saved at once, typed text with the button. While the server runs only the
 * lines that it can take over immediately may be changed.
 */
@Composable
fun PropertiesScreen(slug: String) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val api = rememberApi()
    val online = rememberOnline()
    val stored by rememberDoc(MinecraftDocs.properties(slug))
    val server by rememberDoc(MinecraftDocs.server(slug))
    val status by rememberDoc(MinecraftDocs.status(slug))
    Poll(10_000, MinecraftDocs.status(slug))
    /** What differs from the server; null for a line that is removed. */
    val edits = remember { mutableStateMapOf<String, String?>() }
    var javaArgs by remember { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val running = status.data?.online == true

    fun change(key: String, value: String?) {
        if (value == stored.data?.get(key)) edits.remove(key) else edits[key] = value
    }

    fun now(key: String, value: String) {
        edits[key] = value
        haptics.tick()
        actions.live({ edits.remove(key) }) { api.setProperties(slug, mapOf(key to value)) }
    }

    SbScreen(t("Properties"), bottom = {
        val changed = (edits.keys.any { key -> PROPERTIES.none { it.key == key && it.input !is Input.Text && it.input !is Input.Number } } || javaArgs != null)
        AnimatedVisibility(changed, enter = expandVertically(), exit = shrinkVertically()) {
            val broken = PROPERTIES.any { property -> edits[property.key]?.let { property.brokenLimit(it) } != null }
            SbButton(
                t("Save Properties"), {
                    val sent = edits.toMap()
                    val line = javaArgs
                    saving = true
                    actions.live({ saving = false }) {
                        if (sent.isNotEmpty()) api.setProperties(slug, sent)
                        if (line != null && !running) api.setJavaArgs(slug, line)
                        sent.forEach { (key, value) -> if (edits[key] == value) edits.remove(key) }
                        javaArgs = null
                        haptics.confirm()
                    }
                },
                Modifier.imePadding().navigationBarsPadding().padding(16.dp).fillMaxWidth(), ButtonKind.Primary, enabled = online && !broken, busy = saving,
            )
        }
    }) { room ->
        Loaded(stored, { actions.refresh(MinecraftDocs.properties(slug)) }) { data ->
            val shown = data.toMutableMap().apply { edits.forEach { (key, value) -> if (value == null) remove(key) else put(key, value) } }
            fun matches(key: String, label: String) = query.isBlank() ||
                listOf(key, label, t(label), shown[key].orEmpty()).any { it.contains(query.trim(), ignoreCase = true) }
            Column {
                SearchField(query, { query = it }, t("Search properties..."), Modifier.padding(horizontal = 16.dp))
                ChipRow(Modifier.padding(vertical = 8.dp)) {
                    SbChip(t("All"), section == null, { section = null })
                    for (one in Section.entries) SbChip(t(one.title), section == one.name, { section = one.name })
                    SbChip("${t("Custom Properties")} (${customKeys(shown).size})", section == CUSTOM, { section = CUSTOM })
                }
                LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item("age") { LastKnown(stored) }
                    if (running) item("running") {
                        Inset(Modifier.fillMaxWidth()) {
                            Text(t("Server is running"), style = Sb.type.label, color = Sb.colors.warning)
                            Text(t("minecraft.properties.runningHint"), style = Sb.type.small, color = Sb.colors.muted)
                        }
                    }
                    for (one in Section.entries.filter { section == null || section == it.name }) {
                        val rows = PROPERTIES.filter { it.section == one && matches(it.key, it.label) }
                        val memory = one == Section.Performance && server.data != null && matches("javaArgs", "RAM Allocation")
                        if (rows.isEmpty() && !memory) continue
                        item(one.name) {
                            SectionTitle(t(one.title), Modifier.padding(top = 8.dp, bottom = 8.dp))
                            SbCard {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (memory) MemoryPicker(javaArgs ?: server.data!!.javaArgs.orEmpty(), server.data!!.engine, { javaArgs = it }, enabled = online && !running)
                                    for (property in rows) PropertyRow(property, shown, running, online, { change(property.key, it) }) { now(property.key, it) }
                                }
                            }
                        }
                    }
                    if (section == null || section == CUSTOM) item(CUSTOM) {
                        val keys = customKeys(shown).filter { matches(it, it) }
                        SectionTitle(t("Custom Properties"), Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                            SbIconButton(Lucide.Plus, t("Add Property"), { adding = true }, enabled = online && !running)
                        }
                        CustomCard(keys, shown, online && !running) { key, value -> change(key, value) }
                    }
                    if (query.isBlank() && section == null) item("danger") { DangerCard(slug, server.data, online) }
                    if (query.isNotBlank() && PROPERTIES.none { matches(it.key, it.label) } && customKeys(shown).none { matches(it, it) }) item("none") {
                        EmptyState(t("minecraft.app.nothingFound"))
                    }
                }
            }
        }
    }
    if (adding) AddSheet({ adding = false }) { key, value -> change(key, value) }
}

@Composable
private fun PropertyRow(
    property: Property,
    properties: Map<String, String>,
    running: Boolean,
    online: Boolean,
    onType: (String) -> Unit,
    onNow: (String) -> Unit,
) {
    val note = if (property.live && running) t("minecraft.app.live") else null
    val typed = property.input is Input.Text || property.input is Input.Number
    PropertyInput(property, property.valueIn(properties), if (typed) onType else onNow, online && (!running || property.live), note)
}

@Composable
private fun CustomCard(keys: List<String>, properties: Map<String, String>, enabled: Boolean, onChange: (String, String?) -> Unit) = SbCard {
    if (keys.isEmpty()) Text(t("No custom properties added."), style = Sb.type.text, color = Sb.colors.muted)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (key in keys) Row(verticalAlignment = Alignment.CenterVertically) {
            SbField(
                properties[key].orEmpty(), { onChange(key, it.take(256)) }, key, Modifier.weight(1f), enabled = enabled,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            SbIconButton(Lucide.Trash2, "${t("Delete")} $key", { onChange(key, null) }, tint = Sb.colors.muted, enabled = enabled, iconSize = 18.dp)
        }
    }
}

@Composable
private fun AddSheet(onClose: () -> Unit, onAdd: (String, String) -> Unit) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    SbSheet(onClose, title = t("Add Property"), unsaved = key.isNotEmpty()) {
        SbField(
            key, { typed -> key = typed.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it in "._-" }.take(64) }, t("Property Key (e.g. generate-settings)"),
            hint = t("Only letters, numbers, dots, hyphens and underscores"),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
        SbField(value, { value = it.take(256) }, t("Property Value"), keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done))
        SbButton(t("Add"), {
            onAdd(key, value.trim())
            onClose()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = key.isNotEmpty())
    }
}

@Composable
private fun DangerCard(slug: String, server: McServer?, online: Boolean) {
    val api = rememberApi()
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var open by remember { mutableStateOf(false) }
    var withFiles by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    SectionTitle(t("Danger Zone"), Modifier.padding(top = 8.dp, bottom = 8.dp))
    SbCard {
        Text(t("Permanently remove this server from the overview and optionally delete world and configuration files."), style = Sb.type.small, color = Sb.colors.muted)
        SbButton(
            t("Delete Server"), { open = true }, Modifier.padding(top = 12.dp).fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2, enabled = online && server != null,
        )
    }
    if (open && server != null) {
        var typed by remember { mutableStateOf("") }
        SbSheet({ open = false }, title = "${t("Delete Server")}: ${server.displayName}") {
            SbSwitch(t("minecraft.app.alsoFiles"), withFiles, { withFiles = it }, detail = t("minecraft.delete.filesHint"))
            if (withFiles) SbField(
                typed, { typed = it }, t("minecraft.app.typeSlug", "slug" to slug),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
            )
            SbButton(t(if (withFiles) "minecraft.delete.filesWipe" else "Delete Server"), {
                busy = true
                actions.live({ busy = false }) {
                    api.delete(slug, withFiles)
                    open = false
                    navigate(HOME)
                }
            }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2, enabled = !withFiles || typed.trim() == slug, busy = busy)
        }
    }
}
