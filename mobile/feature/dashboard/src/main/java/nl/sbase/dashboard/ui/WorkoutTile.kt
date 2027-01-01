package nl.sbase.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import java.time.LocalDate
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.WeekDay
import nl.sbase.dashboard.WorkoutGlance
import nl.sbase.dashboard.dayKind
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportIcons
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.ui.DayMark
import nl.sbase.workout.ui.rememberWorkoutStarter
import nl.sbase.workout.ui.workoutIcon

/** The week as dots, and everything that starts or logs something in one tap. */
@Composable
internal fun WorkoutTile(module: AppModule, look: TileLook, glance: WorkoutGlance, actions: TileActions) {
    val starter = rememberWorkoutStarter()
    val editing = look.editing
    val today = Dates.today()
    val week = glance.weekOf(today)
    val large = look.size == TileSize.Large
    val small = look.size == TileSize.Small
    // With large letters the word no longer fits next to the sport; the triangle says the same.
    val wordless = LocalDensity.current.fontScale > 1.15f
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Header(module)
        Spacer(Modifier.weight(1f))
        WeekDots(week, glance, today, module.color, large, !editing, actions::sports)
        Spacer(Modifier.weight(1f))
        val quick: @Composable RowScope.() -> Unit = {
            Action(
                if (!small) t("Quick start") else if (wordless) null else t("dashboard.workout.startShort"), Lucide.Play, !editing, Modifier.weight(1f),
                label = t("Quick start"), fill = module.color, ink = INK,
                busy = starter.busy == 0L,
            ) { starter.start(null) }
        }
        if (large) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                quick()
                SportButton(glance, today, module.color, !editing, actions, Modifier.weight(1f), named = true)
            }
            for (template in glance.templates) Action(
                template.name, workoutIcon(template.shownIcon), !editing, Modifier.fillMaxWidth(), label = t("dashboard.workout.start", "name" to template.name),
                centered = false, tint = module.color, busy = starter.busy == template.templateId,
            ) { starter.start(template.templateId) }
        } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            quick()
            if (!small) for (template in glance.templates) Action(
                null, workoutIcon(template.shownIcon), !editing, label = t("dashboard.workout.start", "name" to template.name), tint = module.color,
                busy = starter.busy == template.templateId,
            ) { starter.start(template.templateId) }
            SportButton(glance, today, module.color, !editing, actions)
        }
    }
}

private val INK = Color(0xFF111111)

@Composable
private fun WeekDots(week: List<WeekDay>, glance: WorkoutGlance, today: LocalDate, color: Color, named: Boolean, enabled: Boolean, onOpen: () -> Unit) {
    val kinds = week.map { dayKind(it, glance) }
    val label = t(
        "dashboard.workout.weekLabel", "workouts" to kinds.count { it == DayKind.Workout || it == DayKind.Both },
        "sports" to kinds.count { it == DayKind.Sport || it == DayKind.Both },
    )
    Row(
        Modifier.fillMaxWidth().tap(enabled, shape = RoundedCornerShape(12.dp), onTap = onOpen).clearAndSetSemantics {
            contentDescription = label
            onClick {
                onOpen()
                enabled
            }
        }.heightIn(min = if (named) 52.dp else 34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        week.forEachIndexed { index, day ->
            val isToday = day.date == today.toString()
            Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
                DayMark(kinds[index], color)
                Text(
                    DAYS[index], style = Sb.type.tiny.copy(fontSize = if (named) 11.sp else 10.sp, lineHeight = 12.sp),
                    color = if (isToday) Sb.colors.text else Sb.colors.subtle,
                )
            }
        }
    }
}

private val DAYS = listOf("m", "d", "w", "d", "v", "z", "z")

/** Logs the last used sport for today; once that is done, or when there is none, it opens the sheet. */
@Composable
private fun SportButton(
    glance: WorkoutGlance, today: LocalDate, color: Color, enabled: Boolean, actions: TileActions, modifier: Modifier = Modifier, named: Boolean = false,
) {
    val submit = rememberActions()
    val haptics = rememberHaptics()
    val logged: Sport? = glance.sports.lastOrNull { it.date == today.toString() }?.let { glance.sport(it.sportId) }
    val sport = logged ?: glance.sport(glance.lastSportId)?.takeIf { !it.hidden }
    val label = when {
        logged != null -> t("dashboard.sport.loggedToday", "name" to logged.name)
        sport != null -> t("dashboard.sport.logToday", "name" to sport.name)
        else -> t("dashboard.sport.add")
    }
    Action(
        if (named) sport?.name ?: t("dashboard.sport.which") else null, sport?.let { SportIcons.of(it.icon) } ?: Lucide.Plus, enabled, modifier,
        label = label, tint = if (logged != null) INK else color, marked = if (logged != null) color else null,
    ) {
        if (logged != null || sport == null) actions.sports()
        else {
            haptics.confirm()
            submit.submit(WorkoutChanges.logSport(sport.sportId, sport.name, today))
        }
    }
}

/** [marked] fills a badge behind the icon and adds a check: this already happened today. */
@Composable
private fun Action(
    text: String?,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    label: String? = null,
    fill: Color = Color.White.copy(alpha = 0.08f),
    ink: Color = Sb.colors.text,
    tint: Color = ink,
    busy: Boolean = false,
    centered: Boolean = true,
    marked: Color? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.then(if (text == null) Modifier.width(48.dp) else Modifier).tap(enabled && !busy, shape = shape, onTap = onClick).background(fill)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = if (text == null) 0.dp else if (centered) 6.dp else 14.dp),
        Arrangement.spacedBy(9.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start), Alignment.CenterVertically,
    ) {
        when {
            busy -> CircularProgressIndicator(Modifier.size(18.dp), color = tint, strokeWidth = 2.dp)
            marked != null -> Box(Modifier.size(28.dp).background(marked, RoundedCornerShape(9.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(18.dp), tint = tint) }
            else -> Icon(icon, null, Modifier.size(19.dp), tint = tint)
        }
        if (text != null) Text(
            text, Modifier.weight(1f, fill = false), style = Sb.type.label.copy(fontSize = 14.sp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (marked != null && text != null) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = marked)
    }
}
