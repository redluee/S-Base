package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.X
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.parseTemplateJson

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
    val close = onClose
    SbModal(close) {
        Column(
            Modifier.widthIn(max = 448.dp).fillMaxWidth().clip(BoxShape).background(Sb.colors.surface).border(1.dp, SoftLine, BoxShape)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ModalHead(Lucide.Download, t("Import Template"), t("Paste JSON or upload a file"), close)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("JSON data"), Modifier.weight(1f), style = css(14, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SbIconButton(Lucide.ClipboardPaste, t("workout.app.paste"), {
                        scope.launch { clipboard.getClipEntry()?.clipData?.getItemAt(0)?.coerceToText(core.context)?.let { text = it.toString() } }
                    }, tint = Sb.colors.accent, size = 44.dp, iconSize = 14.dp)
                    TextLink(t("Select JSON file"), Lucide.Upload) { picker.file(arrayOf("application/json", "text/*", "application/octet-stream")) }
                }
                SbField(
                    text, { text = it }, t("JSON data"), error = problem, showLabel = false, singleLine = false, minLines = 6, maxLines = 6,
                    textStyle = Sb.type.mono.copy(fontSize = 12.sp, lineHeight = 18.sp),
                )
            }
            if (template != null) Column(
                Modifier.fillMaxWidth().background(Sb.colors.accent.copy(alpha = 0.05f), RoundedCornerShape(12.dp)).border(1.dp, Sb.colors.accent.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.CircleCheck, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                    Text(template.name, Modifier.weight(1f), style = css(14, 600), color = Sb.colors.accent)
                    Text(exerciseCount(template.exercises.size), style = css(12), color = Sb.colors.muted)
                }
                for (exercise in template.exercises) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(exercise.exerciseName, Modifier.weight(1f).alignByBaseline(), style = css(12))
                    Text(planned(exercise), Modifier.alignByBaseline(), style = css(12, tabular = true), color = Sb.colors.muted)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SbButton(t("Cancel"), close, kind = ButtonKind.Outline)
                SbButton(t("Import"), {
                    val id = Ids.next()
                    actions.submit(WorkoutChanges.createTemplate(template!!.copy(templateId = id), id))
                    close()
                    navigate("/workouts/t/$id")
                }, kind = ButtonKind.Primary, enabled = template != null)
            }
        }
    }
}

@Composable
private fun TextLink(text: String, icon: ImageVector, onTap: () -> Unit) = Row(
    Modifier.tap(shape = CircleShape, onTap = onTap).heightIn(min = 44.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(12.dp), tint = Sb.colors.accent)
    Text(text, style = css(12, 500), color = Sb.colors.accent, maxLines = 1)
}

/** An icon on a tile, a title, a line under it and a cross. */
@Composable
internal fun ModalHead(icon: ImageVector, title: String, text: String?, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(44.dp).background(Sb.colors.accent.copy(alpha = 0.1f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = Sb.colors.accent)
    }
    Column(Modifier.weight(1f)) {
        Text(title, Modifier.semantics { heading() }, style = css(18, 600))
        if (text != null) Text(text, style = css(12), color = Sb.colors.muted)
    }
    SbIconButton(Lucide.X, t("app.close"), onClose, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
}
