package nl.sbase.cashflow

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Table2
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics

internal class Series(val label: String, private val tone: () -> Color, val value: (MonthFigures) -> Double) {
    val color get() = tone()
}

private val INCOME_SERIES = Series("Omzet", { INCOME }, MonthFigures::income)
private val OPEN_SERIES = Series("Openstaand", { Hue.Yellow.color }, MonthFigures::open)
internal val PLANNED_SERIES = Series("cashflow.planned", { Hue.Cyan.color }, MonthFigures::planned)
private val EXPENSE_SERIES = Series("Uitgaven", { Hue.Violet.color }, MonthFigures::expenses)

/** What one month is drawn from: on top of each other from the bottom up, and next to that what went out. */
private val BARS = listOf(INCOME_SERIES, OPEN_SERIES, PLANNED_SERIES, EXPENSE_SERIES)

/** Money in and out per month. Tapping or sliding over a month puts its amounts above the chart. */
@Composable
fun MonthChart(months: List<MonthFigures>, currentMonth: String, isNet: Boolean, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    var chosen by rememberSaveable(months.first().month) { mutableIntStateOf(monthToShow(months, currentMonth)) }
    var asTable by rememberSaveable { mutableStateOf(false) }
    val series = listOfNotNull(INCOME_SERIES, OPEN_SERIES, PLANNED_SERIES.takeIf { months.any { it.planned > 0 } }, EXPENSE_SERIES)
    fun choose(index: Int) {
        if (index == chosen || index !in months.indices) return
        haptics.tick()
        chosen = index
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.height(32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(Look(Lucide.ChartColumn, Hue.Green))
            CapsTitle(t("cashflow.chartTitle"), Modifier.weight(1f))
            val (label, icon) = if (asTable) t("cashflow.showChart") to Lucide.ChartColumn else t("cashflow.showTable") to Lucide.Table2
            // With large letters there is no room for its words next to the title.
            if (LocalDensity.current.fontScale > 1.15f) SbIconButton(icon, label, { asTable = !asTable }, Modifier.offset(x = 8.dp), size = 44.dp, iconSize = 18.dp)
            else TextAction(
                label, icon, Modifier.offset(x = 8.dp).requiredHeightIn(min = 44.dp),
            ) { asTable = !asTable }
        }
        if (asTable) MonthTable(months, series)
        else {
            MonthFiguresShown(months[chosen], chosen, series, ::choose)
            Bars(months, chosen, currentMonth, ::choose)
        }
        if (isNet) Hint(t("cashflow.chartIsNet"))
    }
}

@Composable
private fun MonthFiguresShown(month: MonthFigures, chosen: Int, series: List<Series>, onChoose: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            monthText(month.month).replaceFirstChar(Char::uppercase), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold),
        )
        Row(Modifier.offset(x = 12.dp)) {
            for ((by, label, icon) in listOf(Triple(-1, "cashflow.previousMonth", Lucide.ChevronLeft), Triple(1, "cashflow.nextMonth", Lucide.ChevronRight))) {
                val isThere = chosen + by in 0..11
                SbIconButton(
                    icon, t(label), { onChoose(chosen + by) }, enabled = isThere, size = 44.dp, iconSize = 18.dp, tint = if (isThere) Sb.colors.subtle else FinColors.ring,
                )
            }
        }
    }
    val perRow = if (series.size > 3 || LocalDensity.current.fontScale > 1.15f) 2 else 3
    for (part in series.chunked(perRow)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (one in part) Column(Modifier.weight(1f)) {
            LegendMark(one.color, t(one.label), one === PLANNED_SERIES)
            Text(euro(one.value(month)), style = figures(14), maxLines = 1)
        }
        repeat(perRow - part.size) { Box(Modifier.weight(1f)) }
    }
}

