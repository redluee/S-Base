package nl.sbase.workout.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChartLine
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.Lucide
import kotlin.math.abs
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.ExerciseProgress
import nl.sbase.workout.Metric
import nl.sbase.workout.ProgressRange
import nl.sbase.workout.ProgressSession
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.availableMetrics
import nl.sbase.workout.doneSets
import nl.sbase.workout.formatMetric
import nl.sbase.workout.formatSet
import nl.sbase.workout.inRange
import nl.sbase.workout.joined
import nl.sbase.workout.label
import nl.sbase.workout.mainMetric
import nl.sbase.workout.minutesSeconds
import nl.sbase.workout.number
import nl.sbase.workout.progressSummary
import nl.sbase.workout.timePositions
import nl.sbase.workout.top
import nl.sbase.workout.value
import nl.sbase.workout.volume

private const val RECENT = 5
private const val WITHOUT = "none"

/** How one exercise develops: a chart, the figures and the workouts it was in. */
@Composable
fun ProgressScreen(name: String, equipment: String? = null) {
    val state by rememberDoc(WorkoutDocs.progress(name))
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    var merging by rememberSaveable { mutableStateOf(false) }
    SbScreen(
        state.data?.exerciseName?.ifBlank { null } ?: name,
        actions = { SbIconButton(Lucide.GitMerge, t("Merge"), { merging = true }, iconSize = 20.dp) },
    ) { padding ->
        Loaded(state, { actions.refresh(WorkoutDocs.progress(name)) }) { ProgressPage(it, equipment, padding) }
    }
    if (merging) MergeSheet(name, { merging = false }) { navigate("/workouts/exercises/${Uri.encode(it)}") }
}

@Composable
private fun ProgressPage(data: ExerciseProgress, firstEquipment: String?, padding: PaddingValues) {
    val navigate = LocalNavigate.current
    var range by rememberSaveable { mutableStateOf(ProgressRange.All) }
    var chosen by rememberSaveable { mutableStateOf(Metric.Volume) }
    var equipment by rememberSaveable { mutableStateOf(firstEquipment) }
    var all by rememberSaveable { mutableStateOf(false) }
    val used = remember(data) { (data.availableEquipments + data.sessions.mapNotNull { it.equipment }).filter { it.isNotBlank() && it != WITHOUT }.distinct().sorted() }
    val without = data.sessions.any { it.equipment.isNullOrBlank() || it.equipment == WITHOUT }
    val own = remember(data, equipment) {
        data.sessions.filter { session -> equipment == null || session.equipment == equipment || (equipment == WITHOUT && session.equipment.isNullOrBlank()) }
    }
    val shown = remember(own, range) { own.inRange(range) }
    val main = mainMetric(own.flatMap { it.sets })
    val metrics = availableMetrics(own)
    val metric = if (chosen in metrics) chosen else metrics.first()
    val recent = remember(shown) { shown.reversed() }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Segmented(ProgressRange.entries.map { it to t(it.label) }, range, { range = it })
                if (used.size + (if (without) 1 else 0) > 1) ChipRow(padding = PaddingValues(0.dp)) {
                    SbChip(t("All"), equipment == null, { equipment = null })
                    for (item in used + listOfNotNull(WITHOUT.takeIf { without })) SbChip(t(item), equipment == item, { equipment = item })
                }
            }
        }
        if (shown.isEmpty()) {
            item("empty") { EmptyState(t("No data yet for this exercise."), icon = Lucide.ChartLine) }
            return@LazyColumn
        }
        item("chart") { ChartCard(shown, metrics, metric) { chosen = it } }
        item("figures") { ProgressFigures(shown, main, metric) }
        item("recent") {
            SectionTitle(t("Recent sessions"), Modifier.padding(top = 6.dp)) {
                if (recent.size > RECENT) SbButton(
                    if (all) t("Show less") else t("All sessions ({count})", "count" to recent.size), { all = !all }, kind = ButtonKind.Ghost, compact = true,
                )
            }
        }
        items(if (all) recent else recent.take(RECENT), { it.sessionId }) { session ->
            SbCard(Modifier.animateItem(), onClick = { navigate("/workouts/history/${session.sessionId}") }, padding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Dates.day(session.startedAt)?.let(Dates::medium).orEmpty(), style = Sb.type.title)
                        val detail = listOfNotNull(session.sessionName, session.equipment?.takeIf { it != WITHOUT && used.size > 1 }?.let { t(it) })
                        if (detail.isNotEmpty()) Text(detail.joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatMetric(session.top(main), main).joined(), style = Sb.type.number)
                }
                Text(session.doneSets.joinToString("   ") { formatSet(it) }, Modifier.padding(top = 8.dp), style = Sb.type.small, color = Sb.colors.subtle)
            }
        }
    }
}

