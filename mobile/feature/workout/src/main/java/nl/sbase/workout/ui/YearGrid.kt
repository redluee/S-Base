package nl.sbase.workout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.DayKind

private val CELL = 20.dp
private val STEP = 24.dp
private val MONTHS = 18.dp

/** Bright is a workout, dim a sport, bright with a dark centre both: the kinds differ in lightness and not only in hue. */
private fun DrawScope.cell(kind: DayKind, at: Offset, side: Float, accent: Color, rest: Color) {
    val radius = CornerRadius(side * 0.3f)
    val fill = when (kind) {
        DayKind.Rest -> rest
        DayKind.Sport -> accent.copy(alpha = 0.4f)
        else -> accent
    }
    drawRoundRect(fill, at, Size(side, side), radius)
    if (kind == DayKind.Both) drawCircle(Color.Black.copy(alpha = 0.75f), side * 0.2f, at + Offset(side / 2, side / 2))
}

@Composable
fun GridMark(kind: DayKind) {
    val accent = Sb.colors.accent
    val rest = Sb.colors.text.copy(alpha = 0.08f)
    Canvas(Modifier.size(14.dp)) { cell(kind, Offset.Zero, size.width, accent, rest) }
}

/** A column per week and a square per day, the newest on the right. */
@Composable
fun YearGrid(columns: List<List<LocalDate?>>, selected: LocalDate, today: LocalDate, kindOf: (LocalDate) -> DayKind, onSelect: (LocalDate) -> Unit) {
    val scroll = rememberScrollState(Int.MAX_VALUE)
    val haptics = rememberHaptics()
    val select by rememberUpdatedState(onSelect)
    val accent = Sb.colors.accent
    val ink = Sb.colors.text
    val rest = ink.copy(alpha = 0.08f)
    val label = Sb.type.tiny.copy(color = Sb.colors.muted)
    val measurer = rememberTextMeasurer()
    LaunchedEffect(columns.size, columns.firstOrNull()) { scroll.scrollTo(scroll.maxValue) }
    Row {
        Column(Modifier.padding(top = MONTHS, end = 8.dp)) {
            val monday = LocalDate.of(2024, 1, 1)
            for (row in 0..6) androidx.compose.foundation.layout.Box(Modifier.height(STEP), contentAlignment = Alignment.CenterStart) {
                if (row % 2 == 0 && row < 6) Text(Dates.weekday(monday.plusDays(row.toLong())).take(2), style = label)
            }
        }
        Canvas(
            Modifier.weight(1f).horizontalScroll(scroll).width(STEP * columns.size).height(MONTHS + STEP * 7)
                .semantics { contentDescription = t("workout.activity.calendar") }
                .pointerInput(columns) {
                    detectTapGestures { at ->
                        val week = columns.getOrNull((at.x / STEP.toPx()).toInt())
                        val day = week?.getOrNull(((at.y - MONTHS.toPx()) / STEP.toPx()).toInt()) ?: return@detectTapGestures
                        haptics.tick()
                        select(day)
                    }
                },
        ) {
            val step = STEP.toPx()
            val side = CELL.toPx()
            val gap = (step - side) / 2
            columns.forEachIndexed { index, week ->
                val month = week.firstOrNull { it?.dayOfMonth == 1 } ?: week.firstNotNullOfOrNull { it }.takeIf { index == 0 }
                val crowded = index == 0 && columns.getOrNull(1)?.any { it?.dayOfMonth == 1 } == true
                if (month != null && !crowded && index < columns.size - 1) drawText(measurer, Dates.month(month).take(3), Offset(index * step + gap, 0f), label)
                week.forEachIndexed inner@{ row, day ->
                    if (day == null) return@inner
                    val at = Offset(index * step + gap, MONTHS.toPx() + row * step + gap)
                    cell(kindOf(day), at, side, accent, rest)
                    val ring = if (day == selected) ink else if (day == today) ink.copy(alpha = 0.5f) else return@inner
                    drawRoundRect(ring, at, Size(side, side), CornerRadius(side * 0.3f), Stroke(if (day == selected) 2.dp.toPx() else 1.dp.toPx()))
                }
            }
        }
    }
}
