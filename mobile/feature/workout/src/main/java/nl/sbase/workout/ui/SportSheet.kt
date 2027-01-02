package nl.sbase.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import java.time.LocalDate
import kotlin.Long
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.flow.map
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.ActivityHistory
import nl.sbase.workout.DayKind
import nl.sbase.workout.Rest
import nl.sbase.workout.SPORT_NAME_LIMIT
import nl.sbase.workout.Sport
import nl.sbase.workout.SportIcons
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.byDay
import nl.sbase.workout.kindOf
import nl.sbase.core.ui.Accents

/**
 * Keeps track of sports for today or one of the days before, and changes the list of sports. Complete by itself, so the
 * dashboard can open it too. With [manage] it is only about the list.
 */
@Composable
fun SportSheet(onClose: () -> Unit, manage: Boolean = false, start: LocalDate = Dates.today()) {
    val state by rememberDoc(WorkoutDocs.activity)
    val history = state.data ?: ActivityHistory()
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var day by remember { mutableStateOf(start) }
    var editing by rememberSaveable { mutableStateOf(manage) }
    var form by remember { mutableStateOf<Sport?>(null) }
    val shown = form
    SbSheet(
        onClose, unsaved = shown != null,
        title = when {
            shown == null -> t(if (editing) "workout.sports.manage" else "dashboard.sport.add")
            shown.sportId == 0L -> t("workout.sports.new")
            else -> t("workout.sports.edit", "name" to shown.name)
        },
    ) {
        if (shown != null) SportForm(
            shown, history.visibleSports, { form = null },
            onRemove = {
                confirm(t("workout.sports.removeTitle", "name" to shown.name), t("workout.sports.removeText")) {
                    actions.submit(WorkoutChanges.removeSport(shown))
                    form = null
                }
            }.takeIf { shown.sportId != 0L },
        ) { sport ->
            actions.submit(if (sport.sportId == 0L) WorkoutChanges.createSport(sport.name, sport.icon) else WorkoutChanges.editSport(sport))
            form = null
        }
        else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val days = remember(history) { history.byDay() }
            if (!editing) Week(day, { kindOf(days[it]) }) { day = it }
            if (history.visibleSports.isEmpty()) Text(t("workout.sports.empty"), style = css(14), color = Sb.colors.muted)
            SportToggles(
                history.visibleSports, if (editing) emptySet() else days[day]?.sportIds.orEmpty().toSet(), editing, { form = Sport(0, "", "") },
            ) { sport, on ->
                if (editing) form = sport
                else actions.submit(if (on) WorkoutChanges.logSport(sport.sportId, sport.name, day) else WorkoutChanges.unlogSport(sport.sportId, sport.name, day))
            }
            if (!manage && history.visibleSports.isNotEmpty()) Box(
                Modifier.tap(shape = RoundedCornerShape(8.dp)) { editing = !editing }.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart,
            ) {
                Text(t(if (editing) "workout.sports.editDone" else "workout.sports.manage"), style = css(14).copy(textDecoration = TextDecoration.Underline), color = Sb.colors.muted)
            }
            if (!editing) Legend { DayMark(it) }
        }
    }
}

@Composable
private fun Week(day: LocalDate, kind: (LocalDate) -> DayKind, onPick: (LocalDate) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val haptics = rememberHaptics()
    val today = Dates.today()
    for (back in 6 downTo 0) {
        val date = today.minusDays(back.toLong())
        val on = date == day
        val quick = tween<Color>(150, easing = Motion.InOut)
        val fill by animateColorAsState(if (on) WorkoutColor else Tw.white.copy(alpha = 0.07f), quick, label = "day")
        val ink = if (on) Accents.inkOn(WorkoutColor) else Sb.colors.text
        Column(
            Modifier.weight(1f).tap(label = Dates.long(date), shape = RoundedCornerShape(12.dp)) {
                haptics.tick()
                onPick(date)
            }.background(fill).heightIn(min = 56.dp).padding(vertical = 6.dp).semantics { selected = on },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(Dates.weekday(date).take(2), style = css(12), color = if (on) ink else Sb.colors.muted)
            Text("${date.dayOfMonth}", style = css(14, 500, tabular = true), color = ink)
            DayMark(kind(date), if (on) ink else WorkoutColor)
        }
    }
}

/** A filled dot is a workout, a ring a sport, a filled ring both, a speck is rest. */
@Composable
fun DayMark(kind: DayKind, color: Color = WorkoutColor) = Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
    when (kind) {
        DayKind.Rest -> Box(Modifier.size(4.dp).background(Sb.colors.text.copy(alpha = 0.25f), CircleShape))
        DayKind.Workout -> Box(Modifier.size(10.dp).background(color, CircleShape))
        else -> Box(Modifier.size(12.dp).border(1.5.dp, color, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(if (kind == DayKind.Both) 6.dp else 4.dp).background(color, CircleShape))
        }
    }
}

