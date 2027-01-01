package nl.sbase.finance

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import nl.sbase.core.text.t

/** The calculations behind the balance chart, ported from `frontend/src/app/finance/lib/finance-overview.ts`. */
internal const val SAMPLES = 361
private const val MIN_STEP = 100L
private const val MAX_GAPS = 4

/** [base] is the value at the bottom edge, [top] the one of the highest line. */
internal data class Scale(val base: Long, val top: Long, val step: Long) {
    val ticks: List<Long> get() = if (step <= 0) emptyList() else generateSequence(top) { it - step }.takeWhile { it >= base }.toList()
    /** 0 at the top line, 1 at the bottom. */
    fun place(value: Double): Float = (1 - (value - base) / (top - base)).toFloat()
}

private fun ceilTo(value: Long, step: Long) = Math.ceilDiv(value, step) * step

private fun stepFor(base: Long, highest: Long): Long {
    var size = max(MIN_STEP, 10.0.pow(floor(log10(max(1.0, (highest - base) / 10.0)))).toLong())
    while (true) {
        for (factor in longArrayOf(1, 2, 5)) {
            val step = factor * size
            if (ceilTo(highest, step) - base <= MAX_GAPS * step) return step
        }
        size *= 10
    }
}

/** The lowest balance is at the bottom; the top line is the highest one rounded up. A flat balance sits in the middle. */
internal fun scaleOf(values: List<Long>): Scale {
    val low = values.min()
    val high = values.max()
    val room = if (low == high) max(ceil(abs(high) * 0.05).toLong(), 5000) else 0
    val base = low - room
    val step = stepFor(base, high + room)
    return Scale(base, max(ceilTo(high + room, step), base + step), step)
}

/** Unknown days take the last known balance, and the first ones the first known. Null when nothing is known. */
internal fun filled(values: List<Long?>): List<Long>? {
    var last = values.firstOrNull { it != null } ?: return null
    return values.map { value -> (value ?: last).also { last = it } }
}

/** A fixed number of places, so a period of any length can turn into another. */
internal fun sampled(values: List<Long>, scale: Scale): FloatArray = FloatArray(SAMPLES) { index ->
    val at = if (values.size > 1) index.toDouble() / (SAMPLES - 1) * (values.size - 1) else 0.0
    val left = at.toInt()
    val right = (left + 1).coerceAtMost(values.size - 1)
    scale.place(values[left] + (values[right] - values[left]) * (at - left))
}

internal fun FloatArray.at(fraction: Float): Float {
    val at = fraction.coerceIn(0f, 1f) * (size - 1)
    val left = at.toInt()
    return this[left] + (this[(left + 1).coerceAtMost(size - 1)] - this[left]) * (at - left)
}

internal fun dayAt(fraction: Float, days: Int) = if (days <= 1) 0 else (fraction.coerceIn(0f, 1f) * (days - 1)).roundToInt()
internal fun fractionOf(index: Int, days: Int) = if (days > 1) index.toFloat() / (days - 1) else 1f

/** The change on one day, compared with the day before or with what the period started with. */
internal fun dayChange(report: Report, index: Int): Long? {
    val now = report.totals.getOrNull(index) ?: return null
    val before = (if (index > 0) report.totals[index - 1] else report.opening) ?: return null
    return now - before
}

/** Passing one of these gives a tick: every day, or every month when days are less than a hair apart. */
internal fun detent(date: LocalDate, days: Int): Long = if (days <= 93) date.toEpochDay() else date.year * 12L + date.monthValue

internal fun edgeLabels(mode: PeriodMode, start: LocalDate, end: LocalDate, today: LocalDate): Pair<String, String> {
    val isNow = end >= today
    val now = t("finance.overview.today")
    return when (mode) {
        PeriodMode.Month -> Days.dayMonth(start) to if (isNow) "$now, ${Days.dayMonth(end)}" else Days.dayMonth(end)
        PeriodMode.Custom -> Days.full(start) to if (isNow) now else Days.full(end)
        else -> Days.shortMonth(start) to if (isNow) now else Days.shortMonth(end)
    }
}
