package nl.sbase.dashboard.ui

import nl.sbase.core.ui.Accents
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Zap
import java.time.LocalDate
import kotlin.math.sign
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.WorkoutGlance
import nl.sbase.dashboard.dayKind
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportIcons
import nl.sbase.workout.TemplateItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.ui.WorkoutStarter
import nl.sbase.workout.ui.rememberWorkoutStarter
import nl.sbase.workout.ui.workoutIcon

/** The week as dots, and everything that starts or logs something in one tap. */
@Composable
internal fun WorkoutTile(module: AppModule, look: TileLook, glance: WorkoutGlance, actions: TileActions) {
    val starter = rememberWorkoutStarter()
    val enabled = !look.editing
    val today = Dates.today()
    val gap = Arrangement.spacedBy(8.dp)
    val ink = Accents.inkOn(module.color)
    val dots: @Composable (Modifier) -> Unit = { WeekDots(glance, today, module.color, enabled, it, actions::sports) }
    val quick: @Composable (Modifier, Boolean) -> Unit = { modifier, stacked ->
        Action(modifier, t("Quick start"), t("Quick start"), Lucide.Zap, stacked, enabled, starter.busy == 0L, module.color, ink, ink) { starter.start(null) }
    }
    val sport: @Composable (Modifier, Shape) -> Unit = { modifier, shape -> SportButton(glance, today, module.color, enabled, actions, modifier, shape) }
    Column(Modifier.fillMaxSize().padding(PAD)) {
        when (look.size) {
            TileSize.Large, TileSize.Wide -> {
                val large = look.size == TileSize.Large
                Header(module, look.size) { dots(Modifier) }
                if (large) Column(Modifier.weight(1f).padding(top = 20.dp), gap) {
                    Row(Modifier.fillMaxWidth().weight(1f), gap) {
                        quick(Modifier.weight(1f).fillMaxHeight(), false)
                        sport(Modifier.width(44.dp).fillMaxHeight(), ROUNDED)
                    }
                    for (template in glance.templates) Start(template, Modifier.fillMaxWidth().weight(1f), false, enabled, starter, module.color)
                } else Row(Modifier.weight(1f).padding(top = 12.dp), gap) {
                    val each = Modifier.weight(1f).fillMaxHeight()
                    quick(Modifier.weight(0.85f).fillMaxHeight(), true)
                    sport(Modifier.width(44.dp).fillMaxHeight(), ROUNDED)
                    for (template in glance.templates) Start(template, each, true, enabled, starter, module.color)
                }
            }
            else -> {
                Header(module, look.size)
                Box(Modifier.weight(1f), Alignment.CenterStart) { dots(Modifier.offset(x = (-6).dp)) }
                Row(Modifier.fillMaxWidth(), gap, Alignment.CenterVertically) {
                    // With large letters the word no longer fits next to the sport; the sign says the same.
                    val word = if (LocalDensity.current.fontScale > 1.15f) null else t("dashboard.workout.startShort")
                    Pill(word, t("Quick start"), enabled, starter.busy == 0L, module.color, Modifier.weight(1f)) { starter.start(null) }
                    sport(Modifier.size(44.dp), CircleShape)
                }
            }
        }
    }
}

private val ROUNDED = RoundedCornerShape(18.dp)

@Composable
private fun Start(template: TemplateItem, modifier: Modifier, stacked: Boolean, enabled: Boolean, starter: WorkoutStarter, color: Color) = Action(
    modifier, template.name, t("dashboard.workout.start", "name" to template.name), workoutIcon(template.shownIcon), stacked, enabled, starter.busy == template.templateId,
    Tw.white.copy(alpha = 0.07f), Sb.colors.text, color,
) { starter.start(template.templateId) }

