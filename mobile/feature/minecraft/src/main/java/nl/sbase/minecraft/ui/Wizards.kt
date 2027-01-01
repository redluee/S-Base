package nl.sbase.minecraft.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minecraft.Folder
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.Identity
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Section
import nl.sbase.minecraft.Template
import nl.sbase.minecraft.WIZARD_JAVA_ARGS
import nl.sbase.minecraft.WIZARD_PROPERTIES
import nl.sbase.minecraft.defaultMotd
import nl.sbase.minecraft.fileSize
import nl.sbase.minecraft.wizardResult
import nl.sbase.minecraft.wizardStart

/** Steps one after another. Back goes one step back, and asks before it throws everything away. */
@Composable
private fun Wizard(
    title: String,
    steps: List<String>,
    done: String,
    busy: Boolean,
    touched: Boolean,
    isReady: (Int) -> Boolean,
    onDone: () -> Unit,
    content: @Composable ColumnScope.(Int) -> Unit,
) {
    val leave = LocalBack.current
    val confirm = rememberConfirm()
    val online = rememberOnline()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val back: () -> Unit = {
        when {
            step > 0 -> step--
            touched -> confirm(t("app.discardTitle"), t("minecraft.app.notCreated"), t("app.discard")) { leave() }
            else -> leave()
        }
    }
    BackHandler(step > 0 || touched) { back() }
    SbScreen(title, onBack = back, bottom = {
        Column(Modifier.imePadding().navigationBarsPadding().padding(16.dp)) {
            if (!online) Text(t("app.needsConnection"), Modifier.padding(bottom = 8.dp), style = Sb.type.small, color = Sb.colors.warning)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) SbButton(t("Previous"), back, Modifier.weight(1f), ButtonKind.Outline, enabled = !busy)
                SbButton(
                    if (step < steps.lastIndex) t("Next") else done, { if (step < steps.lastIndex) step++ else onDone() }, Modifier.weight(2f),
                    ButtonKind.Primary, enabled = isReady(step) && (online || step < steps.lastIndex), busy = busy,
                )
            }
        }
    }) { room ->
        Column {
            WizardHeader(step, steps)
            AnimatedContent(step, label = "step") { shown ->
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = room.calculateBottomPadding(), top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) { content(shown) }
            }
        }
    }
}

@Composable
private fun SettingsStep(
    values: Map<String, String>,
    onChange: (String, String) -> Unit,
    name: String,
    javaArgs: String,
    onJavaArgs: (String) -> Unit,
    engine: String,
    withSeed: Boolean,
) {
    var section by rememberSaveable { mutableStateOf(Section.General) }
    SelectSection(section) { section = it }
    if (section == Section.Performance) MemoryPicker(javaArgs, engine, onJavaArgs)
    for (property in WIZARD_PROPERTIES.filter { it.section == section && (withSeed || it.key != "level-seed") }) PropertyInput(
        property, values[property.key].orEmpty(), { onChange(property.key, it) },
        placeholder = if (property.key == "motd") defaultMotd(name.ifBlank { "Server" }) else property.placeholder?.let { t(it) },
    )
}

@Composable
private fun SelectSection(section: Section, onSelect: (Section) -> Unit) = nl.sbase.core.ui.ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
    for (one in Section.entries) nl.sbase.core.ui.SbChip(t(one.title), section == one, { onSelect(one) })
}

private fun isReady(values: Map<String, String>) = WIZARD_PROPERTIES.all { it.brokenLimit(values[it.key].orEmpty()) == null }

internal fun Template.properties(): Map<String, String> = runCatching {
    (AppJson.parseToJsonElement(propertiesJson.orEmpty()) as JsonObject).mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }.toMap()
}.getOrDefault(emptyMap())

