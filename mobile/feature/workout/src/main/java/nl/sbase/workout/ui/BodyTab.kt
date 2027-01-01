package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Ruler
import com.composables.icons.lucide.Trash2
import kotlin.math.abs
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
import nl.sbase.workout.BodyChart
import nl.sbase.workout.BodyField
import nl.sbase.workout.Measurement
import nl.sbase.workout.MeasurementPhoto
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.bmi
import nl.sbase.workout.fatMass
import nl.sbase.workout.label
import nl.sbase.workout.number
import nl.sbase.workout.shareOfWeight
import nl.sbase.workout.shown
import nl.sbase.workout.timePositions
import nl.sbase.workout.top
import nl.sbase.workout.value

@Composable
fun BodyTab(padding: PaddingValues, onNew: () -> Unit) {
    val state by rememberDoc(WorkoutDocs.measurements)
    val actions = rememberActions()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var photo by remember { mutableStateOf<MeasurementPhoto?>(null) }
    PullRefresh(state.refreshing, { actions.refresh(WorkoutDocs.measurements) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(state, { actions.refresh(WorkoutDocs.measurements) }) { all ->
            val logs = remember(all) { all.sortedByDescending { it.date } }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (logs.isEmpty()) item("empty") {
                    EmptyState(t("No measurements logged yet."), text = t("workout.app.bodyText"), icon = Lucide.Ruler) {
                        SbButton(t("New measurement"), onNew, kind = ButtonKind.Primary)
                    }
                }
                else {
                    item("latest") { Latest(logs) }
                    item("chart") { BodyChartCard(logs) }
                    item("book") { SectionTitle(t("Log book"), Modifier.padding(top = 6.dp)) }
                }
                items(logs, { it.measurementId }) { log ->
                    LogCard(log, Modifier.animateItem(), { editing = log.measurementId }) { photo = it }
                }
            }
            editing?.let { id -> logs.firstOrNull { it.measurementId == id }?.let { MeasurementSheet(it) { editing = null } } }
        }
    }
    photo?.let { shown -> PhotoViewer(shown) { photo = null } }
}

@Composable
private fun Latest(logs: List<Measurement>) {
    val last = logs.first()
    fun before(value: (Measurement) -> Double?): Double? = logs.drop(1).firstNotNullOfOrNull(value)
    fun change(now: Double?, then: Double?, unit: String): String? =
        if (now == null || then == null || now == then) null else (if (now > then) "+" else "−") + number(abs(now - then), 1) + " $unit"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Columns {
            Tile(Modifier.weight(1f)) {
                Figure(
                    t("Weight"), last.weight?.let { number(it) } ?: "–", unit = "kg", color = Sb.colors.accent,
                    detail = change(last.weight, before { it.weight }, "kg") ?: Dates.day(last.date)?.let(Dates::medium),
                )
            }
            Tile(Modifier.weight(1f)) {
                Figure(t("Body Fat"), last.bodyFat?.let { number(it) } ?: "–", unit = "%", detail = last.fatMass?.let { "${number(it)} kg ${t("fat mass")}" } ?: t("No data"))
            }
        }
        Columns {
            Tile(Modifier.weight(1f)) {
                val share = last.skeletalMuscle?.let { mass -> last.weight?.takeIf { it > 0 }?.let { mass / it * 100 } }
                Figure(t("Skeletal Muscle"), last.skeletalMuscle?.let { number(it) } ?: "–", unit = "kg", detail = share?.let { "${number(it, 1)}%" } ?: t("No data"))
            }
            Tile(Modifier.weight(1f)) {
                Figure("BMI", last.bmi?.let { number(it, 1) } ?: "–", detail = "${logs.size} ${t(if (logs.size == 1) "measurement logged" else "measurements logged")}")
            }
        }
    }
}

