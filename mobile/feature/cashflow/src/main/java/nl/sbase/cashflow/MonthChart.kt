package nl.sbase.cashflow

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Table2
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics

private class Series(val label: String, val color: Color, val value: (MonthFigures) -> Double)

private val INCOME_SERIES = Series("Omzet", INCOME, MonthFigures::income)
private val OPEN_SERIES = Series("Openstaand", Hue.Yellow.color, MonthFigures::open)
private val PLANNED_SERIES = Series("cashflow.planned", Hue.Cyan.color, MonthFigures::planned)
private val EXPENSE_SERIES = Series("Uitgaven", Hue.Violet.color, MonthFigures::expenses)

/** Money in and out per month. Tapping or sliding over a month puts its amounts above the chart. */
@Composable
fun MonthChart(months: List<MonthFigures>, currentMonth: String, isNet: Boolean) {
    val haptics = rememberHaptics()
    var chosen by rememberSaveable(months.first().month) { mutableIntStateOf(monthToShow(months, currentMonth)) }
    var asTable by rememberSaveable { mutableStateOf(false) }
    val series = listOfNotNull(INCOME_SERIES, OPEN_SERIES, PLANNED_SERIES.takeIf { months.any { it.planned > 0 } }, EXPENSE_SERIES)
    val shown = months[chosen]
    fun choose(index: Int) {
        if (index == chosen || index !in months.indices) return
        haptics.tick()
        chosen = index
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("cashflow.chartTitle"), Modifier.weight(1f).semantics { heading() }, style = Sb.type.title)
            SbIconButton(
                if (asTable) Lucide.ChartColumn else Lucide.Table2, t(if (asTable) "cashflow.showChart" else "cashflow.showTable"), { asTable = !asTable },
                tint = Sb.colors.muted, iconSize = 20.dp,
            )
        }
        if (asTable) MonthTable(months, series)
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(monthText(shown.month), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold))
                SbIconButton(Lucide.ChevronLeft, t("cashflow.previousMonth"), { choose(chosen - 1) }, enabled = chosen > 0)
                SbIconButton(Lucide.ChevronRight, t("cashflow.nextMonth"), { choose(chosen + 1) }, enabled = chosen < 11)
            }
            for (pair in series.chunked(2)) Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (one in pair) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    LegendMark(one.color, t(one.label))
                    Amount(one.value(shown))
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
            Bars(months, chosen, currentMonth, ::choose)
        }
        if (isNet) Hint(t("cashflow.chartIsNet"), Modifier.padding(top = 4.dp, end = 8.dp))
    }
}

