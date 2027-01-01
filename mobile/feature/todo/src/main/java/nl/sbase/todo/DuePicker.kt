package nl.sbase.todo

import androidx.compose.animation.AnimatedVisibility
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
import com.composables.icons.lucide.CalendarX2
import com.composables.icons.lucide.Lucide
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.tap

/** Shows the date, or an icon when there is none. Opens [DueChoices]. */
@Composable
internal fun DueButton(value: String?, onClick: () -> Unit, modifier: Modifier = Modifier, emptyLabel: String? = null, enabled: Boolean = true) {
    val badge = dueBadge(value)
    if (badge == null && emptyLabel == null) {
        SbIconButton(Lucide.CalendarDays, t("todo.date.pick"), onClick, modifier, tint = Sb.colors.muted)
        return
    }
    val late = badge?.tone == DueTone.Overdue
    val color = if (late) Sb.colors.danger else if (badge != null && enabled) Sb.colors.accent else Sb.colors.muted
    Row(
        modifier.tap(enabled = enabled, shape = CircleShape, label = t("todo.date.pick"), onTap = onClick)
            .background(if (badge != null) color.copy(alpha = 0.14f) else Sb.colors.raised, CircleShape)
            .heightIn(min = 44.dp).padding(horizontal = 14.dp)
            .semantics { if (badge != null) contentDescription = t("todo.date.pick") + ": " + badge.label },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.CalendarDays, null, Modifier.size(18.dp), tint = color)
        Text(badge?.label ?: emptyLabel.orEmpty(), style = Sb.type.label, color = if (late) color else if (badge != null) Sb.colors.text else Sb.colors.muted, maxLines = 1)
    }
}

/** The days that are picked most, one tap away, and the calendar for the rest. The keyboard stays where it is. */
@Composable
internal fun DueChoices(open: Boolean, value: String?, onPick: (String?) -> Unit, padding: PaddingValues = PaddingValues(0.dp)) {
    var calendar by rememberSaveable { mutableStateOf(false) }
    val today = Dates.today()
    val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        ChipRow(padding = padding) {
            @Composable
            fun day(text: String, date: LocalDate) = TodoChip(text, value == date.toString(), { onPick(date.toString()) })
            day(t("todo.date.today"), today)
            day(t("todo.date.tomorrow"), today.plusDays(1))
            if (monday > today.plusDays(1)) day(t("todo.date.nextWeek"), monday)
            TodoChip(t("todo.date.other"), false, { calendar = true }, icon = Lucide.CalendarDays, color = Sb.colors.muted)
            if (value != null) TodoChip(t("todo.date.none"), false, { onPick(null) }, icon = Lucide.CalendarX2, color = Sb.colors.danger)
        }
    }
    if (calendar) DayDialog(Dates.day(value), { calendar = false }, clearable = true) { onPick(it?.toString()) }
}
