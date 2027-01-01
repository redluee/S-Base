package nl.sbase.todo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

/** What was typed stays when the sheet is closed by accident, for as long as the app lives. */
private object Unfinished {
    var owner: String? = null
    var text = ""
}

/**
 * Adds tasks, one after another: Enter saves and leaves the field ready for the next. Works everywhere in the app.
 * [filter] is what the list shows now; a new task starts with the same category and project.
 */
@Composable
fun TodoQuickAddSheet(onClose: () -> Unit, initialText: String = "", filter: TodoFilter = TodoFilter.All) {
    SbSheet(onClose) { TodoQuickAdd(initialText, filter) }
}

/** The contents of the sheet, for screens with their own container. */
@Composable
fun TodoQuickAdd(initialText: String = "", filter: TodoFilter = TodoFilter.All) {
    val owner = LocalCore.current.session.owner
    val state by rememberDoc(TodoDocs.snapshot)
    val data = state.data ?: TodoSnapshot()
    val actions = rememberTodoActions()
    val haptics = rememberHaptics()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val kept = Unfinished.text.takeIf { Unfinished.owner == owner }.orEmpty()
        val start = initialText.ifBlank { kept }.let { if (normalizeTitle(it).length <= TITLE_MAX) normalizeTitle(it) else it.trim() }
        mutableStateOf(TextFieldValue(start, TextRange(start.length)))
    }
    var chosen by remember { mutableStateOf<Selection?>(null) }
    val selection = chosen ?: preselection(filter, data)
    var dueDate by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }

    fun type(next: TextFieldValue) {
        field = next
        Unfinished.owner = owner
        Unfinished.text = next.text
    }

    fun submit() {
        val title = normalizeTitle(field.text)
        if (title.isEmpty()) return
        actions.create(field.text, selection, dueDate)
        haptics.confirm()
        added = title
        dueDate = null
        picking = false
        type(TextFieldValue(""))
    }

    LaunchedEffect(Unit) {
        // The sheet has to be in its window before the keyboard can come along.
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(added) {
        if (added == null) return@LaunchedEffect
        delay(2_500)
        added = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            BasicTextField(
                field,
                { next ->
                    val enter = next.text.length == field.text.length + 1 && next.text.getOrNull(next.selection.start - 1) == '\n'
                    if (enter) submit() else if (next.text.length <= maxOf(TITLE_MAX, field.text.length)) type(next.copy(text = next.text.replace('\n', ' ')))
                    else if (next.text.length > field.text.length + 1) type(next)
                },
                Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = t("todo.add.placeholder") },
                textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = 17.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(Sb.colors.accent), maxLines = 6,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                decorationBox = { inner ->
                    Box(Modifier.heightIn(min = 52.dp).padding(vertical = 13.dp), contentAlignment = Alignment.CenterStart) {
                        if (field.text.isEmpty()) Text(t("todo.add.placeholder"), style = Sb.type.text.copy(fontSize = 17.sp, lineHeight = 24.sp), color = Sb.colors.subtle)
                        inner()
                    }
                },
            )
            Row(Modifier.padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DueButton(dueDate, { picking = !picking })
                val ready = field.text.isNotBlank()
                SbIconButton(
                    Lucide.ArrowUp, t("todo.add"), ::submit, enabled = ready, iconSize = 21.dp,
                    tint = if (ready) Sb.colors.onAccent else Sb.colors.muted, fill = if (ready) Sb.colors.accent else Sb.colors.raised,
                )
            }
        }
        DueChoices(picking, dueDate, {
            dueDate = it
            picking = false
        })
        CategoryStrip(
            data.categories.filter { !it.isSystem }, data.projects, selection, { chosen = it }, padding = PaddingValues(0.dp),
        )
        val long = normalizeTitle(field.text).length > TITLE_MAX
        AnimatedContent(
            if (long) t("todo.add.longText") else added,
            transitionSpec = { slideInVertically { it / 2 } + fadeIn() togetherWith fadeOut() }, label = "added",
        ) { text ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 22.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (text != null) {
                    if (!long) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = Sb.colors.accent)
                    Text(text, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
