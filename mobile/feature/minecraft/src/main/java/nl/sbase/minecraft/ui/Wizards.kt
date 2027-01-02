package nl.sbase.minecraft.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Puzzle
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Folder
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.Identity
import nl.sbase.minecraft.Input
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
    doing: String,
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

    SbScreen(title) { room ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = room.calculateBottomPadding()),
            Arrangement.spacedBy(32.dp),
        ) {
            StepChips(step, steps)
            Panel(gap = 24.dp) {
                key(step) {
                    Column(Modifier.enter(FADE, key = step), Arrangement.spacedBy(16.dp)) { content(step) }
                }
                Line(Mc.edge)
                if (!online) Text(t("app.needsConnection"), style = Sb.type.small, color = Sb.colors.warning)
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
                    if (step > 0) SbButton(t("Previous"), back, kind = ButtonKind.Outline, enabled = !busy) else Box(Modifier)
                    SbButton(
                        if (step < steps.lastIndex) t("Next") else if (busy) doing else done, { if (step < steps.lastIndex) step++ else onDone() },
                        kind = ButtonKind.Light, enabled = isReady(step) && (online || step < steps.lastIndex), busy = busy,
                    )
                }
            }
        }
    }
}

/** `animate-in fade-in` */
private val FADE = Entrance(150, Motion.Ease)

/** The steps that are done and the one that is open are bright. */
@Composable
private fun StepChips(step: Int, steps: List<String>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    steps.forEachIndexed { index, name ->
        val spec = tween<Color>(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut)
        val fill by animateColorAsState(if (index <= step) Sb.colors.accent else tw.zinc800, spec, label = "fill")
        val ink by animateColorAsState(if (index <= step) Sb.colors.onAccent else tw.zinc400, spec, label = "ink")
        val around = t("minecraft.app.step", "step" to index + 1, "count" to steps.size)
        Text(
            "${index + 1}. $name",
            Modifier.clip(RoundedCornerShape(8.dp)).drawBehind { drawRect(fill) }.semantics {
                selected = index == step
                stateDescription = around
            }.padding(horizontal = 10.dp, vertical = 4.dp),
            style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1,
        )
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
    Row(Modifier.fillMaxWidth().well(0.4f, Mc.edge).horizontalScroll(rememberScrollState()).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        for (one in Section.entries) IconTab(t(one.short), ICONS[one], section == one) { section = one }
    }
    if (section == Section.Performance) {
        MemoryPicker(javaArgs, engine, onJavaArgs)
        Line(Mc.edge)
    }
    val rows = WIZARD_PROPERTIES.filter { it.section == section && (withSeed || it.key != "level-seed") }
    for (property in rows.sortedBy { it.input is Input.Flag }) PropertyInput(
        property, values[property.key].orEmpty(), { onChange(property.key, it) }, keys = false,
        placeholder = if (property.key == "motd") defaultMotd(name.ifBlank { "Server" }) else property.placeholder?.let { t(it) },
    )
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
        t("Create Server"), listOf(t("Basic Info"), t("Engine & Version"), t("Properties")), t("Create Server"), t("Creating server..."), busy, identity.name.isNotEmpty(),
        { step -> if (step == 0) identity.isValid else if (step == 1) version.isNotBlank() else isReady(values) }, ::create,
    ) { step ->
        when (step) {
            0 -> IdentityFields(identity) { identity = it }
            1 -> {
                SelectField(
                    templateId, listOf<Pair<Long?, String>>(null to t("None")) + templates.data.orEmpty().map { it.templateId to "${it.name} (v${it.mcVersion})" },
                    ::choose, t("Inherits from template"),
                )
                VersionAndEngine({ version }, { version = it }, engine) { engine = it }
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
        t("New Template"), listOf(t("Basic Info"), t("Engine & Version"), t("Settings"), t("Mods & Files")), t("Create Template"), t("Creating template..."), busy, name.isNotEmpty(),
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
            1 -> VersionAndEngine({ version }, { version = it }, engine) { engine = it }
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
    Row(Modifier.fillMaxWidth().well(0.4f, Mc.edge).horizontalScroll(rememberScrollState()).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        for (one in Folder.entries) IconTab("${one.title} (.${one.extension})", if (one == Folder.Mods) Lucide.Puzzle else null, folder == one) { folder = one }
    }
    DropBox(t(if (folder == Folder.Mods) "Upload Mods (.jar)" else if (folder == Folder.Datapacks) "Upload Datapacks (.zip)" else "Upload Resourcepacks (.zip)"), pick)
    Text("${t("Files")} (${chosen.size})".uppercase(), style = Sb.type.small.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.025.em), color = tw.zinc400)
    if (chosen.isEmpty()) Box(Modifier.fillMaxWidth().well().padding(16.dp), Alignment.Center) {
        Text(t("No files added to this template yet."), style = Sb.type.small, color = tw.zinc500, textAlign = TextAlign.Center)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (file in chosen) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(tw.zinc800.copy(alpha = 0.6f)).border(1.dp, Mc.thin, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(file.name, style = monoText(12), color = tw.zinc200)
                Text(fileSize(File(core.store.uploads, file.token).length()), style = tinyText(400), color = tw.zinc500)
            }
            SbIconButton(Lucide.Trash2, "${t("Delete")}: ${file.name}", {
                api.forget(file)
                onChange(files + (folder to chosen - file))
            }, tint = tw.red400, size = 44.dp, iconSize = 16.dp)
        }
    }
}

/** Where files are picked: a dashed box, as the web has for dropping them. */
@Composable
private fun DropBox(title: String, onTap: () -> Unit) {
    val edge = Mc.edge
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val line = 2.dp.toPx()
            drawRoundRect(
                edge, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(17.dp.toPx()),
                Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        }.tap(shape = RoundedCornerShape(18.dp), scale = 1f, onTap = onTap).padding(24.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Icon(Lucide.Upload, null, Modifier.size(32.dp), tint = tw.zinc500)
        Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = tw.zinc200, textAlign = TextAlign.Center)
        Text(t("minecraft.app.pickFiles"), style = Sb.type.small, color = tw.zinc500, textAlign = TextAlign.Center)
    }
}