@Composable
private fun Bars(months: List<MonthFigures>, chosen: Int, currentMonth: String, onChoose: (Int) -> Unit) {
    val ticks = remember(months) { axisTicks(months.maxOf { maxOf(it.stacked, it.expenses) }) }
    val top = ticks.last().takeIf { it > 0 } ?: 1.0
    val calm = Sb.reducedMotion
    val grow = remember(months.first().month) { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(months.first().month) { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val measurer = rememberTextMeasurer()
    val small = Sb.type.tiny.copy(color = Sb.colors.muted)
    val labels = remember(ticks, small) { ticks.map { measurer.measure(whole(it), small) } }
    val names = remember(small) { (0..11).map { measurer.measure(monthShort(it).take(1).uppercase(), small) } }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val axis = with(density) { labels.maxOf { it.size.width }.toFloat() + 8.dp.toPx() }
    val line = Sb.colors.line.copy(alpha = 0.55f)
    val raised = Sb.colors.raised
    val strong = Sb.colors.text
    val choose by androidx.compose.runtime.rememberUpdatedState(onChoose)
    val about = months[chosen].let { "${monthText(it.month)}, ${t("Omzet")} ${euro(it.income)}, ${t("Uitgaven")} ${euro(it.expenses)}" }
    Canvas(
        Modifier.fillMaxWidth().height(206.dp).padding(top = 10.dp).semantics { contentDescription = about }
            .pointerInput(axis) {
                fun at(x: Float) = ((x - axis) / ((size.width - axis) / 12)).toInt().coerceIn(0, 11)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // A finger that goes up or down scrolls the page, one that goes sideways slides over the months.
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        choose(at(change.position.x))
                    }
                    if (drag != null) horizontalDrag(drag.id) {
                        it.consume()
                        choose(at(it.position.x))
                    } else if (currentEvent.changes.all { !it.pressed && !it.isConsumed }) choose(at(down.position.x))
                }
            },
    ) {
        val bottom = size.height - 24.dp.toPx()
        val head = 6.dp.toPx()
        fun y(value: Double) = bottom - (value / top).toFloat() * (bottom - head)
        val column = (size.width - axis) / 12
        drawRoundRect(raised, Offset(axis + chosen * column, 0f), Size(column, size.height), CornerRadius(8.dp.toPx()))
        ticks.forEachIndexed { index, tick ->
            drawLine(line, Offset(axis, y(tick)), Offset(size.width, y(tick)), 1f)
            drawText(labels[index], topLeft = Offset(axis - 8.dp.toPx() - labels[index].size.width, y(tick) - labels[index].size.height / 2f))
        }
        months.forEachIndexed { index, month ->
            // The months come up one after the other, from January on.
            val part = ((grow.value * 1.6f) - index * 0.05f).coerceIn(0f, 1f)
            val width = column * 0.3f
            val left = axis + index * column + (column - width * 2 - 2.dp.toPx()) / 2
            stack(month, left, width, bottom, part) { (it / top).toFloat() * (bottom - head) }
            val height = (month.expenses / top).toFloat() * (bottom - head) * part
            if (height > 0) bar(EXPENSE_SERIES.color, left + width + 2.dp.toPx(), bottom - height, width, height)
            val name = names[index]
            drawText(name, if (month.month == currentMonth) strong else small.color, Offset(axis + index * column + (column - name.size.width) / 2, bottom + 6.dp.toPx()))
        }
    }
}

private fun DrawScope.bar(color: Color, x: Float, y: Float, width: Float, height: Float) =
    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(minOf(3.dp.toPx(), height / 2)))

private fun DrawScope.stack(month: MonthFigures, x: Float, width: Float, bottom: Float, part: Float, heightOf: (Double) -> Float) {
    var base = bottom
    for (series in listOf(INCOME_SERIES, OPEN_SERIES, PLANNED_SERIES)) {
        val height = heightOf(series.value(month)) * part
        if (height <= 0) continue
        if (series === PLANNED_SERIES) {
            // What is only planned is an outline: there is no money yet.
            val edge = 1.5.dp.toPx()
            drawRoundRect(series.color.copy(alpha = 0.12f), Offset(x, base - height), Size(width, height), CornerRadius(3.dp.toPx()))
            drawRoundRect(
                series.color, Offset(x + edge / 2, base - height + edge / 2), Size(width - edge, (height - edge).coerceAtLeast(0f)), CornerRadius(3.dp.toPx()),
                style = Stroke(edge, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        } else bar(series.color, x, base - height, width, height)
        base -= height
    }
}

@Composable
private fun MonthTable(months: List<MonthFigures>, series: List<Series>) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end = 8.dp)) {
        @Composable
        fun column(head: String, cells: List<String>, foot: String, isName: Boolean) = Column(
            if (isName) Modifier.width(52.dp) else Modifier.padding(start = 14.dp), horizontalAlignment = if (isName) Alignment.Start else Alignment.End,
        ) {
            val align = if (isName) TextAlign.Start else TextAlign.End
            val cell = Modifier.padding(vertical = 7.dp)
            Text(head, cell, style = Sb.type.small, color = Sb.colors.muted, textAlign = align)
            for (text in cells) Text(text, cell, style = if (isName) Sb.type.text else Sb.type.number.copy(fontWeight = FontWeight.Normal), textAlign = align, maxLines = 1)
            Text(foot, cell, style = Sb.type.number, textAlign = align, maxLines = 1)
        }
        column(t("cashflow.month"), months.indices.map(::monthShort), t("Totaal"), true)
        for (one in series) column(t(one.label), months.map { euro(one.value(it)) }, euro(sumAmounts(months.map(one.value))), false)
    }
}
