package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.SessionItem
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.historyDate
import nl.sbase.workout.searchable
import nl.sbase.workout.sessionDuration
import nl.sbase.workout.volume

/** Finds a workout by its name, its notes and its date, such as "3 maart" or "2026-03-03". */
internal fun matches(session: SessionItem, query: String): Boolean {
    val wanted = searchable(query)
    if (wanted.isEmpty()) return true
    val day = Dates.day(session.startedAt)
    val texts = listOfNotNull(session.name, session.notes, day?.toString(), day?.let(Dates::medium), day?.let(Dates::long))
    return texts.any { wanted in searchable(it) }
}

@Composable
fun HistoryTab(padding: PaddingValues) {
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val actions = rememberActions()
    var query by rememberSaveable { mutableStateOf("") }
    PullRefresh(sessions.refreshing, { actions.refresh(WorkoutDocs.sessions) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(sessions, { actions.refresh(WorkoutDocs.sessions) }) { all ->
            val finished = remember(all) { all.filter { !it.isActive } }
            val found = remember(finished, query) { finished.filter { matches(it, query) } }
            val months = remember(found) { found.groupBy { session -> Dates.day(session.startedAt)?.let(Dates::month).orEmpty() } }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (finished.isNotEmpty()) item("search") { SearchField(query, { query = it }, t("workout.app.searchHistory")) }
                if (found.isEmpty()) item("empty") {
                    EmptyState(
                        t(if (query.isBlank()) "No workouts yet. Start your first one." else "workout.app.nothingFound"), icon = Lucide.History,
                    )
                }
                for ((month, rows) in months) {
                    item("m$month") {
                        Row(Modifier.padding(start = 4.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(month.replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted)
                            Text("${rows.size}", style = Sb.type.label, color = Sb.colors.subtle)
                        }
                    }
                    items(rows, { it.sessionId }) { SummaryCard(it, historyDate(it.startedAt), Modifier.animateItem()) }
                }
            }
        }
    }
}

/** One finished workout in short. Opens it. */
@Composable
fun SummaryCard(session: SessionItem, date: String, modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    SbCard(modifier, onClick = { navigate("/workouts/history/${session.sessionId}") }, padding = PaddingValues(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkoutBadge(session.shownIcon)
            Column(Modifier.weight(1f)) {
                Text(session.name ?: t("Workout Session"), style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(date, style = Sb.type.small, color = Sb.colors.muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (session.volume > 0) Text("${volume(session.volume)} kg", style = Sb.type.number.copy(fontSize = Sb.type.text.fontSize))
                Text(sessionDuration(session.activeSeconds()), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}
