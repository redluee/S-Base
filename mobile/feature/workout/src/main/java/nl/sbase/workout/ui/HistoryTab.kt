package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.filter
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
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
fun HistoryTab(padding: PaddingValues, starter: WorkoutStarter) {
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val actions = rememberActions()
    var query by rememberSaveable { mutableStateOf("") }
    PullRefresh(sessions.refreshing, { actions.refresh(WorkoutDocs.sessions) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(sessions, { actions.refresh(WorkoutDocs.sessions) }, skeleton = { CardSkeleton(88.dp) }) { all ->
            val finished = remember(all) { all.filter { !it.isActive } }
            val found = remember(finished, query) { finished.filter { matches(it, query) } }
            val months = remember(found) { found.groupBy { session -> Dates.day(session.startedAt)?.let(Dates::month).orEmpty() }.toList() }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("quick") { QuickStart(starter, compact = true) }
                if (finished.isNotEmpty()) item("search") { SearchField(query, { query = it }, t("workout.app.searchHistory")) }
                if (found.isEmpty()) item("empty") {
                    RoundCard(ring = null, padding = PaddingValues(horizontal = 20.dp, vertical = 48.dp)) {
                        Text(
                            t(if (query.isBlank()) "No completed sessions yet." else "workout.app.nothingFound"), Modifier.fillMaxWidth(),
                            style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center,
                        )
                    }
                }
                for ((index, group) in months.withIndex()) {
                    val (month, rows) = group
                    if (index > 0) item("m$month") {
                        Row(Modifier.padding(start = 4.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(month.replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = css(12, 500), color = Sb.colors.muted)
                            Text("${rows.size}", style = css(12, 500), color = Sb.colors.muted)
                        }
                    }
                    items(rows, { it.sessionId }) { SummaryCard(it, historyDate(it.startedAt), Modifier.animateItem()) }
                }
            }
        }
    }
}

/** What stands in for cards while they load. */
@Composable
internal fun CardSkeleton(height: Dp = 72.dp, rows: Int = 6) = Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    repeat(rows) { Skeleton(Modifier.fillMaxWidth().height(height), 28.dp) }
}

/** `workout-summary-card.tsx`: one finished workout in short. Opens it. */
@Composable
fun SummaryCard(session: SessionItem, date: String, modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    Row(
        modifier.fillMaxWidth().tap(shape = CardShape, scale = 0.985f) { navigate("/workouts/history/${session.sessionId}") }
            .background(Sb.colors.surface).heightIn(min = 88.dp).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        WorkoutBadge(session.shownIcon)
        Column(Modifier.weight(1f)) {
            Text(session.name ?: t("Workout Session"), style = css(16, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val length = if (session.completedAt != null) sessionDuration(session.activeSeconds()) else null
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(date + if (length != null) " ·" else "", style = css(14, tabular = true), color = Sb.colors.muted)
                if (length != null) Text(length, style = css(14, tabular = true), color = Sb.colors.muted, maxLines = 1)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(volume(session.volume), Modifier.alignByBaseline(), style = css(24, 500, tabular = true, height = 30), color = Sb.colors.accent, maxLines = 1)
                Text("KG", Modifier.alignByBaseline(), style = css(12, 600), color = Sb.colors.muted)
            }
            Text(t("Total volume"), style = css(12), color = Sb.colors.muted, maxLines = 1)
        }
    }
}
