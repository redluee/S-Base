package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Upload
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
import nl.sbase.minor.ImportFile
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.importProblem
import nl.sbase.minor.nextSprintNumber
import nl.sbase.minor.readImportFile
import nl.sbase.minor.readStory
import nl.sbase.minor.rememberMinorActions

private const val SPRINT_EXAMPLE = """{
  "sprintNumber": "1",
  "startDate": "2026-09-07",
  "durationDays": 14,
  "stories": [
    {
      "storyTypeCode": "US",
      "title": "Voorbeeld story"
    }
  ]
}"""
private const val STORY_EXAMPLE = """{
  "storyTypeCode": "US",
  "storyNumber": "US 1.1",
  "title": "Voorbeeld story",
  "asA": "bezoeker",
  "learningOutcomes": [1, 2],
  "acceptanceCriteria": [
    { "text": "Criterium 1", "isCompleted": false }
  ]
}"""

/** The text of a file, or of the clipboard. */
@Composable
private fun JsonSource(label: String, example: String, text: String, onText: (String) -> Unit, error: String?) {
    val core = LocalCore.current
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val picker = rememberFilePicker(maxSide = null) { file ->
        onText(withContext(Dispatchers.IO) { File(core.store.uploads, file.token).let { copy -> copy.readText().also { copy.delete() } } })
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(label)
        Flow(gap = 12.dp, row = 0.dp) {
            TextButton(t("Bestand kiezen (.json)"), Lucide.Upload, { picker.file(arrayOf("application/json", "text/plain", "application/octet-stream")) }, ink.zinc400, 12.dp)
            TextButton(t("Plakken vanuit klembord"), Lucide.Copy, { onText(minor.pasted()) }, ink.zinc400, 12.dp)
        }
        Field(
            text, onText, t("minor.importJson"), placeholder = example, lines = 9, maxLines = 12, isMono = true, showLabel = false, radius = 12.dp,
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
        )
    }
    if (error != null) Banner(Lucide.TriangleAlert, ink.red400, Tw.red500) { Text(error, style = type(12)) }
}

@Composable
private fun ImportButtons(text: String, onClose: () -> Unit, onImport: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
    Push(t("Annuleren"), onClose, look = Look.Plain)
    Push(t("Importeren"), onImport, look = Look.Brand, icon = Lucide.Download, enabled = text.isNotBlank(), padding = 16.dp)
}

private enum class Overlap { New, Add, Overwrite }

