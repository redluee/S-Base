package nl.sbase.core.ui

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import nl.sbase.core.text.t

/** Days follow the calendar of the Netherlands, as on the server (`backend/src/shared/dates.ts`). */
object Dates {
    val zone: ZoneId = ZoneId.of("Europe/Amsterdam")
    val dutch: Locale = Locale.forLanguageTag("nl-NL")
    private val mediumFormat = DateTimeFormatter.ofPattern("d MMM yyyy", dutch)
    private val shortFormat = DateTimeFormatter.ofPattern("d MMM", dutch)
    private val weekdayFormat = DateTimeFormatter.ofPattern("EEE d MMM", dutch)
    private val longFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", dutch)
    private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", dutch)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", dutch)

    fun today(): LocalDate = LocalDate.now(zone)

    /** Reads `2026-01-31` and the day of a timestamp. */
    fun day(value: String?): LocalDate? {
        if (value.isNullOrBlank()) return null
        if (value.length == 10) return runCatching { LocalDate.parse(value) }.getOrNull()
        return moment(value)?.atZone(zone)?.toLocalDate()
    }

    /** Reads a timestamp of the server; without a zone it is UTC, as SQLite writes them. */
    fun moment(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        val text = value.replace(' ', 'T')
        return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC) }.getOrNull()
            ?: runCatching { LocalDate.parse(text).atStartOfDay(zone).toInstant() }.getOrNull()
    }

    fun medium(day: LocalDate): String = mediumFormat.format(day)
    /** "31 jan", with the year when it is another one. */
    fun short(day: LocalDate): String = (if (day.year == today().year) shortFormat else mediumFormat).format(day)
    fun weekday(day: LocalDate): String = weekdayFormat.format(day)
    fun long(day: LocalDate): String = longFormat.format(day)
    fun month(day: LocalDate): String = monthFormat.format(day)
    fun time(moment: Instant): String = timeFormat.format(moment.atZone(zone))
    fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, dutch)

    /** "Vandaag", "Gisteren", or the date. */
    fun relative(day: LocalDate): String = when (ChronoUnit.DAYS.between(day, today())) {
        0L -> t("app.today")
        1L -> t("app.yesterday")
        -1L -> t("app.tomorrow")
        else -> if (day.year == today().year) weekday(day) else medium(day)
    }

    fun nowIso(): String = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()
}

object Numbers {
    private fun format(min: Int, max: Int) = NumberFormat.getNumberInstance(Dates.dutch).apply {
        minimumFractionDigits = min
        maximumFractionDigits = max
    }

    /** "€ 1.234,50" from cents. */
    fun euro(cents: Long): String = (if (cents < 0) "−" else "") + "€ " + format(2, 2).format(kotlin.math.abs(cents) / 100.0)
    fun euro(amount: Double): String = euro(Math.round(amount * 100))
    /** "1.234,5" with at most [decimals] decimals. */
    fun plain(value: Number, decimals: Int = 2): String = format(0, decimals).format(value)

    /** Reads what someone types in the Netherlands: "1.234,50", "12,5" and "12.5". */
    fun parse(text: String): Double? {
        val clean = text.trim().replace("€", "").replace(" ", "").replace("\u00a0", "")
        if (clean.isEmpty()) return null
        val normal = if (',' in clean) clean.replace(".", "").replace(',', '.')
        else if (Regex("-?\\d{1,3}(\\.\\d{3})+").matches(clean)) clean.replace(".", "") else clean
        return normal.toDoubleOrNull()
    }
}
