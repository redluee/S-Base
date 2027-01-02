package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Sb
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
import nl.sbase.core.ui.Tw

private const val EARLIER = 4

/** What was done with an exercise before, over a running workout. */
@Composable
fun ExerciseHistorySheet(name: String, onClose: () -> Unit) {
    val doc = WorkoutDocs.progress(name)
    val state by rememberDoc(doc)
    val actions = rememberActions()
    val equipment = state.data?.availableEquipments.orEmpty().filter { it != "none" }.joinToString(", ") { t(it) }
    SbSheet(onClose, title = name, caption = listOfNotNull(equipment.ifBlank { null }, t("History")).joinToString(" · ")) {
        Loaded(state, { actions.refresh(doc) }, skeleton = { Skeleton(Modifier.fillMaxWidth().height(220.dp)) }) { data ->
            val sessions = data.sessions.filter { it.sets.isNotEmpty() }
            if (sessions.isEmpty()) Text(
                t("No data yet for this exercise."), Modifier.fillMaxWidth().padding(vertical = 40.dp), style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center,
            )
            else Past(sessions)
        }
    }
}

@Composable
private fun Past(sessions: List<ProgressSession>) = Column {
    val main = mainMetric(sessions.flatMap { it.sets })
    val last = sessions.last()
    val earlier = sessions.dropLast(1).reversed()
    var all by rememberSaveable { mutableStateOf(false) }
    Section(first = true, gap = 8.dp) {
        val day = Dates.day(last.startedAt)
        Heading(t("Last time"), listOfNotNull(day?.let(Dates::short), daysAgo(day).ifEmpty { null }).joinToString(" · "), Sb.colors.accent)
        last.doneSets.forEachIndexed { index, set ->
            Row(
                Modifier.fillMaxWidth().background(Tw.white.copy(alpha = 0.05f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${index + 1}", Modifier.width(16.dp).alignByBaseline(), style = css(14, tabular = true), color = Sb.colors.muted)
                Text(formatSet(set), Modifier.weight(1f).alignByBaseline(), style = css(18, 500, tabular = true))
                set.rpe?.let { Text("RPE ${number(it)}", Modifier.alignByBaseline(), style = css(12), color = Sb.colors.muted) }
            }
        }
        if (last.volume > 0) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(t("Total volume"), Modifier.weight(1f).alignByBaseline(), style = css(14), color = Sb.colors.muted)
            Text("${volume(last.volume)} kg", Modifier.alignByBaseline(), style = css(18, 500, tabular = true))
        }
    }
    bestSet(sessions, main)?.let { best ->
        Section {
            Heading(t("Personal record"), Dates.day(best.startedAt)?.let(Dates::medium).orEmpty(), Sb.colors.text)
            Text(formatSet(best.set), style = css(24, 500, tabular = true))
        }
    }
    val values = remember(sessions) { sessions.map { it.top(main) } }
    if (sessions.size > 1 && values.any { it > 0 }) Section {
        fun day(index: Int) = Dates.day(sessions[index].startedAt)?.let(Dates::medium).orEmpty()
        fun text(index: Int) = formatMetric(values[index], main).joined()
        Heading(t(if (main == Metric.Reps) "Max reps" else main.headline), "${text(0)} → ${text(values.lastIndex)}")
        Column {
            ProgressChart(values, remember(sessions) { timePositions(sessions.map { it.startedAt }) }, { day(it) to text(it) })
            ChartDays(day(0), day(values.lastIndex))
        }
    }
    if (earlier.isNotEmpty()) Section {
        Heading(t("Earlier workouts"), if (earlier.any { it.volume > 0 }) t("Total volume") else "")
        Column {
            for (session in if (all) earlier else earlier.take(EARLIER)) Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Dates.day(session.startedAt)?.let(Dates::short).orEmpty(), Modifier.width(88.dp).alignByBaseline(), style = css(12, tabular = true), color = Sb.colors.muted)
                Text(session.doneSets.joinToString("   ") { formatSet(it).replace(' ', '\u00a0') }, Modifier.weight(1f).alignByBaseline(), style = css(14, tabular = true))
                if (session.volume > 0) Text("${volume(session.volume)} kg", Modifier.alignByBaseline(), style = css(14, 500, tabular = true))
            }
        }
        if (earlier.size > EARLIER) PillButton(
            if (all) t("Show less") else t("All sessions ({count})", "count" to sessions.size), { all = !all }, kind = PillKind.Ghost, padding = 0.dp, style = css(14, 500), ink = Sb.colors.accent,
        )
    }
}

@Composable
private fun Section(first: Boolean = false, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(Tw.white.copy(alpha = 0.08f)))
    Column(Modifier.padding(top = if (first) 12.dp else 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable
private fun Heading(text: String, detail: String, color: Color = Sb.colors.text) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(text, Modifier.weight(1f).alignByBaseline(), style = css(14, 600), color = color)
    Text(detail, Modifier.alignByBaseline(), style = css(12, tabular = true), color = Sb.colors.muted)
}