@Composable
fun Legend(modifier: Modifier = Modifier, gap: Dp = 20.dp, mark: @Composable (DayKind) -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val names = mapOf(
            DayKind.Workout to t("dashboard.sport.workout"), DayKind.Sport to t("dashboard.sport.which"),
            DayKind.Both to "${t("dashboard.sport.workout")} + ${t("dashboard.sport.which")}", DayKind.Rest to t("dashboard.sport.rest"),
        )
        for ((kind, name) in names) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            mark(kind)
            Text(name, style = css(12), color = Sb.colors.muted)
        }
    }

/** The sports of the user as buttons that are on or off, with one to add another. */
@Composable
fun SportToggles(sports: List<Sport>, logged: Set<Long>, editing: Boolean, onAdd: () -> Unit, modifier: Modifier = Modifier, color: Color = WorkoutColor, onPick: (Sport, Boolean) -> Unit) {
    val haptics = rememberHaptics()
    val buttons: List<@Composable (Modifier) -> Unit> = sports.map { sport ->
        @Composable { place: Modifier ->
            val on = sport.sportId in logged
            SportButton(sport.name, SportIcons.of(sport.icon), on, color, place, editing = editing) {
                if (on) haptics.tick() else haptics.confirm()
                onPick(sport, !on)
            }
        }
    } + @Composable { place: Modifier -> SportButton(t("workout.sports.new"), Lucide.Plus, false, color, place, quiet = true, onTap = onAdd) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in buttons.chunked(2)) Columns(gap = 8.dp) {
            for (button in pair) button(Modifier.weight(1f))
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SportButton(name: String, icon: ImageVector, on: Boolean, color: Color, modifier: Modifier, quiet: Boolean = false, editing: Boolean = false, onTap: () -> Unit) {
    val fill by animateColorAsState(if (on) color else if (quiet) Color.Transparent else Tw.white.copy(alpha = 0.07f), tween(150, easing = Motion.InOut), label = "sport")
    val ink = if (on) Accents.inkOn(color) else if (quiet) Sb.colors.muted else Sb.colors.text
    Row(
        modifier.tap(shape = RoundedCornerShape(12.dp), onTap = onTap).background(fill).then(if (quiet) Modifier.dashed(Tw.white.copy(alpha = 0.25f), 12.dp) else Modifier)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp).semantics { selected = on },
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(name, Modifier.weight(1f), style = css(14, 500), color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (editing) Icon(Lucide.Pencil, null, Modifier.size(14.dp), tint = Sb.colors.muted)
    }
}

@Composable
private fun SportForm(sport: Sport, others: List<Sport>, onBack: () -> Unit, onRemove: (() -> Unit)?, onSave: (Sport) -> Unit) {
    var name by rememberSaveable { mutableStateOf(sport.name) }
    var icon by rememberSaveable { mutableStateOf(sport.icon) }
    val taken = others.any { it.sportId != sport.sportId && it.name.trim().equals(name.trim(), ignoreCase = true) }
    val ready = name.isNotBlank() && icon.isNotEmpty() && !taken
    fun save() {
        if (ready) onSave(sport.copy(name = name.trim(), icon = icon))
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LazyVerticalGrid(
            GridCells.Fixed(6), Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.34f).dp), contentPadding = PaddingValues(2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(SportIcons.keys) { key ->
                val on = key == icon
                Box(
                    Modifier.tap(shape = RoundedCornerShape(12.dp)) {
                        if (name.isBlank() || (icon.isNotEmpty() && name == t("workout.sportIcon.$icon"))) name = if (key == "other") "" else t("workout.sportIcon.$key")
                        icon = key
                    }.background(if (on) WorkoutColor else Tw.white.copy(alpha = 0.07f)).height(48.dp).semantics {
                        contentDescription = t("workout.sportIcon.$key")
                        selected = on
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(SportIcons.of(key), null, Modifier.size(24.dp), tint = if (on) Accents.inkOn(WorkoutColor) else Sb.colors.text) }
            }
        }
        SbField(
            name, { name = it.take(SPORT_NAME_LIMIT) }, t("workout.sports.name"), error = if (taken) t("workout.sportExists") else null,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onRemove != null) SbButton(t("Delete"), onRemove, kind = ButtonKind.Danger)
            Box(Modifier.weight(1f))
            SbButton(t("Cancel"), onBack, kind = ButtonKind.Outline)
            Box(
                Modifier.graphicsLayer { alpha = if (ready) 1f else 0.5f }.tap(enabled = ready, shape = RoundedCornerShape(Sb.colors.controlRadius), onTap = ::save).background(WorkoutColor)
                    .heightIn(min = 44.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(t("Save"), style = css(14, 500), color = Accents.inkOn(WorkoutColor)) }
        }
    }
}