/** Reads one exported sprint, or an archive with more of them. */
@Composable
internal fun SprintImport(onClose: () -> Unit, onDone: (Long) -> Unit) {
    val minor = rememberMinorActions()
    val sprintState by rememberDoc(MinorDocs.sprints)
    val vacations by rememberDoc(MinorDocs.vacations)
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var overlapChoice by rememberSaveable { mutableStateOf(Overlap.New) }
    val sprints = sprintState.data.orEmpty()
    val file = remember(text) { readImportFile(text) }
    val found = (file as? ImportFile.Sprints)?.sprints.orEmpty()
    val single = found.singleOrNull()
    val same = single?.takeIf { it.number.isNotEmpty() }?.let { one -> sprints.firstOrNull { it.sprintNumber.trim().equals(one.number, ignoreCase = true) } }
    val existing by rememberDocById(same?.id ?: 0) { MinorDocs.sprint(it) }

    fun run() {
        error = when {
            text.isBlank() -> t("Voer JSON in om te importeren.")
            file is ImportFile.SingleStory -> t("Dit bestand bevat een losse user story in plaats van een sprint. Gebruik de story importknop op een sprintpagina.")
            file is ImportFile.Invalid -> t("Ongeldig JSON-formaat. Controleer de syntax.")
            else -> found.firstNotNullOfOrNull { one -> importProblem(one)?.let { key -> (if (found.size > 1) "${one.name}: " else "") + t(key, "days" to 365) } }
        }
        if (error != null) return
        if (single != null && same != null && overlapChoice != Overlap.New) {
            val target = existing.data
            if (target == null) {
                error = t("app.needsConnection")
                return
            }
            minor.submit(MinorChanges.importInto(target, single, overlapChoice == Overlap.Overwrite, vacations.data.orEmpty()))
            onClose()
            return onDone(target.id)
        }
        val known = sprints.toMutableList()
        val changes = found.map { one ->
            val next = nextSprintNumber(known).toString()
            val taken = one.number.isEmpty() || known.any { it.sprintNumber.trim().equals(one.number, ignoreCase = true) }
            val number = if (taken) next else one.number
            val name = if (taken || one.name == one.number) "Sprint $number" else one.name
            MinorChanges.importNew(one, number, name, vacations.data.orEmpty()).also { known += Sprint(checkNotNull(it.newId), number) }
        }
        minor.submit(*changes.toTypedArray())
        onClose()
        changes.lastOrNull()?.newId?.let(onDone)
    }

    val ink = LocalInk.current
    Window(onClose, t("Sprint Importeren (JSON)"), Lucide.Download, ink.zinc400, unsaved = text.isNotBlank(), width = 576.dp) {
        Text(t("Plak hieronder de JSON van een complete sprint of selecteer een geëxporteerd .json bestand."), style = type(12), color = ink.zinc400)
        JsonSource(t("Sprint JSON Data"), SPRINT_EXAMPLE, text, { text = it; error = null }, error)
        if (found.size > 1) Well(padding = 12.dp) { Text(t("minor.importCount", "count" to found.size), style = type(12), color = ink.zinc300) }
        if (same != null) Panel(
            Modifier.enter(Entrance.Fade), PaddingValues(14.dp), Inner, ink.zinc950, Tw.amber500.copy(alpha = 0.3f), 12.dp,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Lucide.TriangleAlert, null, Modifier.padding(top = 2.dp).size(16.dp), tint = ink.amber400)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t("Sprint met dit nummer bestaat al"), style = type(12, 600), color = ink.white)
                    Text("${t("Er bestaat al een sprint met nummer")} ${same.sprintNumber}. ${t("Kies wat je wilt doen:")}", style = type(11), color = ink.zinc400)
                }
            }
            Line()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Radio(
                    t("Bestaande sprint overschrijven"), t("Vervangt alle verhalen, feedback en inhoud van \"{name}\".", "name" to sprintName(same)),
                    overlapChoice == Overlap.Overwrite,
                ) { overlapChoice = Overlap.Overwrite }
                Radio(t("minor.importAdd"), t("minor.importAddText"), overlapChoice == Overlap.Add) { overlapChoice = Overlap.Add }
                Radio(
                    t("Als nieuwe sprint aanmaken"), t("Maak een nieuwe sprint aan met het volgende sprintnummer."), overlapChoice == Overlap.New,
                ) { overlapChoice = Overlap.New }
            }
        }
        ImportButtons(text, onClose, ::run)
    }
}

@Composable
private fun Radio(title: String, text: String, isOn: Boolean, onClick: () -> Unit) {
    val ink = LocalInk.current
    val color = (if (isOn) ink.brand else ink.zinc500).eased()
    Row(
        Modifier.fillMaxWidth().tap(shape = Control, role = Role.RadioButton, onTap = onClick).semantics { selected = isOn }
            .background(ink.zinc900.copy(alpha = 0.7f), Control).border(1.dp, ink.faint, Control).padding(10.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.padding(top = 2.dp).size(14.dp).border(1.5.dp, color, CircleShape), Alignment.Center) {
            if (isOn) Box(Modifier.size(7.dp).background(color, CircleShape))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = type(12, 500), color = ink.white)
            Text(text, style = type(11), color = ink.zinc400)
        }
    }
}

/** Adds one exported story to a sprint. */
@Composable
internal fun StoryImport(sprintId: Long, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = remember(text) { runCatching { Json.parseToJsonElement(text) }.getOrNull() }
    val story = remember(parsed) { readStory(parsed) }
    Window(onClose, t("Story Importeren (JSON)"), Lucide.Download, unsaved = text.isNotBlank(), width = 576.dp) {
        Text(t("Plak hieronder de JSON van een user story of importeer direct vanuit je klembord."), style = type(12), color = ink.zinc400)
        JsonSource(t("Story JSON"), STORY_EXAMPLE, text, { text = it; error = null }, error)
        if (story != null) Well(padding = 12.dp) {
            Text(listOfNotNull(story.number, story.title).joinToString(" · "), style = type(12, 600), color = ink.white)
            Text("${story.acceptance.size + story.quality.size} ${t("criteria")}", style = type(11), color = ink.zinc400)
        }
        ImportButtons(text, onClose) {
            error = when {
                parsed == null -> t("Ongeldig JSON-formaat. Controleer de syntax.")
                story == null -> t("minor.invalidStoryJson")
                else -> null
            }
            if (story != null) {
                minor.submit(MinorChanges.createStory(sprintId, story.copy(orderIndex = null)))
                onClose()
            }
        }
    }
}