/** What a colour stands for. What is only planned is an outline: there is no money yet. */
@Composable
fun LegendMark(color: Color, label: String, isPlanned: Boolean = false, size: Int = 13) =
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val mark = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp))
        Box(if (isPlanned) mark.background(color.copy(alpha = 0.12f)).dashed(color, 3.dp, 1.dp, 3.dp, 2.dp) else mark.background(color))
        Text(label, style = Sb.type.label.copy(fontSize = size.sp), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** The heights of the bars, as a part of the chart. They slide from one year to the next. */
private class Heights {
    private var from = FloatArray(48)
    private var to = FloatArray(48)
    private val time = Animatable(1f)
    private var isNew = true

    operator fun get(month: Int, bar: Int) = (month * 4 + bar).let { from[it] + (to[it] - from[it]) * Motion.FinOut.transform(time.value) }

    suspend fun goTo(next: FloatArray, calm: Boolean) {
        from = if (isNew || calm) next else FloatArray(48) { get(it / 4, it % 4) }
        to = next
        isNew = false
        time.snapTo(0f)
        time.animateTo(1f, tween(560, easing = LinearEasing))
    }
}

@Composable
private fun Bars(months: List<MonthFigures>, chosen: Int, currentMonth: String, onChoose: (Int) -> Unit) {
    val ticks = remember(months) { axisTicks(months.maxOf { maxOf(it.stacked, it.expenses) }) }
    val top = ticks.last().takeIf { it > 0 } ?: 1.0
    val calm = Sb.reducedMotion
    val grow = remember { Animatable(if (calm) GROWN else 0f) }
    val heights = remember { Heights() }
    LaunchedEffect(Unit) { grow.animateTo(GROWN, tween(GROWN.toInt(), easing = LinearEasing)) }
    LaunchedEffect(months) { heights.goTo(FloatArray(48) { (BARS[it % 4].value(months[it / 4]) / top).toFloat() }, calm) }
    val measurer = rememberTextMeasurer()
    val small = Sb.type.small.copy(fontSize = 12.sp, color = Sb.colors.subtle, fontFeatureSettings = "tnum")
    val now = small.copy(color = Sb.colors.text, fontWeight = FontWeight.SemiBold)
    val labels = remember(ticks, small) { ticks.map { measurer.measure(whole(it), small) } }
    val names = remember(months, small, currentMonth) { months.mapIndexed { index, month -> measurer.measure(monthShort(index).take(1).uppercase(), if (month.month == currentMonth) now else small) } }
    val axis = with(LocalDensity.current) { maxOf(36.dp.toPx(), labels.maxOf { it.size.width }.toFloat()) + 8.dp.toPx() }
    val raised = Sb.colors.raised
    val choose by rememberUpdatedState(onChoose)
    val about = months[chosen].let { "${monthText(it.month)}, ${t("Omzet")} ${euro(it.income)}, ${t("Uitgaven")} ${euro(it.expenses)}" }
    Canvas(
        // Room for the upper half of the highest label.
        Modifier.fillMaxWidth().height(216.dp).semantics { contentDescription = about }.pointerInput(axis) {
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
        val head = 8.dp.toPx()
        val bottom = size.height - 32.dp.toPx()
        val tall = bottom - head
        val column = (size.width - axis) / 12
        drawRoundRect(raised, Offset(axis + chosen * column, head), Size(column, size.height - head), CornerRadius(6.dp.toPx()))
        ticks.forEachIndexed { index, tick ->
            val y = bottom - (tick / top).toFloat() * tall
            drawLine(if (tick == 0.0) FinColors.cursor else FinColors.grid, Offset(axis, y), Offset(size.width, y), 1.dp.toPx())
            drawText(labels[index], topLeft = Offset(axis - 8.dp.toPx() - labels[index].size.width, y - labels[index].size.height / 2f))
        }
        for (index in months.indices) {
            val part = Motion.Bounce.transform(((grow.value - index * GROW_DELAY) / GROW).coerceIn(0f, 1f))
            val gap = 2.dp.toPx()
            val width = minOf((column - gap * 3) / 2, 24.dp.toPx())
            val left = axis + index * column + (column - width * 2 - gap) / 2
            clipRect(top = -head, bottom = bottom) {
                withTransform({ scale(1f, part, Offset(0f, bottom)) }) {
                    stack(left, width, bottom, List(3) { heights[index, it] * tall })
                    bar(EXPENSE_SERIES, left + width + gap, width, bottom, heights[index, 3] * tall, true)
                }
            }
            val name = names[index]
            drawText(name, topLeft = Offset(axis + index * column + (column - name.size.width) / 2, bottom + (32.dp.toPx() - name.size.height) / 2))
        }
    }
}

private const val GROW = 820f
/** The months come up one after the other, from January on. */
private const val GROW_DELAY = 35f
private const val GROWN = GROW + 11 * GROW_DELAY

private fun DrawScope.stack(x: Float, width: Float, bottom: Float, parts: List<Float>) {
    var base = bottom
    val last = parts.indexOfLast { it > 0.5f }
    parts.forEachIndexed { index, height ->
        if (height <= 0.5f) return@forEachIndexed
        bar(BARS[index], x, width, base, height, index == last)
        base -= height + 2.dp.toPx()
    }
}

private fun DrawScope.bar(series: Series, x: Float, width: Float, base: Float, height: Float, isTop: Boolean) {
    if (height <= 0f) return
    val round = if (isTop) CornerRadius(minOf(4.dp.toPx(), height)) else CornerRadius.Zero
    val edge = if (series === PLANNED_SERIES) 2.dp.toPx() else 0f
    val shape = Path().apply { addRoundRect(RoundRect(x + edge / 2, base - height + edge / 2, x + width - edge / 2, base - edge / 2, round, round)) }
    if (edge == 0f) return drawPath(shape, series.color)
    drawPath(shape, series.color.copy(alpha = 0.12f))
    drawPath(shape, series.color, style = Stroke(edge, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
}

/** The same figures in a table that fits the width of a phone; with large letters it scrolls sideways. */
@Composable
private fun MonthTable(months: List<MonthFigures>, series: List<Series>) = BoxWithConstraints {
    val style = Sb.type.small.copy(fontSize = if (series.size > 3) 12.sp else 13.sp, lineHeight = 1.35.em, fontFeatureSettings = "tnum")
    val head = listOf(t("cashflow.month")) + series.map { t(it.label) }
    val rows = months.mapIndexed { index, month -> listOf(monthShort(index)) + series.map { euro(it.value(month)) } }
    val total = listOf(t("Totaal")) + series.map { one -> euro(sumAmounts(months.map(one.value))) }
    val all = listOf(head) + rows + listOf(total)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(all, style, density) {
        head.indices.map { at -> with(density) { all.maxOf { measurer.measure(it[at], style.copy(fontWeight = FontWeight.SemiBold)).size.width }.toDp() } + 1.dp }
    }
    val least = 8.dp
    val needed = widths.fold(0.dp) { sum, width -> sum + width } + least * series.size
    val gap = if (needed < maxWidth) least + (maxWidth - needed) / series.size else least
    Column(Modifier.horizontalScroll(rememberScrollState()).width(maxOf(needed, maxWidth))) {
        all.forEachIndexed { line, cells ->
            val isHead = line == 0
            val isTotal = line == all.lastIndex
            if (line > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(if (isTotal) FinColors.dash else if (line == 1) FinColors.hairline else FinColors.divider))
            Row(Modifier.padding(vertical = 8.dp)) {
                cells.forEachIndexed { at, text ->
                    Text(
                        text, Modifier.padding(start = if (at == 0) 0.dp else gap).width(widths[at]),
                        style = style.copy(
                            fontWeight = if (isTotal) FontWeight.SemiBold else if (isHead) FontWeight.Medium else FontWeight.Normal,
                            textAlign = if (at == 0) TextAlign.Start else TextAlign.End,
                        ),
                        color = if (isHead) Sb.colors.muted else Sb.colors.text, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}
