package nl.sbase.workout

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.filter
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Numbers

// Ports of `duration.ts`, `number-input.ts` and `workout-time.ts` of the web app.

private fun pad(value: Long) = value.toString().padStart(2, '0')

/** 5400 is "1:30:00", 75 is "1:15". */
fun clock(seconds: Number?): String {
    val total = seconds?.toLong() ?: return ""
    val abs = abs(total)
    val sign = if (total < 0) "-" else ""
    val hours = abs / 3600
    val minutes = abs % 3600 / 60
    return if (hours > 0) "$sign$hours:${pad(minutes)}:${pad(abs % 60)}" else "$sign$minutes:${pad(abs % 60)}"
}

/** Like [clock] with two digits for the minutes, as it is typed. */
fun clockInput(seconds: Int?): String = when {
    seconds == null -> ""
    seconds >= 3600 -> clock(seconds)
    else -> "${pad(seconds / 60L)}:${pad(seconds % 60L)}"
}

fun parseClock(value: String): Int? {
    val text = value.trim()
    if (text.isEmpty()) return null
    if (':' in text) return text.split(':').fold(0) { total, part -> total * 60 + (part.toIntOrNull() ?: 0) }
    return text.toIntOrNull()
}

/** Digits fill the clock from the right: 1, 3, 0 gives 01:30. */
fun shiftClockDigits(raw: String): String {
    val digits = raw.filter(Char::isDigit).trimStart('0').takeLast(6).padStart(4, '0')
    val hours = digits.dropLast(4)
    return (if (hours.isEmpty()) "" else "$hours:") + digits.dropLast(2).takeLast(2) + ":" + digits.takeLast(2)
}

fun minutesSeconds(seconds: Number): String {
    val total = seconds.toLong()
    val minutes = total / 60
    val rest = total % 60
    return if (minutes == 0L) "${rest}s" else if (rest > 0) "${minutes}m ${rest}s" else "${minutes}m"
}

fun sessionDuration(seconds: Long): String {
    if (seconds < 60) return "${seconds.coerceAtLeast(0)} s"
    val minutes = (seconds / 60.0).roundToLong()
    if (minutes < 60) return "$minutes min"
    return if (minutes % 60 == 0L) "${minutes / 60} u" else "${minutes / 60} u ${minutes % 60} min"
}

/** Keeps what can be part of a number: digits and one separator with at most [decimals] digits after it. */
fun decimalInput(raw: String, decimals: Int = 3): String {
    val out = StringBuilder()
    var separator = -1
    for (char in raw) {
        if (char.isDigit() && (separator < 0 || out.length - separator <= decimals)) out.append(char)
        else if ((char == ',' || char == '.') && separator < 0) {
            separator = out.length
            out.append(',')
        }
    }
    return out.toString()
}

fun integerInput(raw: String, length: Int = 4) = raw.filter(Char::isDigit).take(length)

fun parseDecimal(raw: String): Double? = Numbers.parse(raw)?.takeIf { it.isFinite() }

fun inputText(value: Double?): String {
    if (value == null || !value.isFinite()) return ""
    val rounded = round(value * 1000) / 1000
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString().replace('.', ',')
}

fun number(value: Number, decimals: Int = 2) = Numbers.plain(value, decimals)

/** Whole kilos, rounded up. Floating point noise does not count as an extra kilo. */
fun volume(value: Double) = number(ceil(round(value * 100) / 100), 0)

fun daysAgo(day: LocalDate?, today: LocalDate = Dates.today()): String {
    val days = day?.let { ChronoUnit.DAYS.between(it, today) } ?: return ""
    return when {
        days <= 0 -> t("Today")
        days == 1L -> t("Yesterday")
        else -> t("{count} days ago", "count" to days)
    }
}

/** "Vandaag", "Gisteren", else "zo 9 aug", with the year when it is another one. */
fun historyDate(startedAt: String, today: LocalDate = Dates.today()): String {
    val day = Dates.day(startedAt) ?: return ""
    if (ChronoUnit.DAYS.between(day, today) <= 1) return daysAgo(day, today)
    return Dates.weekday(day) + if (day.year == today.year) "" else " ${day.year}"
}

/** One frame of a number that runs up. [progress] goes from 0 to 1. */
fun countUp(from: Float, to: Float, progress: Float): Float =
    if (progress >= 1f) to else (from + (to - from) * (1 - (1 - max(0f, progress)).let { it * it * it })).roundToLong().toFloat()

/** "Zondag 9 augustus 2026, 12:00–13:00". */
fun sessionMoment(startedAt: String?, completedAt: String?): String {
    val day = Dates.day(startedAt) ?: return ""
    val from = Dates.moment(startedAt)?.let(Dates::time) ?: return ""
    val until = completedAt?.let(Dates::moment)?.let(Dates::time)
    return "${Dates.long(day)} ${day.year}, ".replaceFirstChar(Char::uppercase) + listOfNotNull(from, until).joinToString("–")
}

/** "Maandag 3 aug", with the year when that is another one. */
fun weekdayDate(day: LocalDate): String =
    "${Dates.long(day).substringBefore(' ').replaceFirstChar(Char::uppercase)} ${Dates.short(day)}" + if (day.year != Dates.today().year) " ${day.year}" else ""