/** [stacked] has the sign above the name, for the narrow columns of a wide tile. */
@Composable
private fun Action(
    modifier: Modifier, text: String, label: String, icon: ImageVector, stacked: Boolean, enabled: Boolean, busy: Boolean, fill: Color, ink: Color, tint: Color, onClick: () -> Unit,
) {
    val shape = if (stacked) RoundedCornerShape(14.dp) else ROUNDED
    val sign: @Composable () -> Unit = { if (busy) Busy(tint) else Icon(icon, null, Modifier.size(18.dp), tint = tint) }
    val box = modifier.tap(enabled && !busy, shape = shape, onTap = onClick).background(fill).semantics { contentDescription = label }
    if (stacked) Column(box.padding(8.dp), Arrangement.SpaceBetween) {
        sign()
        Text(text, style = Sb.type.small.copy(lineHeight = 15.sp, fontWeight = FontWeight.Medium), color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
    } else Row(box.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        sign()
        Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pill(text: String?, label: String, enabled: Boolean, busy: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.height(44.dp).tap(enabled && !busy, shape = CircleShape, onTap = onClick).background(color).semantics { contentDescription = label },
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    val ink = Accents.inkOn(color)
    if (busy) Busy(ink) else Icon(Lucide.Zap, null, Modifier.size(18.dp), tint = ink)
    if (text != null) Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1)
}

/** `LoaderCircle` that turns once a second. */
@Composable
private fun Busy(color: Color) {
    val turn = rememberInfiniteTransition(label = "busy").animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "turn")
    Icon(Lucide.LoaderCircle, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn.value }, tint = color)
}

@Composable
private fun WeekDots(glance: WorkoutGlance, today: LocalDate, color: Color, enabled: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val week = glance.weekOf(today)
    val kinds = week.map { dayKind(it, glance) }
    val label = t(
        "dashboard.workout.weekLabel", "workouts" to kinds.count { it == DayKind.Workout || it == DayKind.Both },
        "sports" to kinds.count { it == DayKind.Sport || it == DayKind.Both },
    )
    Row(
        modifier.tap(enabled, shape = RoundedCornerShape(10.dp), onTap = onOpen).clearAndSetSemantics {
            contentDescription = label
            onClick {
                onOpen()
                enabled
            }
        }.height(44.dp).padding(horizontal = 6.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) { week.forEachIndexed { index, day -> Dot(kinds[index], day.date == today.toString(), color) } }
}

/** `week-dots.tsx`: a filled dot for a workout, a ring for a sport, both in one for both, and a speck for rest. */
@Composable
private fun Dot(kind: DayKind, isToday: Boolean, color: Color) {
    val rest = Tw.white
    Canvas(Modifier.size(12.dp)) {
        val line = 1.5.dp.toPx()
        fun ring(inner: Float) {
            drawCircle(color, (size.width - line) / 2, style = Stroke(line))
            drawCircle(color, inner.dp.toPx() / 2)
        }
        when (kind) {
            DayKind.Workout -> drawCircle(color, 5.dp.toPx())
            DayKind.Sport -> ring(4f)
            DayKind.Both -> ring(6f)
            DayKind.Rest -> if (isToday) drawCircle(rest.copy(alpha = 0.5f), 4.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            else drawCircle(rest.copy(alpha = 0.25f), 2.dp.toPx())
        }
    }
}

/** Logs the last used sport for today; once that is done, or when there is none, it opens the sheet. */
@Composable
private fun SportButton(glance: WorkoutGlance, today: LocalDate, color: Color, enabled: Boolean, actions: TileActions, modifier: Modifier, shape: Shape) {
    val submit = rememberActions()
    val haptics = rememberHaptics()
    val logged: Sport? = glance.sports.lastOrNull { it.date == today.toString() }?.let { glance.sport(it.sportId) }
    val sport = logged ?: glance.sport(glance.lastSportId)?.takeIf { !it.hidden }
    val label = when {
        logged != null -> t("dashboard.sport.loggedToday", "name" to logged.name)
        sport != null -> t("dashboard.sport.logToday", "name" to sport.name)
        else -> t("dashboard.sport.add")
    }
    Box(
        modifier.tap(enabled, shape = shape) {
            if (logged != null || sport == null) actions.sports()
            else {
                haptics.confirm()
                submit.submit(WorkoutChanges.logSport(sport.sportId, sport.name, today))
            }
        }.background(Tw.white.copy(alpha = 0.07f)).then(if (logged != null) Modifier.border(1.5.dp, color, shape) else Modifier)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(if (logged != null) Lucide.Check else sport?.let { SportIcons.of(it.icon) } ?: Lucide.Plus, null, Modifier.size(20.dp), tint = color) }
}
