package nl.sbase.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap

/** `todo/due-picker.tsx`: shows the date, or an icon when there is none. Opens [DueChoices]; [onClear] takes the date away. */
@Composable
internal fun DueButton(
    value: String?, onClick: () -> Unit, modifier: Modifier = Modifier, emptyLabel: String? = null, enabled: Boolean = true, onClear: () -> Unit = {},
) {
    val badge = dueBadge(value)
    if (badge == null && emptyLabel == null) {
        SbIconButton(Lucide.CalendarDays, t("todo.date.pick"), onClick, modifier, tint = Sb.colors.muted, size = 44.dp)
        return
    }
    val late = badge?.tone == DueTone.Overdue
    val fill = if (badge == null) Sb.colors.text.copy(alpha = 0.06f) else (if (late) Tw.red400 else Sb.colors.accent).copy(alpha = 0.12f)
    val ink = if (badge == null) Sb.colors.muted else if (late) Tw.red300 else Sb.colors.text
    Row(modifier.background(fill, CircleShape).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.tap(enabled = enabled, shape = CircleShape, label = t("todo.date.pick"), onTap = onClick).heightIn(min = 44.dp)
                .padding(start = 12.dp, end = if (badge != null && enabled) 4.dp else 12.dp)
                .semantics { if (badge != null) contentDescription = t("todo.date.pick") + ": " + badge.label },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.CalendarDays, null, Modifier.size(18.dp), tint = if (badge == null || late) ink else Sb.colors.accent)
            Text(badge?.label ?: emptyLabel.orEmpty(), style = Sb.type.text, color = ink, maxLines = 1)
        }
        if (badge != null && enabled) SbIconButton(
            Lucide.X, t("todo.date.clearLabel"), onClear, Modifier.padding(end = 4.dp), tint = if (late) ink else Sb.colors.muted, size = 36.dp, iconSize = 14.dp,
        )
    }
}

/** The days that are picked most, one tap away, and the calendar for the rest. The keyboard stays where it is. */
@Composable
internal fun DueChoices(open: Boolean, value: String?, onPick: (String?) -> Unit, padding: PaddingValues = PaddingValues(0.dp)) {
    var calendar by rememberSaveable { mutableStateOf(false) }
    val today = Dates.today()
    val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    AnimatedVisibility(
        open,
        enter = expandVertically(tween(280, easing = Motion.EaseOut)) + fadeIn(tween(280, easing = Motion.EaseOut)),
        exit = shrinkVertically(tween(200, easing = Motion.EaseOut)) + fadeOut(tween(120, easing = Motion.EaseOut)),
    ) {
        ChipRow(padding = padding) {
            @Composable
            fun day(text: String, date: LocalDate) = TodoChip(text, value == date.toString(), { onPick(date.toString()) })
            day(t("todo.date.today"), today)
            day(t("todo.date.tomorrow"), today.plusDays(1))
            if (monday > today.plusDays(1)) day(t("todo.date.nextWeek"), monday)
            TodoChip(t("todo.date.other"), false, { calendar = true }, icon = Lucide.CalendarDays, color = Sb.colors.muted)
        }
    }
    if (calendar) DayDialog(Dates.day(value), { calendar = false }, clearable = true) { onPick(it?.toString()) }
}
