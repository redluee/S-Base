package nl.sbase.todo

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Markdown
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Puts text on the clipboard. Newer Android versions show that themselves. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
    val context = LocalContext.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    return remember(context, notices) {
        { text ->
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(t("todo.title"), text))
            haptics.tick()
            if (android.os.Build.VERSION.SDK_INT < 33) notices.say(t("todo.copy.done"))
        }
    }
}

/** Notes are written by people and other apps, so their links go through the check of the app. */
@Composable
internal fun NoteText(source: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = Sb.colors.text) {
    val core = LocalCore.current
    val context = LocalContext.current
    val links = remember(core, context) { object : UriHandler { override fun openUri(uri: String) = core.files.browse(context, uri) } }
    CompositionLocalProvider(LocalUriHandler provides links) { Markdown(source, modifier, color = color) }
}

/** Light markdown; a tap shows the source to edit, and leaving the field shows the result again. */
@Composable
internal fun NotesField(task: TodoTask, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    val copy = rememberCopy()
    val focus = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    val draft = rememberDraft(task.notes, Unit, onSave = onSave)
    Column(modifier) {
        Row(Modifier.padding(start = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("todo.block.notes"), Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted)
            if (draft.text.isNotBlank()) Box(
                Modifier.tap { copy(draft.text) }.heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
            ) { Text(t("todo.copy.copy"), Modifier.semantics { contentDescription = t("todo.copy.copyNotes") }, style = Sb.type.label, color = Sb.colors.subtle) }
        }
        if (!editing) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = t("app.edit")) { editing = true }
                    .heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                if (draft.text.isBlank()) Text(t("todo.block.notesPlaceholder"), style = Sb.type.text, color = Sb.colors.subtle)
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
            textStyle = Sb.type.text.copy(color = Sb.colors.text), cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            decorationBox = { field ->
                Box(Modifier.background(Sb.colors.inset, RoundedCornerShape(12.dp)).heightIn(min = 110.dp).padding(12.dp)) { field() }
            },
        )
    }
}
