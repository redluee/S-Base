package nl.sbase.workout.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.BadgeCheck
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat2
import com.composables.icons.lucide.Timer
import kotlin.math.abs
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseProgress
import nl.sbase.workout.Metric
import nl.sbase.workout.ProgressRange
import nl.sbase.workout.ProgressSession
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.availableMetrics
import nl.sbase.workout.doneSets
import nl.sbase.workout.formatMetric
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
import nl.sbase.workout.weekdayDate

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
        actions = { SbIconButton(Lucide.GitMerge, t("Merge"), { merging = true }, Modifier.padding(end = 8.dp), tint = Sb.colors.accent, fill = Soft, size = 44.dp, iconSize = 16.dp) },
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
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("filters") {
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in ProgressRange.entries) ChoicePill(t(item.label), item == range, { range = item }, fill = Sb.colors.accent, ink = Tw.zinc950, idle = Soft)
                }
                if (used.size + (if (without) 1 else 0) > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePill(t("All"), equipment == null, { equipment = null }, size = 12, padding = 14.dp, fill = Color.White.copy(alpha = 0.15f), idle = Soft)
                    for (item in used + listOfNotNull(WITHOUT.takeIf { without }))
                        ChoicePill(t(item), equipment == item, { equipment = item }, size = 12, padding = 14.dp, fill = Color.White.copy(alpha = 0.15f), idle = Soft)
                }
            }
        }
        if (shown.isEmpty()) {
            item("empty") {
                Text(
                    t("No data yet for this exercise."), Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(32.dp)).padding(horizontal = 24.dp, vertical = 64.dp),
                    style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center,
                )
            }
            return@LazyColumn
        }
        item("chart") { ChartCard(shown, metrics, metric, Modifier.padding(bottom = 12.dp)) { chosen = it } }
        item("figures") { ProgressFigures(shown, main, metric) }
        item("recent") {
            SectionHeading(t("Recent sessions"), Modifier.padding(top = 20.dp).heightIn(min = 44.dp)) {
                if (recent.size > RECENT) PillButton(
                    if (all) t("Show less") else t("All sessions ({count})", "count" to recent.size), { all = !all }, kind = PillKind.Ghost, padding = 12.dp, style = css(14, 500), ink = Sb.colors.accent,
                )
            }
        }
        itemsIndexed(if (all) recent else recent.take(RECENT), { _, session -> session.sessionId }) { index, session ->
            RecentSession(session, main, index == 0, Modifier.animateItem()) { navigate("/workouts/history/${session.sessionId}") }
        }
    }
}

@Composable
private fun RecentSession(session: ProgressSession, main: Metric, first: Boolean, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().tap(shape = CardShape, scale = 0.985f, onTap = onOpen).background(Sb.colors.surface).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconBadge(if (first) Lucide.BadgeCheck else Lucide.History, size = 44.dp, tint = if (first) Sb.colors.accent else Sb.colors.muted)
    Column(Modifier.weight(1f)) {
        Text(Dates.day(session.startedAt)?.let(::weekdayDate).orEmpty(), style = css(16, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val sets = session.doneSets.size
        val about = listOfNotNull(session.sessionName, session.equipment?.takeIf { it.isNotBlank() && it != WITHOUT }?.let { t(it) }, "$sets ${t(if (sets == 1) "Set" else "Sets").lowercase()}")
        Text(about.joinToString(" • "), style = css(12), color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(formatMetric(session.top(main), main).joined(), style = css(16, 600, tabular = true), color = if (first) Sb.colors.accent else Sb.colors.text)
        Text(t(main.headline), style = css(11), color = Sb.colors.muted)
    }
}

@Composable
private fun ChartCard(sessions: List<ProgressSession>, metrics: List<Metric>, metric: Metric, modifier: Modifier, onMetric: (Metric) -> Unit) = Column(
    modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(32.dp)).border(1.dp, Soft, RoundedCornerShape(32.dp)).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
) {
    val summary = remember(sessions, metric) { progressSummary(sessions, metric) }
    fun day(index: Int) = Dates.day(sessions[index].startedAt)?.let(Dates::short).orEmpty()
    if (metrics.size > 1) Row(Modifier.padding(bottom = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (item in metrics) ChoicePill(t(item.tab), item == metric, { onMetric(item) }, fill = Color.White.copy(alpha = 0.15f), idle = Soft)
    }
    Text(t(metric.headline), style = css(12), color = Sb.colors.muted)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        val (value, unit) = formatMetric(summary.latest, metric)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(value, Modifier.alignByBaseline(), style = css(36, 500, tabular = true))
            if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline(), style = css(16), color = Sb.colors.muted)
        }
        if (summary.delta != 0.0) Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val up = summary.delta > 0
            val color = if (up) Sb.colors.accent else Sb.colors.muted
            Icon(if (up) Lucide.ArrowUp else Lucide.ArrowDown, null, Modifier.size(16.dp), tint = color)
            Text(formatMetric(abs(summary.delta), metric).joined(), style = css(14, 500, tabular = true), color = color)
        }
    }
    ProgressChart(
        summary.values, remember(sessions) { timePositions(sessions.map { it.startedAt }) }, { day(it) to formatMetric(summary.values[it], metric).joined() }, Modifier.padding(top = 8.dp),
    )
    ChartDays(day(0), if (sessions.size > 1) day(sessions.lastIndex) else null)
}

@Composable
private fun ProgressFigures(sessions: List<ProgressSession>, main: Metric, metric: Metric) {
    val summary = remember(sessions, metric) { progressSummary(sessions, metric) }
    val count = @Composable { modifier: Modifier -> StatCard(modifier, t("Sessions"), "${sessions.size}", icon = Lucide.History) }
    if (main != Metric.Weight) return Columns {
        if (main == Metric.Reps) StatCard(Modifier.weight(1f), t("Total reps"), "${summary.reps}", icon = Lucide.Repeat2)
        else StatCard(Modifier.weight(1f), t("Total duration"), minutesSeconds(summary.duration), icon = Lucide.Timer)
        count(Modifier.weight(1f))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Columns {
            StatCard(
                Modifier.weight(1f), t("Max session vol."), summary.peak?.let { volume(it.value) } ?: "–", "kg",
                summary.peak?.let { peak -> Dates.day(peak.startedAt)?.let { t("{date} peak", "date" to Dates.short(it)) } }, Lucide.Dumbbell, bright = true,
            )
            StatCard(Modifier.weight(1f), t("Completed reps"), "${summary.reps}", t("reps"), icon = Lucide.Repeat2)
        }
        Columns {
            StatCard(
                Modifier.weight(1f), t("Working weight"), summary.workingWeight?.let { number(it, 1) } ?: "–", "kg",
                summary.averageReps?.let { t("Avg {reps} reps/set", "reps" to number(it, 1)) }, Lucide.Hourglass,
            )
            count(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: String, unit: String? = null, hint: String? = null, icon: ImageVector, bright: Boolean = false) =
    RoundCard(modifier.fillMaxHeight().heightIn(min = 136.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Caption(label, Modifier.weight(1f), size = 11)
            Icon(icon, null, Modifier.size(20.dp), tint = Sb.colors.accent)
        }
        Box(Modifier.weight(1f))
        Column {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value, Modifier.alignByBaseline(), style = css(24, 500, tabular = true), maxLines = 1)
                if (unit != null) Text(unit, Modifier.alignByBaseline(), style = css(14), color = Sb.colors.muted)
            }
            if (hint != null) Text(hint, Modifier.padding(top = 4.dp), style = css(12), color = if (bright) Sb.colors.accent else Sb.colors.muted)
        }
    }
