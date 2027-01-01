package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.FileInput
import com.composables.icons.lucide.Lucide
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.minor.ImportFile
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.importProblem
import nl.sbase.minor.nextSprintNumber
import nl.sbase.minor.readImportFile
import nl.sbase.minor.readStory
import nl.sbase.minor.rememberMinorActions

/** The text of a file, or of the clipboard. */
@Composable
private fun JsonSource(text: String, onText: (String) -> Unit, error: String?) {
    val core = LocalCore.current
    val minor = rememberMinorActions()
    val picker = rememberFilePicker(maxSide = null) { file ->
        onText(withContext(Dispatchers.IO) { File(core.store.uploads, file.token).let { copy -> copy.readText().also { copy.delete() } } })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SbButton(t("app.pickFile"), { picker.file(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.weight(1f), icon = Lucide.FileInput)
        SbButton(t("Plakken"), { onText(minor.pasted()) }, Modifier.weight(1f), icon = Lucide.ClipboardPaste)
    }
    SbField(
        text, onText, t("minor.importJson"), Modifier.fillMaxWidth(), error = error, singleLine = false, minLines = 5, maxLines = 10,
        textStyle = Sb.type.mono, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
    )
}

private enum class Overlap { New, Add, Overwrite }

/** Reads one exported sprint, or an archive with more of them. */
@Composable
internal fun SprintImportSheet(onClose: () -> Unit, onDone: (Long) -> Unit) {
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

    fun run(close: () -> Unit) {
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
            close()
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
        close()
        changes.lastOrNull()?.newId?.let(onDone)
    }

    SbSheet(onClose, title = t("Sprint Importeren (JSON)"), unsaved = text.isNotBlank()) { close ->
        Text(
            t("Plak hieronder de JSON van een complete sprint of selecteer een geëxporteerd .json bestand."), style = Sb.type.small, color = Sb.colors.muted,
        )
        JsonSource(text, { text = it; error = null }, error)
        if (found.size > 1) Notice(Violet) { Text(t("minor.importCount", "count" to found.size), style = Sb.type.small) }
        if (single != null && same == null) Notice(Violet) { Text(single.name.ifEmpty { t("Nieuwe Sprint") }, style = Sb.type.label) }
        if (same != null) Notice(Sb.colors.warning) {
            Text(t("Sprint met dit nummer bestaat al") + ": ${sprintName(same)}", style = Sb.type.label)
            Text(t(when (overlapChoice) {
                Overlap.New -> "Als nieuwe sprint aanmaken"
                Overlap.Add -> "minor.importAddText"
                Overlap.Overwrite -> "Bestaande sprint overschrijven"
            }), style = Sb.type.small, color = Sb.colors.muted)
            Segmented(
                listOf(Overlap.New to t("minor.importNew"), Overlap.Add to t("minor.importAdd"), Overlap.Overwrite to t("minor.importOverwrite")),
                overlapChoice, { overlapChoice = it }, Modifier.fillMaxWidth(),
            )
        }
        SbButton(t("Importeren"), { run(close) }, Modifier.fillMaxWidth(), ButtonKind.Primary)
    }
}

/** Adds one exported story to a sprint. */
@Composable
internal fun StoryImportSheet(sprintId: Long, onClose: () -> Unit, onDone: (Long) -> Unit) {
    val minor = rememberMinorActions()
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = remember(text) { runCatching { Json.parseToJsonElement(text) }.getOrNull() }
    val story = remember(parsed) { readStory(parsed) }
    SbSheet(onClose, title = t("Story Importeren (JSON)"), unsaved = text.isNotBlank()) { close ->
        JsonSource(text, { text = it; error = null }, error)
        if (story != null) Notice(Violet) {
            Text(listOfNotNull(story.number, story.title).joinToString(" · "), style = Sb.type.label)
            Text("${story.acceptance.size + story.quality.size} ${t("criteria")}", style = Sb.type.small, color = Sb.colors.muted)
        }
        SbButton(t("Importeren"), {
            error = when {
                text.isBlank() -> t("Voer JSON in om te importeren.")
                parsed == null -> t("Ongeldig JSON-formaat. Controleer de syntax.")
                story == null -> t("minor.invalidStoryJson")
                else -> null
            }
            if (story != null) {
                val change = MinorChanges.createStory(sprintId, story.copy(orderIndex = null))
                minor.submit(change)
                close()
                change.newId?.let(onDone)
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
    }
}
