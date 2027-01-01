package nl.sbase.finance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import nl.sbase.core.text.t
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Which period the page shows. Swipe the label or use the arrows for the one before or after; tap it to jump. */
@Composable
internal fun PeriodPicker(period: Period, onChange: (Period) -> Unit, today: LocalDate, earliest: LocalDate, label: String) {
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Pills(
            listOf(
                PeriodMode.Month to t("finance.period.month"), PeriodMode.Year to t("finance.period.year"),
                PeriodMode.All to t("finance.period.all"), PeriodMode.Custom to t("finance.period.custom"),
            ),
            period.mode, { onChange(period.copy(mode = it)) }, accent = true,
        )
        when (period.mode) {
            PeriodMode.Month, PeriodMode.Year -> Stepper(period, onChange, today, earliest, label) { picking = true }
            PeriodMode.All -> Text(label, Modifier.fillMaxWidth(), style = Sb.type.label, color = Sb.colors.muted, textAlign = TextAlign.Center)
            PeriodMode.Custom -> CustomRange(period, onChange, today)
        }
    }
    if (picking) JumpSheet(period, onChange, today, earliest) { picking = false }
}

@Composable
private fun Stepper(period: Period, onChange: (Period) -> Unit, today: LocalDate, earliest: LocalDate, label: String, onPick: () -> Unit) {
    val haptics = rememberHaptics()
    val isMonth = period.mode == PeriodMode.Month
    val now by rememberUpdatedState(period)
    fun step(delta: Int) {
        if (!now.canStep(delta, today, earliest)) return haptics.reject()
        haptics.tick()
        onChange(now.step(delta))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Lucide.ChevronLeft, t(if (isMonth) "finance.period.previousMonth" else "finance.period.previousYear"), { step(-1) }, period.canStep(-1, today, earliest))
        var pulled by remember { mutableFloatStateOf(0f) }
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).pointerInput(today, earliest) {
                detectHorizontalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (abs(pulled) > 40.dp.toPx()) step(if (pulled > 0) -1 else 1) },
                ) { change, amount ->
                    change.consume()
                    pulled += amount
                }
            }.tap(onTap = onPick).semantics { contentDescription = t("finance.period.choose", "period" to label) },
            contentAlignment = Alignment.Center,
        ) {
            val calm = Sb.reducedMotion
            AnimatedContent(
                period.anchor to label, label = "period",
                transitionSpec = {
                    val side = if (targetState.first >= initialState.first) 1 else -1
                    if (calm) fadeIn() togetherWith fadeOut()
                    else (slideInHorizontally { side * it / 2 } + fadeIn()) togetherWith (slideOutHorizontally { -side * it / 2 } + fadeOut())
                },
            ) { Text(it.second, style = Sb.type.label.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Fin.strong) }
        }
        RoundButton(Lucide.ChevronRight, t(if (isMonth) "finance.period.nextMonth" else "finance.period.nextYear"), { step(1) }, period.canStep(1, today, earliest))
    }
}

/** A wrong range keeps the chart as it was and says what is wrong. */
@Composable
private fun CustomRange(period: Period, onChange: (Period) -> Unit, today: LocalDate) {
    var from by remember(period.from) { mutableStateOf(period.from) }
    var to by remember(period.to) { mutableStateOf(period.to) }
    val error = customRangeError(from, to, today)
    fun apply() {
        if (customRangeError(from, to, today) == null) onChange(period.copy(from = from, to = to))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DayField(from, {
                if (it != null) from = it
                apply()
            }, t("finance.period.from"), Modifier.weight(1f))
            DayField(to, {
                if (it != null) to = it
                apply()
            }, t("finance.period.to"), Modifier.weight(1f))
        }
        if (error != null) Hint(t(error, "minDays" to CUSTOM_PERIOD_MIN_DAYS), error = true)
    }
}

@Composable
private fun JumpSheet(period: Period, onChange: (Period) -> Unit, today: LocalDate, earliest: LocalDate, onClose: () -> Unit) {
    val isMonth = period.mode == PeriodMode.Month
    var year by remember { mutableIntStateOf(period.anchor.year) }
    SbSheet(onClose, title = t(if (isMonth) "finance.period.pickMonth" else "finance.period.pickYear")) { close ->
        if (isMonth) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Lucide.ChevronLeft, t("finance.period.previousYear"), { year-- }, year > earliest.year)
                Text(year.toString(), Modifier.weight(1f), style = Sb.type.heading, textAlign = TextAlign.Center)
                RoundButton(Lucide.ChevronRight, t("finance.period.nextYear"), { year++ }, year < today.year)
            }
            Choices((1..12).map { LocalDate.of(year, it, 1) }, period.anchor, { Days.monthName(it) }, {
                YearMonth.from(it) in YearMonth.from(earliest)..YearMonth.from(today)
            }) {
                onChange(period.copy(anchor = it))
                close()
            }
        } else {
            Choices((today.year downTo earliest.year).map { LocalDate.of(it, 1, 1) }, period.anchor.withDayOfYear(1), { it.year.toString() }, { true }) {
                onChange(period.copy(anchor = it))
                close()
            }
        }
        Gap(4.dp)
    }
}

@Composable
private fun Choices(days: List<LocalDate>, selected: LocalDate, label: (LocalDate) -> String, enabled: (LocalDate) -> Boolean, onPick: (LocalDate) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in days.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (day in row) {
                val isOn = day == selected
                val open = enabled(day)
                Box(
                    Modifier.weight(1f).tap(open, role = Role.RadioButton, shape = RoundedCornerShape(16.dp)) { onPick(day) }
                        .background(if (isOn) Sb.colors.accent else if (open) Sb.colors.raised else Sb.colors.surface).heightIn(min = 52.dp).padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(day), style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
                        color = if (isOn) Sb.colors.onAccent else if (open) Fin.strong else Sb.colors.subtle.copy(alpha = 0.6f),
                    )
                }
            }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}
