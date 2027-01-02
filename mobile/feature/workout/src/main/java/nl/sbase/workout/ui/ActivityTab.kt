package nl.sbase.workout.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings2
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.Map
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.workout.ActivityDay
import nl.sbase.workout.ActivityFilter
import nl.sbase.workout.ActivityHistory
import nl.sbase.workout.DayKind
import nl.sbase.workout.Rest
import nl.sbase.workout.SPORT_BACKDATE_DAYS
import nl.sbase.workout.SportIcons
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.byDay
import nl.sbase.workout.kindOf
import nl.sbase.workout.weekColumns
import nl.sbase.workout.weekStreaks
import nl.sbase.workout.weeklyCounts
import nl.sbase.workout.yearsWith
import nl.sbase.core.ui.Tw

@Composable
fun ActivityTab(padding: PaddingValues) {
    val state by rememberDoc(WorkoutDocs.activity)
    val actions = rememberActions()
    PullRefresh(state.refreshing, { actions.refresh(WorkoutDocs.activity) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(state, { actions.refresh(WorkoutDocs.activity) }) { ActivityPage(it, padding) }
    }
}

@Composable
private fun ActivityPage(history: ActivityHistory, padding: PaddingValues) {
    val today = Dates.today()
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var filter by remember { mutableStateOf<ActivityFilter>(ActivityFilter.All) }
    var picked by rememberSaveable { mutableStateOf(today.toString()) }
    var managing by rememberSaveable { mutableStateOf(false) }
    val days = remember(history) { history.byDay() }
    val columns = remember(year, today) { weekColumns(year, today) }
    val dates = remember(columns) { columns.flatten().filterNotNull() }
    val selected = LocalDate.parse(picked).coerceIn(dates.first(), dates.last())

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        item("figures") { Figures(days, dates, filter, today) }
        item("calendar") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeading(t("workout.activity.calendar"))
                    PeriodButton(year, yearsWith(days, today)) { year = it }
                }
                RoundCard(ring = null, gap = 16.dp) {
                    YearGrid(columns, selected, today, { kindOf(days[it], filter) }) { picked = it.toString() }
                    Legend(gap = 12.dp) { GridMark(it) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.line))
                    DayPanel(history, selected, days[selected], dates.first(), today, { picked = it.toString() }) { managing = true }
                }
            }
        }
        item("rhythm") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading(t("workout.activity.rhythm"), Modifier.heightIn(min = 44.dp)) {
                    if (filter != ActivityFilter.All) PillButton(
                        t("workout.activity.showAll"), { filter = ActivityFilter.All }, kind = PillKind.Ghost, padding = 12.dp, style = css(14, 500), ink = Sb.colors.muted,
                    )
                    SbIconButton(Lucide.Settings2, t("workout.sports.manage"), { managing = true }, fill = Soft, size = 44.dp, iconSize = 20.dp)
                }
                Rhythm(history, days, columns, filter) { filter = it }
            }
        }
    }
    if (managing) SportSheet({ managing = false }, manage = true)
}

@Composable
private fun Figures(days: Map<LocalDate, ActivityDay>, dates: List<LocalDate>, filter: ActivityFilter, today: LocalDate) {
    val (now, longest) = remember(days, filter, today) { weekStreaks(days, filter, today) }
    val within = dates.mapNotNull { days[it] }
    val workouts = if (filter is ActivityFilter.One) 0 else within.sumOf { it.workouts.size }
    val sports = if (filter == ActivityFilter.Workouts) 0 else within.sumOf { day -> day.sportIds.count { filter !is ActivityFilter.One || it == filter.sportId } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Columns {
            Count(Modifier.weight(1f), now, t("workout.activity.streak"), t("workout.activity.longest", "longest" to longest), Sb.colors.accent)
            Count(Modifier.weight(1f), within.count { kindOf(it, filter) != DayKind.Rest }, t("workout.activity.activeDays"))
        }
        Columns {
            Count(Modifier.weight(1f), workouts, t("Workouts"))
            Count(Modifier.weight(1f), sports, t("workout.activity.sportCount"))
        }
    }
}

@Composable
private fun Count(modifier: Modifier, value: Int, label: String, note: String? = null, color: Color = Sb.colors.text) = RoundCard(modifier.fillMaxHeight(), ring = null, gap = 4.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$value", Modifier.alignByBaseline(), style = css(24, 500, tabular = true), color = color)
        if (note != null) Text(note, Modifier.alignByBaseline(), style = css(12, tabular = true), color = Sb.colors.muted)
    }
    Text(label, style = css(12), color = Sb.colors.muted)
}

@Composable
private fun PeriodButton(year: Int?, years: List<Int>, onPick: (Int?) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.tap(shape = CircleShape) { open = true }.background(Soft).height(44.dp).padding(start = 16.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(year?.toString() ?: t("workout.activity.recent"), style = css(16))
        Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Sb.colors.muted)
    }
    SbMenu(open, { open = false }, listOf(MenuItem(t("workout.activity.recent"), selected = year == null) { onPick(null) }) + years.map { MenuItem("$it", selected = it == year) { onPick(it) } })
}

