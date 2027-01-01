package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trophy
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.Metric
import nl.sbase.workout.ProgressSession
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.bestSet
import nl.sbase.workout.daysAgo
import nl.sbase.workout.doneSets
import nl.sbase.workout.formatMetric
import nl.sbase.workout.formatSet
import nl.sbase.workout.joined
import nl.sbase.workout.mainMetric
import nl.sbase.workout.number
import nl.sbase.workout.timePositions
import nl.sbase.workout.top
import nl.sbase.workout.volume

private const val EARLIER = 4

/** What was done with an exercise before, over a running workout. */
@Composable
fun ExerciseHistorySheet(name: String, onClose: () -> Unit) {
    val doc = WorkoutDocs.progress(name)
    val state by rememberDoc(doc)
    val actions = rememberActions()
    SbSheet(onClose, title = name) {
        Loaded(state, { actions.refresh(doc) }, skeleton = { Skeleton(Modifier.fillMaxWidth().height(220.dp)) }) { data ->
            val sessions = data.sessions.filter { it.sets.isNotEmpty() }
            if (sessions.isEmpty()) EmptyState(t("No data yet for this exercise."), icon = Lucide.History)
            else Past(sessions)
        }
    }
}

@Composable
private fun Past(sessions: List<ProgressSession>) = Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    val main = mainMetric(sessions.flatMap { it.sets })
    val last = sessions.last()
    val earlier = sessions.dropLast(1).reversed()
    var all by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val day = Dates.day(last.startedAt)
        Heading(t("Last time"), listOfNotNull(day?.let(Dates::short), daysAgo(day).ifEmpty { null }).joinToString(" · "), Sb.colors.accent)
        last.doneSets.forEachIndexed { index, set ->
            Inset(padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", style = Sb.type.small, color = Sb.colors.muted)
                    Text(formatSet(set), Modifier.weight(1f), style = Sb.type.number)
                    set.rpe?.let { Text("RPE ${number(it)}", style = Sb.type.small, color = Sb.colors.muted) }
                }
            }
        }
        if (last.volume > 0) Heading(t("Total volume"), "${volume(last.volume)} kg", Sb.colors.muted)
    }
    bestSet(sessions, main)?.let { best ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Trophy, null, Modifier.size(22.dp), tint = WorkoutColor)
            Column(Modifier.weight(1f)) {
                Text(t("Personal record"), style = Sb.type.title)
                Text(Dates.day(best.startedAt)?.let(Dates::medium).orEmpty(), style = Sb.type.small, color = Sb.colors.muted)
            }
            Text(formatSet(best.set), style = Sb.type.heading)
        }
    }
    val values = remember(sessions) { sessions.map { it.top(main) } }
    if (sessions.size > 1 && values.any { it > 0 }) Column {
        var read by remember { mutableStateOf<Int?>(null) }
        fun day(index: Int) = Dates.day(sessions[index].startedAt)?.let(Dates::medium).orEmpty()
        fun text(index: Int) = formatMetric(values[index], main).joined()
        val label = t(if (main == Metric.Reps) "Max reps" else main.headline)
        Heading(label, read?.let { "${day(it)}: ${text(it)}" } ?: "${text(0)} → ${text(values.lastIndex)}")
        ProgressChart(
            listOf(ChartLine(values, Sb.colors.accent)), remember(sessions) { timePositions(sessions.map { it.startedAt }) }, { "${day(it)}: ${text(it)}" },
        ) { read = it }
        ChartDays(day(0), day(values.lastIndex))
    }
    if (earlier.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading(t("Earlier workouts"), if (earlier.any { it.volume > 0 }) t("Total volume") else "")
        for (session in if (all) earlier else earlier.take(EARLIER)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Dates.day(session.startedAt)?.let(Dates::short).orEmpty(), Modifier.width(88.dp).alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted)
            Text(session.doneSets.joinToString("   ") { formatSet(it).replace(' ', '\u00a0') }, Modifier.weight(1f).alignByBaseline(), style = Sb.type.small)
            if (session.volume > 0) Text("${volume(session.volume)} kg", Modifier.alignByBaseline(), style = Sb.type.label)
        }
        if (earlier.size > EARLIER) SbButton(
            if (all) t("Show less") else t("All sessions ({count})", "count" to sessions.size), { all = !all }, Modifier.fillMaxWidth(), ButtonKind.Ghost,
        )
    }
}

@Composable
private fun Heading(text: String, detail: String, color: Color = Sb.colors.text) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(text, Modifier.weight(1f).alignByBaseline(), style = Sb.type.label, color = color)
    Text(detail, Modifier.alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted)
}