@Composable
private fun BodyChartCard(logs: List<Measurement>) = SbCard {
    var chart by rememberSaveable { mutableStateOf(BodyChart.Weight) }
    var read by remember(chart) { mutableStateOf<Int?>(null) }
    val rows = remember(logs, chart) { logs.reversed().filter { log -> chart.lines.any { it(log) != null } } }
    Segmented(BodyChart.entries.map { it to t(it.label) }, chart, { chart = it })
    if (rows.isEmpty()) {
        Text(t("No data"), Modifier.padding(vertical = 24.dp), style = Sb.type.small, color = Sb.colors.muted)
        return@SbCard
    }
    fun day(index: Int) = Dates.day(rows[index].date)?.let(Dates::medium).orEmpty()
    fun text(line: Int, index: Int) = chart.lines[line](rows[index])?.let { "${number(it, 1)} ${chart.unit}".trim() } ?: "–"
    val at = (read ?: rows.lastIndex).coerceAtMost(rows.lastIndex)
    val colors = listOf(Sb.colors.accent, WorkoutColor)
    Text(day(at), Modifier.padding(top = 14.dp), style = Sb.type.small, color = Sb.colors.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        chart.lines.indices.forEach { line ->
            Column {
                Text(text(line, at), style = Sb.type.heading, color = Sb.colors.text)
                if (chart.lines.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(colors[line], CircleShape))
                    Text(t(chart.names[line]), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
        }
    }
    ProgressChart(
        chart.lines.mapIndexed { line, value -> ChartLine(rows.map(value), colors[line], chart.names[line]) },
        remember(rows) { timePositions(rows.map { "${it.date}T12:00:00Z" }) },
        { index -> "${day(index)}: ${chart.lines.indices.joinToString { text(it, index) }}" }, Modifier.padding(top = 8.dp),
    ) { read = it }
    ChartDays(day(0), if (rows.size > 1) day(rows.lastIndex) else null)
}

@Composable
private fun LogCard(log: Measurement, modifier: Modifier, onEdit: () -> Unit, onPhoto: (MeasurementPhoto) -> Unit) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var adding by rememberSaveable { mutableStateOf(false) }
    val picker = rememberFilePicker { file -> actions.submit(*WorkoutChanges.addPhoto(log.measurementId, file).toTypedArray()) }
    SbCard(modifier, onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.day(log.date)?.let(Dates::medium).orEmpty(), Modifier.weight(1f), style = Sb.type.title)
            OverflowMenu(
                listOf(
                    MenuItem(t("app.edit"), Lucide.Pencil, onClick = onEdit),
                    MenuItem(t("Add photo"), Lucide.Camera) { adding = true },
                    MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                        confirm(t("Are you sure you want to delete this log?"), t("The measurement and its photos are permanently removed.")) {
                            actions.submit(WorkoutChanges.deleteMeasurement(log))
                        }
                    },
                ),
            )
        }
        val facts = listOfNotNull(
            log.weight?.let { t("Weight") to "${number(it)} kg" }, shareOfWeight(log.fatMass, log.bodyFat, log.weight)?.let { t("Body Fat") to it },
            shareOfWeight(log.skeletalMuscle, null, log.weight)?.let { t("Skeletal Muscle") to it }, log.bmi?.let { "BMI" to number(it, 1) },
            log.height?.let { t("Height") to "${number(it)} cm" },
        ) + BodyField.circumferences.mapNotNull { field -> field.value(log)?.let { t(field.label) to "${number(it)} cm" } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, value) in facts) Column {
                Text(name, style = Sb.type.tiny, color = Sb.colors.muted)
                Text(value, style = Sb.type.label)
            }
        }
        if (log.photos.isNotEmpty()) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (photo in log.photos) SbImage(
                photo.filePath, t("Measurement photo"),
                Modifier.size(76.dp, 96.dp).tap(shape = RoundedCornerShape(16.dp)) { onPhoto(photo) }.background(Sb.colors.raised),
            )
        }
    }
    if (adding) FileSourceSheet(picker, { adding = false })
}