@Composable
fun NewServerScreen() {
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val api = rememberApi()
    val templates by rememberDoc(MinecraftDocs.templates)
    var identity by remember { mutableStateOf(Identity()) }
    var version by rememberSaveable { mutableStateOf("") }
    var engine by rememberSaveable { mutableStateOf("vanilla") }
    var templateId by rememberSaveable { mutableStateOf<Long?>(null) }
    var javaArgs by rememberSaveable { mutableStateOf(WIZARD_JAVA_ARGS) }
    var values by remember { mutableStateOf(wizardStart()) }
    var busy by remember { mutableStateOf(false) }

    fun choose(id: Long?) {
        templateId = id
        val template = templates.data.orEmpty().firstOrNull { it.templateId == id }
        values = if (template == null) wizardStart() else wizardStart(template.name, template.properties())
        if (template == null) return
        version = template.mcVersion
        engine = template.engine
        template.javaArgs?.let { javaArgs = it }
    }

    fun create() {
        busy = true
        val chosen = identity
        actions.live({ busy = false }) {
            api.create(chosen, engine, version, javaArgs, templateId)
            // The server exists from here on, so a failure below must not keep the user in this form.
            val problem = runCatching { api.setProperties(chosen.slug, wizardResult(values, chosen.name.trim(), withSeed = true)) }.exceptionOrNull()
            navigate("$HOME/${chosen.slug}")
            if (problem != null) notices.error(t("minecraft.app.propertiesFailed"))
        }
    }

    Wizard(
        t("Create Server"), listOf(t("Basic Info"), t("Engine & Version"), t("Properties")), t("Create Server"), busy, identity.name.isNotEmpty(),
        { step -> if (step == 0) identity.isValid else if (step == 1) version.isNotBlank() else isReady(values) }, ::create,
    ) { step ->
        when (step) {
            0 -> IdentityFields(identity) { identity = it }
            1 -> {
                SelectField(
                    templateId, listOf<Pair<Long?, String>>(null to t("None")) + templates.data.orEmpty().map { it.templateId to "${it.name} (v${it.mcVersion})" },
                    ::choose, t("Inherits from template"),
                )
                VersionAndEngine(version, { version = it }, engine) { engine = it }
            }
            else -> SettingsStep(values, { key, value -> values = values + (key to value) }, identity.name, javaArgs, { javaArgs = it }, engine, withSeed = true)
        }
    }
}

@Composable
fun NewTemplateScreen() {
    val back = LocalBack.current
    val actions = rememberActions()
    val notices = LocalNotices.current
    val api = rememberApi()
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var version by rememberSaveable { mutableStateOf("") }
    var engine by rememberSaveable { mutableStateOf("fabric") }
    var javaArgs by rememberSaveable { mutableStateOf(WIZARD_JAVA_ARGS) }
    var values by remember { mutableStateOf(wizardStart()) }
    var files by remember { mutableStateOf<Map<Folder, List<LocalFile>>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }

    fun create() {
        busy = true
        actions.live({ busy = false }) {
            val template = api.createTemplate(name, notes, engine, version, javaArgs, wizardResult(values, name.trim(), withSeed = false))
            val failed = files.flatMap { (folder, list) -> list.map { folder to it } }.filter { (folder, file) ->
                runCatching { api.upload("templates/${template.templateId}", folder, file) }.isFailure
            }
            failed.forEach { (_, file) -> api.forget(file) }
            back()
            if (failed.isNotEmpty()) notices.error(t("minecraft.app.filesFailed", "files" to failed.joinToString(", ") { it.second.name }))
        }
    }

    Wizard(
        t("New Template"), listOf(t("Basic Info"), t("Engine & Version"), t("Settings"), t("Mods & Files")), t("Create Template"), busy, name.isNotEmpty(),
        { step -> if (step == 0) name.isNotBlank() else if (step == 1) version.isNotBlank() else isReady(values) }, ::create,
    ) { step ->
        when (step) {
            0 -> {
                SbField(
                    name, { name = it.take(64) }, t("Template name"), placeholder = t("bijv. Survival Multiplayer, Speedrun Base"),
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                )
                SbField(
                    notes, { notes = it.take(256) }, t("Notes"), placeholder = t("Optionele beschrijving of instructies voor dit sjabloon..."),
                    singleLine = false, minLines = 2, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
            }
            1 -> VersionAndEngine(version, { version = it }, engine) { engine = it }
            2 -> SettingsStep(values, { key, value -> values = values + (key to value) }, name, javaArgs, { javaArgs = it }, engine, withSeed = false)
            else -> FilesStep(files) { files = it }
        }
    }
}

@Composable
private fun FilesStep(files: Map<Folder, List<LocalFile>>, onChange: (Map<Folder, List<LocalFile>>) -> Unit) {
    val core = LocalCore.current
    val api = rememberApi()
    var folder by rememberSaveable { mutableStateOf(Folder.Mods) }
    val chosen = files[folder].orEmpty()
    val latest by androidx.compose.runtime.rememberUpdatedState(files)
    val pick = rememberPicker { picked ->
        val kept = latest[folder].orEmpty().filter { old -> picked.none { it.name == old.name } }
        onChange(latest + (folder to kept + picked))
    }
    Segmented(Folder.entries.map { it to it.title }, folder, { folder = it })
    SbButton(
        t(if (folder == Folder.Mods) "Upload Mods (.jar)" else if (folder == Folder.Datapacks) "Upload Datapacks (.zip)" else "Upload Resourcepacks (.zip)"),
        pick, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Upload,
    )
    if (chosen.isEmpty()) Text(t("No files added to this template yet."), style = Sb.type.text, color = Sb.colors.muted)
    for (file in chosen) SbRow(
        file.name, detail = fileSize(java.io.File(core.store.uploads, file.token).length()),
        trailing = {
            SbIconButton(Lucide.Trash2, "${t("Delete")}: ${file.name}", {
                api.forget(file)
                onChange(files + (folder to chosen - file))
            }, tint = Sb.colors.muted, iconSize = 18.dp)
        },
    )
}
