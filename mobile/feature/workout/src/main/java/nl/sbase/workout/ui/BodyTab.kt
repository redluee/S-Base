package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.TrendingUp
import kotlin.Long
import kotlin.String
import kotlin.collections.List
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.BodyChart
import nl.sbase.workout.Measurement
import nl.sbase.workout.MeasurementPhoto
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.bmi
import nl.sbase.workout.fatMass
import nl.sbase.workout.label
import nl.sbase.workout.number
import nl.sbase.workout.shown
import nl.sbase.workout.top
import nl.sbase.workout.value

@Composable
fun BodyTab(padding: PaddingValues) {
    val state by rememberDoc(WorkoutDocs.measurements)
    val actions = rememberActions()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var photo by remember { mutableStateOf<MeasurementPhoto?>(null) }
    PullRefresh(state.refreshing, { actions.refresh(WorkoutDocs.measurements) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(state, { actions.refresh(WorkoutDocs.measurements) }) { all ->
            val logs = remember(all) { all.sortedByDescending { it.date } }
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("latest") { Latest(logs) }
                item("chart") { BodyChartCard(logs) }
                item("book") {
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Log book"), style = css(14, 500), color = Sb.colors.muted)
                        PillButton(t("Meting"), { creating = true }, icon = Lucide.Plus)
                    }
                }
                if (logs.isEmpty()) item("empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Lucide.Scale, null, Modifier.size(48.dp), tint = Sb.colors.muted.copy(alpha = 0.2f))
                        Text(t("No measurements logged yet."), style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center)
                    }
                }
                items(logs, { it.measurementId }) { log -> LogCard(log, Modifier.animateItem(), { editing = log.measurementId }) { photo = it } }
            }
            if (creating) MeasurementSheet(null) { creating = false }
            editing?.let { id -> logs.firstOrNull { it.measurementId == id }?.let { MeasurementSheet(it) { editing = null } } }
        }
    }
    photo?.let { shown -> PhotoViewer(shown) { photo = null } }
}

@Composable
private fun Latest(logs: List<Measurement>) {
    val last = logs.firstOrNull()
    val none = t("No data")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Columns {
            Summary(Modifier.weight(1f), t("Weight"), last?.weight?.let { "${number(it)} kg" }, last?.let { Dates.day(it.date)?.let(Dates::medium) } ?: none, Sb.colors.accent)
            Summary(Modifier.weight(1f), t("Body Fat"), last?.bodyFat?.let { "${number(it)}%" }, last?.fatMass?.let { "${number(it)} kg ${t("fat mass")}" } ?: none)
        }
        Columns {
            val share = last?.skeletalMuscle?.let { mass -> last.weight?.takeIf { it > 0 }?.let { mass / it * 100 } }
            Summary(Modifier.weight(1f), t("Skeletal Muscle"), last?.skeletalMuscle?.let { "${number(it)} kg" }, share?.let { "${number(it, 1)}%" } ?: none)
            Summary(Modifier.weight(1f), "BMI", last?.bmi?.let { number(it, 1) }, "${logs.size} ${t(if (logs.size == 1) "measurement logged" else "measurements logged")}")
        }
    }
}

@Composable
private fun Summary(modifier: Modifier, label: String, value: String?, detail: String, color: Color = Sb.colors.text) =
    RoundCard(modifier.fillMaxHeight().heightIn(min = 100.dp), gap = 4.dp) {
        Text(label.uppercase(), style = css(12, 500), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value ?: "--", style = css(24, 500, tabular = true), color = if (value == null) Sb.colors.text else color, maxLines = 1)
        Text(detail, style = css(12, tabular = true), color = Sb.colors.muted)
    }

@Composable
private fun BodyChartCard(logs: List<Measurement>) = Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    var chart by rememberSaveable { mutableStateOf(BodyChart.Weight) }
    val rows = remember(logs, chart) { logs.reversed().filter { log -> chart.lines.any { it(log) != null } } }
    Text(t("Statistics & Progress"), style = css(14, 500), color = Sb.colors.muted)
    Row { for (item in BodyChart.entries) ChoicePill(t(item.label), item == chart, { chart = item }, size = 12) }
    RoundCard(padding = PaddingValues(20.dp), gap = 16.dp) {
        if (rows.size < 2) Column(
            Modifier.fillMaxWidth().height(216.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Lucide.TrendingUp, null, Modifier.size(32.dp), tint = Sb.colors.muted.copy(alpha = 0.3f))
            Text(t("Not enough data to draw chart"), style = css(14), color = Sb.colors.muted)
        }
        else {
            val colors = listOf(Sb.colors.accent, Tw.amber500)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    chart.names.forEachIndexed { line, name ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(colors[line], CircleShape))
                            Text(t(name) + if (chart.unit == "kg") " (kg)" else if (chart.unit == "%") " (%)" else "", style = css(12, 600), color = if (line == 0) colors[0] else Tw.amber400)
                        }
                    }
                }
                fun day(row: Measurement) = Dates.day(row.date)?.let(Dates::medium).orEmpty()
                Text("${day(rows.first())} ${t("up to and including")} ${day(rows.last())}", style = css(12, 500, tabular = true), color = Sb.colors.muted)
            }
            BodyLines(chart, rows, colors)
        }
    }
}
