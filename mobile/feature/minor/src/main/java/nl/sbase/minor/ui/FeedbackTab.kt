package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.minor.Feedback
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.SprintFull
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions

@Composable
internal fun FeedbackTab(sprint: SprintFull, padding: PaddingValues) {
    val minor = rememberMinorActions()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("head") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Show & Grow Feedbackregels"), Modifier.weight(1f), style = Sb.type.title)
                SbButton(t("app.add"), { adding = true }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
            }
        }
        if (sprint.feedback.isEmpty()) item("empty") {
            EmptyState(t("Geen feedbackregels ingevuld."), text = t("minor.feedbackEmpty"), icon = Lucide.MessageSquare) {
                SbButton(t("minor.feedbackAdd"), { adding = true }, kind = ButtonKind.Primary, icon = Lucide.Plus)
            }
        }
        items(sprint.feedback, { it.id }) { item ->
            SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("app.delete")) { minor.delete(sprint.id, item) }) {
                SbCard(onClick = { editing = item.id }) {
                    Row {
                        Text(item.fromWhom, Modifier.weight(1f), style = Sb.type.title)
                        Text(day(item.date), style = Sb.type.small, color = Sb.colors.muted)
                    }
                    Text(item.feedback, Modifier.padding(top = 6.dp), style = Sb.type.text)
                    Label(t("Jouw actie"), Modifier.padding(top = 10.dp))
                    Text(item.action, style = Sb.type.text, color = Sb.colors.muted)
                }
            }
        }
    }
    if (adding) FeedbackForm(sprint.id, null) { adding = false }
    sprint.feedback.firstOrNull { it.id == editing }?.let { FeedbackForm(sprint.id, it) { editing = null } }
}

@Composable
private fun FeedbackForm(sprintId: Long, item: Feedback?, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val first = item ?: Feedback(0, iso())
    var date: LocalDate by rememberSaveable { mutableStateOf(Dates.day(first.date) ?: Dates.today()) }
    var from by rememberSaveable { mutableStateOf(first.fromWhom) }
    var text by rememberSaveable { mutableStateOf(first.feedback) }
    var action by rememberSaveable { mutableStateOf(first.action) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val next = first.copy(date = iso(date), fromWhom = from.trim(), feedback = text.trim(), action = action.trim())
    fun error(value: String) = if (tried && value.isBlank()) t("minor.required") else null
    SbSheet(onClose, title = t(if (item == null) "minor.feedbackAdd" else "minor.feedbackEdit"), unsaved = next != first) { close ->
        SbField(
            from, { from = it }, t("Van wie"), Modifier.fillMaxWidth(), error = error(from),
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        SbField(
            text, { text = it }, t("Feedback"), Modifier.fillMaxWidth(), error = error(text), singleLine = false, minLines = 3, maxLines = 10,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        SbField(
            action, { action = it }, t("Jouw actie"), Modifier.fillMaxWidth(), error = error(action), singleLine = false, minLines = 2, maxLines = 10,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        DayField(date, { if (it != null) date = it }, t("Datum"), Modifier.fillMaxWidth())
        SbButton(t("app.save"), {
            tried = true
            if (next.fromWhom.isNotEmpty() && next.feedback.isNotEmpty() && next.action.isNotEmpty()) {
                minor.submit(if (item == null) MinorChanges.createFeedback(sprintId, next) else MinorChanges.updateFeedback(next))
                close()
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        if (item != null) SbButton(t("app.delete"), { minor.delete(sprintId, item); close() }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}
