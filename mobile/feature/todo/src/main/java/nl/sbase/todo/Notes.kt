package nl.sbase.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb

/** Light markdown; a tap shows the source to edit, and leaving the field shows the result again. `todo/notes-field.tsx` */
@Composable
internal fun NotesField(task: TodoTask, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    val draft = rememberDraft(task.notes, Unit, onSave = onSave)
    val shape = RoundedCornerShape(10.dp)
    val style = Sb.type.text.copy(color = Sb.colors.text, lineHeight = 1.625.em)
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("todo.block.notes"), Modifier.weight(1f).padding(horizontal = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
            if (draft.text.isNotBlank()) CopyButton(t("todo.copy.copyNotes")) { draft.text }
        }
        if (!editing) {
            Box(
                Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("app.edit")) { editing = true }
                    .heightIn(min = 44.dp).padding(12.dp),
            ) {
                if (draft.text.isBlank()) Text(t("todo.block.notesPlaceholder"), style = Sb.type.text, color = Sb.colors.muted)
                else NoteText(draft.text)
            }
            return
        }
        LaunchedEffect(Unit) {
            draft.field = draft.field.copy(selection = TextRange(draft.text.length))
            focus.requestFocus()
        }
        var wasFocused by remember { mutableStateOf(false) }
        BasicTextField(
            draft.field,
            { next ->
                val typed = next.text.length == draft.text.length + 1
                val listed = if (typed) continueList(next.text, next.selection.start) else null
                if (next.text.length <= NOTES_MAX) draft.field = listed?.let { (text, at) -> TextFieldValue(text, TextRange(at)) } ?: next
            },
            Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged {
                draft.focus(it.isFocused)
                if (wasFocused && !it.isFocused) editing = false
                wasFocused = it.isFocused
            }.semantics { contentDescription = t("todo.block.notes") },
            textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            decorationBox = { field ->
                Box(Modifier.background(Sb.colors.text.copy(alpha = 0.06f), shape).border(2.dp, Sb.colors.accent, shape).heightIn(min = 96.dp).padding(12.dp)) {
                    if (draft.text.isEmpty()) Text(t("todo.block.notesPlaceholder"), style = style, color = Sb.colors.muted)
                    field()
                }
            },
        )
    }
}
