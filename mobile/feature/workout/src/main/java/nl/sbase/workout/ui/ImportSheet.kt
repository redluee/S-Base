package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import java.io.File
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.FileJson
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.parseTemplateJson
import nl.sbase.workout.top

/** A template out of a file or out of pasted text. */
@Composable
fun ImportSheet(onClose: () -> Unit) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val (template, problem) = remember(text) { if (text.isBlank()) null to null else parseTemplateJson(text) }
    val picker = rememberFilePicker { file -> text = withContext(Dispatchers.IO) { File(core.store.uploads, file.token).readText() } }
    SbSheet(onClose, title = t("Import Template"), unsaved = text.isNotBlank()) { close ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("workout.app.paste"), {
                scope.launch { clipboard.getClipEntry()?.clipData?.getItemAt(0)?.coerceToText(core.context)?.let { text = it.toString() } }
            }, Modifier.weight(1f), icon = Lucide.ClipboardPaste)
            SbButton(t("workout.app.chooseFile"), { picker.file(arrayOf("application/json", "text/*", "application/octet-stream")) }, Modifier.weight(1f), icon = Lucide.FileJson)
        }
        SbField(text, { text = it }, t("JSON data"), error = problem, hint = t("Paste JSON or upload a file"), singleLine = false, minLines = 4, maxLines = 8)
        if (template != null) Inset {
            Text(template.name, style = Sb.type.title)
            Text(exerciseCount(template.exercises.size), style = Sb.type.small, color = Sb.colors.muted)
            for (exercise in template.exercises) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(exercise.exerciseName, Modifier.weight(1f).alignByBaseline(), style = Sb.type.small)
                Text(planned(exercise), Modifier.alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        SbButton(t("Import"), {
            val id = Ids.next()
            actions.submit(WorkoutChanges.createTemplate(template!!.copy(templateId = id), id))
            close()
            navigate("/workouts/t/$id")
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Check, enabled = template != null)
    }
}