/** What happened on one day. Up to a year back it can still be corrected. */
@Composable
private fun DayPanel(
    history: ActivityHistory, date: LocalDate, day: ActivityDay?, first: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit, onManage: () -> Unit,
) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val logged = day?.sportIds.orEmpty().toSet()
    val editable = ChronoUnit.DAYS.between(date, today) in 0..SPORT_BACKDATE_DAYS
    val sports = history.sports.filter { it.sportId in logged || (editable && !it.hidden) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SbIconButton(Lucide.ChevronLeft, t("workout.activity.previousDay"), { onSelect(date.minusDays(1)) }, enabled = date > first, fill = Soft, size = 44.dp, iconSize = 16.dp)
            Text("${Dates.long(date)} ${date.year}".replaceFirstChar(Char::uppercase), Modifier.weight(1f).padding(horizontal = 8.dp), style = css(16, 500), textAlign = TextAlign.Center)
            SbIconButton(Lucide.ChevronRight, t("workout.activity.nextDay"), { onSelect(date.plusDays(1)) }, enabled = date < today, fill = Soft, size = 44.dp, iconSize = 16.dp)
        }
        for (workout in day?.workouts.orEmpty()) Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(12.dp), scale = 0.985f) { navigate("/workouts/history/${workout.sessionId}") }
                .background(Tw.white.copy(alpha = 0.07f)).heightIn(min = 44.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Dumbbell, null, Modifier.size(20.dp), tint = Sb.colors.accent)
            Text(workout.name ?: t("dashboard.sport.workout"), Modifier.weight(1f), style = css(14, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        }
        if (editable) SportToggles(sports, logged, false, onManage, color = Sb.colors.accent) { sport, on ->
            actions.submit(if (on) WorkoutChanges.logSport(sport.sportId, sport.name, date) else WorkoutChanges.unlogSport(sport.sportId, sport.name, date))
        }
        else if (sports.isNotEmpty()) for (sport in sports) Row(
            Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SportIcons.of(sport.icon), null, Modifier.size(20.dp), tint = Sb.colors.accent)
            Text(sport.name, style = css(14, 500))
        }
        else if (day == null) Text(t("workout.activity.nothing"), Modifier.fillMaxWidth(), style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
}

private class Lane(val filter: ActivityFilter, val name: String, val icon: ImageVector, val weeks: List<Int>) {
    val total = weeks.sum()
}

private const val FULL_WEEK = 4f

/** A strip per activity with a bar per week, to see when a sport was in season. A tap filters the calendar. */
@Composable
private fun Rhythm(history: ActivityHistory, days: Map<LocalDate, ActivityDay>, columns: List<List<LocalDate?>>, filter: ActivityFilter, onFilter: (ActivityFilter) -> Unit) {
    val word = t("dashboard.sport.workout")
    val lanes = remember(history, columns, filter) {
        val all = listOf(Lane(ActivityFilter.Workouts, word, Lucide.Dumbbell, weeklyCounts(columns, days, ActivityFilter.Workouts))) +
            history.sports.map { sport -> ActivityFilter.One(sport.sportId).let { Lane(it, sport.name, SportIcons.of(sport.icon), weeklyCounts(columns, days, it)) } }
        all.filter { it.total > 0 || it.filter == filter }.sortedByDescending { it.total }
    }
    RoundCard(ring = null, padding = PaddingValues(8.dp), gap = 4.dp) {
        if (lanes.isEmpty()) Text(t("workout.activity.empty"), Modifier.padding(8.dp), style = css(14), color = Sb.colors.muted)
        for (lane in lanes) key(lane.name) {
            val on = lane.filter == filter
            val quick = tween<Float>(150, easing = Motion.InOut)
            val dim by animateFloatAsState(if (filter == ActivityFilter.All || on) 1f else 0.5f, quick, label = "lane")
            val fill by animateFloatAsState(if (on) 0.1f else 0f, quick, label = "laneFill")
            Column(
                Modifier.graphicsLayer { alpha = dim }.tap(shape = BoxShape, scale = 0.985f) { onFilter(if (on) ActivityFilter.All else lane.filter) }
                    .background(Tw.white.copy(alpha = fill)).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp).semantics { selected = on },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(lane.icon, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                    Text(lane.name, Modifier.weight(1f), style = css(14, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t(if (lane.total == 1) "workout.activity.day" else "workout.activity.days", "count" to lane.total), style = css(12, tabular = true), color = Sb.colors.muted)
                }
                Bars(lane.weeks, on)
            }
        }
    }
}

@Composable
private fun Bars(weeks: List<Int>, on: Boolean) {
    val color = if (on) Sb.colors.accent else Sb.colors.accent.copy(alpha = 0.6f)
    val none = SoftLine
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val step = size.width / weeks.size
        val width = (step - 1.dp.toPx()).coerceAtLeast(1f)
        weeks.forEachIndexed { index, count ->
            val height = if (count == 0) 2.dp.toPx() else size.height * (count / FULL_WEEK).coerceAtMost(1f)
            drawRoundRect(if (count == 0) none else color, Offset(index * step, size.height - height), Size(width, height), CornerRadius(1.dp.toPx()))
        }
    }
}
