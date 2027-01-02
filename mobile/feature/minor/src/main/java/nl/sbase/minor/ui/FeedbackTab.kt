package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.tap
import nl.sbase.minor.Feedback
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.SprintFull
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions

internal fun Page.feedback(sprint: SprintFull) {
    block("feedback") {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            TabHead(t("Show & Grow Feedbackregels"), t("Registreer ontvangen feedback van docenten en peers met jouw concrete actiepunten."))
            NewFeedback(sprint.id)
        }
    }
    val items = sprint.feedback
    if (items.isEmpty()) block("no-feedback") {
        Box(Modifier.slice(true, true).padding(32.dp), Alignment.Center) {
            Text(t("Geen feedbackregels ingevuld."), style = type(12).copy(fontStyle = FontStyle.Italic), color = LocalInk.current.zinc500)
        }
    }
    blocks(items, { "feedback:${it.id}" }, 0.dp, 24.dp, "feedback") { index, item ->
        val minor = rememberMinorActions()
        var editing by rememberSaveable { mutableStateOf(false) }
        val ink = LocalInk.current
        SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, ink.red400, t("app.delete")) { minor.delete(sprint.id, item) }, radius = 0.dp) {
            Column(
                Modifier.background(ink.background).slice(index == 0, index == items.lastIndex).tap(scale = 1f) { editing = true }.padding(16.dp), Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Flow(Modifier.weight(1f), 8.dp, 0.dp) {
                        Text(item.fromWhom, style = type(12, 600), color = ink.white)
                        Text(item.date, style = mono(11), color = ink.zinc400)
                    }
                    Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(sprint.id, item) }, tint = ink.zinc500)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Part(t("Feedback"), item.feedback, ink.zinc500, ink.zinc300)
                    Part(t("Jouw actie"), item.action, ink.brand, ink.zinc200)
                }
            }
        }
        if (editing) EditFeedback(sprint.id, item) { editing = false }
    }
}

@Composable
private fun Part(label: String, text: String, color: Color, tint: Color) = Column {
    Text(label.uppercase(), style = type(10, 700), color = color)
    Text(text, style = type(12), color = tint)
}

/** The title of a tab with a sentence below it, and its buttons next to or below that. */
@Composable
internal fun TabHead(title: String, text: String, modifier: Modifier = Modifier, buttons: (@Composable RowScope.() -> Unit)? = null) {
    Column(modifier) {
        Heading(title, size = 16)
        Text(text, Modifier.padding(top = 2.dp), style = type(12), color = LocalInk.current.zinc400)
        if (buttons != null) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), content = buttons)
    }
}

/** The fields of a line of feedback, in the card for a new one and in the window that changes one. */
private class FeedbackDraft(first: Feedback, saved: List<String>? = null) {
    var date by mutableStateOf(saved?.get(0) ?: first.date)
    var from by mutableStateOf(saved?.get(1) ?: first.fromWhom)
    var text by mutableStateOf(saved?.get(2) ?: first.feedback)
    var action by mutableStateOf(saved?.get(3) ?: first.action)
    var tried by mutableStateOf(false)

    fun next(item: Feedback) = item.copy(date = date, fromWhom = from.trim(), feedback = text.trim(), action = action.trim())
    fun isComplete(): Boolean {
        tried = true
        return listOf(from, text, action).none { it.isBlank() }
    }
    fun clear() {
        from = ""
        text = ""
        action = ""
        tried = false
    }
}

@Composable
private fun rememberDraft(first: Feedback) = rememberSaveable(
    saver = listSaver({ listOf(it.date, it.from, it.text, it.action) }, { FeedbackDraft(first, it) }),
) { FeedbackDraft(first) }

@Composable
private fun FeedbackFields(draft: FeedbackDraft, plus: @Composable () -> Unit = {}) {
    @Composable
    fun error(value: String) = if (draft.tried && value.isBlank()) t("minor.required") else null
    Day(Dates.day(draft.date), { draft.date = iso(it) }, t("Datum"))
    Field(
        draft.from, { draft.from = it }, t("Van wie"), placeholder = t("bijv. Docent Jan / Peer Lisa"), error = error(draft.from),
        keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    Field(draft.text, { draft.text = it }, t("Feedback"), placeholder = t("Wat was de opmerking?"), error = error(draft.text), maxLines = 10)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Field(draft.action, { draft.action = it }, t("Jouw actie"), Modifier.weight(1f), t("Wat ga je hiermee doen?"), error(draft.action), maxLines = 10)
        plus()
    }
}

@Composable
private fun NewFeedback(sprintId: Long) {
    val minor = rememberMinorActions()
    val focus = LocalFocusManager.current
    val first = remember { Feedback(0, iso()) }
    val draft = rememberDraft(first)
    Panel(gap = 12.dp) {
        Text(t("Feedbackregel toevoegen"), style = type(12, 700), color = LocalInk.current.zinc200)
        FeedbackFields(draft) {
            Push(null, {
                if (draft.isComplete()) {
                    minor.submit(MinorChanges.createFeedback(sprintId, draft.next(first)))
                    draft.clear()
                    focus.clearFocus()
                }
            }, look = Look.Brand, icon = Lucide.Plus, label = t("Toevoegen"))
        }
    }
}

@Composable
private fun EditFeedback(sprintId: Long, item: Feedback, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val draft = rememberDraft(item)
    Window(onClose, t("minor.feedbackEdit"), Lucide.Pen, unsaved = draft.next(item) != item, footer = {
        FormButtons(onClose, t("Opslaan"), {
            if (draft.isComplete()) {
                minor.submit(MinorChanges.updateFeedback(draft.next(item)))
                onClose()
            }
        }) { Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(sprintId, item); onClose() }, tint = LocalInk.current.red400) }
    }) { FeedbackFields(draft) }
}