@Composable
private fun ChartCard(sessions: List<ProgressSession>, metrics: List<Metric>, metric: Metric, onMetric: (Metric) -> Unit) = SbCard {
    val summary = remember(sessions, metric) { progressSummary(sessions, metric) }
    var read by remember(sessions, metric) { mutableStateOf<Int?>(null) }
    fun day(index: Int) = Dates.day(sessions[index].startedAt)?.let(Dates::medium).orEmpty()
    if (metrics.size > 1) Segmented(metrics.map { it to t(it.tab) }, metric, onMetric, Modifier.padding(bottom = 16.dp))
    val index = read
    Text(if (index == null) t(metric.headline) else day(index), style = Sb.type.small, color = Sb.colors.muted)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val (value, unit) = formatMetric(if (index == null) summary.latest else summary.values[index], metric)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, Modifier.alignByBaseline(), style = Sb.type.number.copy(fontSize = 34.sp, lineHeight = 42.sp))
            if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline(), style = Sb.type.text, color = Sb.colors.muted)
        }
        if (summary.delta != 0.0 && index == null) {
            val up = summary.delta > 0
            Pill((if (up) "+" else "−") + formatMetric(abs(summary.delta), metric).joined(), color = if (up) Sb.colors.accent else Sb.colors.muted)
        }
    }
    ProgressChart(
        listOf(ChartLine(summary.values, Sb.colors.accent)), remember(sessions) { timePositions(sessions.map { it.startedAt }) },
        { "${day(it)}: ${formatMetric(summary.values[it], metric).joined()}" }, Modifier.padding(top = 8.dp),
    ) { read = it }
    ChartDays(day(0), if (sessions.size > 1) day(sessions.lastIndex) else null)
}

@Composable
private fun ProgressFigures(sessions: List<ProgressSession>, main: Metric, metric: Metric) {
    val summary = remember(sessions, metric) { progressSummary(sessions, metric) }
    val count = @Composable { modifier: Modifier -> Tile(modifier) { Figure(t("Sessions"), "${sessions.size}") } }
    if (main != Metric.Weight) return Columns {
        Tile(Modifier.weight(1f)) {
            if (main == Metric.Reps) Figure(t("Total reps"), "${summary.reps}") else Figure(t("Total duration"), minutesSeconds(summary.duration))
        }
        count(Modifier.weight(1f))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Columns {
            Tile(Modifier.weight(1f)) {
                Figure(
                    t("Max session vol."), summary.peak?.let { volume(it.value) } ?: "–", unit = "kg",
                    detail = summary.peak?.let { peak -> Dates.day(peak.startedAt)?.let { t("{date} peak", "date" to Dates.short(it)) } },
                )
            }
            Tile(Modifier.weight(1f)) { Figure(t("Completed reps"), "${summary.reps}") }
        }
        Columns {
            Tile(Modifier.weight(1f)) {
                Figure(
                    t("Working weight"), summary.workingWeight?.let { number(it, 1) } ?: "–", unit = "kg",
                    detail = summary.averageReps?.let { t("Avg {reps} reps/set", "reps" to number(it, 1)) },
                )
            }
            count(Modifier.weight(1f))
        }
    }
}
