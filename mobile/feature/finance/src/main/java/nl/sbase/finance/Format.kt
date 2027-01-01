package nl.sbase.finance

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import nl.sbase.core.ui.Dates

/**
 * Money and dates of this module, as in `frontend/src/app/finance/lib/finance-format.ts`. Amounts are always exact to
 * the cent and the sign comes from the value; only [axis] rounds, for the labels next to the chart.
 */
object Money {
    const val MINUS = "−"
    const val NONE = "—"
    private const val MAX_CENTS = 1_000_000_000_000L
    private val INPUT = Regex("-?\\d+(?:[.,]\\d{1,2})?")

    private fun grouped(value: Long): String {
        val digits = value.toString()
        val text = StringBuilder(digits.length + digits.length / 3)
        digits.forEachIndexed { index, digit ->
            if (index > 0 && (digits.length - index) % 3 == 0) text.append('.')
            text.append(digit)
        }
        return text.toString()
    }

    /** "€ 1.234,56", without a sign. */
    fun plain(cents: Long): String {
        val value = abs(cents)
        return "€\u00a0${grouped(value / 100)},${(value % 100).toString().padStart(2, '0')}"
    }

    /** "−€ 12,05"; "—" when unknown. */
    fun exact(cents: Long?): String = if (cents == null) NONE else (if (cents < 0) MINUS else "") + plain(cents)

    /** "+€ 12,00" or "−€ 3,50". */
    fun signed(cents: Long?, plusZero: Boolean = false): String = when {
        cents == null -> NONE
        cents > 0 || (cents == 0L && plusZero) -> "+" + plain(cents)
        else -> exact(cents)
    }

    /** Spending, whatever sign it is stored with. */
    fun outgoing(cents: Long?): String = if (cents == null) NONE else (if (cents == 0L) "" else MINUS) + plain(cents)

    fun axis(cents: Long): String {
        val euros = abs(cents) / 100.0
        val sign = if (cents < 0) MINUS else ""
        if (euros >= 1000) {
            val tenths = Math.round(euros / 100)
            val rest = tenths % 10
            return "$sign€${grouped(tenths / 10)}${if (rest == 0L) "" else ",$rest"}k"
        }
        val whole = Math.round(euros)
        return (if (whole > 0) sign else "") + "€$whole"
    }

    fun count(value: Int): String = (if (value < 0) MINUS else "") + grouped(abs(value.toLong()))

    /** What an input starts with: "-12,05", or "3000" for whole euros when [short]. */
    fun input(cents: Long?, short: Boolean = false): String {
        if (cents == null) return ""
        val value = abs(cents)
        val decimals = if (short && value % 100 == 0L) "" else ",${(value % 100).toString().padStart(2, '0')}"
        return (if (cents < 0) "-" else "") + (value / 100) + decimals
    }

    /** Reads an input; null when it is not an amount. Exact, so never through a Double. */
    fun parse(text: String): Long? {
        val value = text.filterNot { it == '€' || it.isWhitespace() || it == '\u00a0' }
        if (!INPUT.matches(value)) return null
        val (whole, decimals) = value.removePrefix("-").split('.', ',').let { it[0] to it.getOrElse(1) { "" } }
        val cents = (whole.toLongOrNull()?.takeIf { it <= MAX_CENTS } ?: return null) * 100 + decimals.padEnd(2, '0').toLong()
        if (cents > MAX_CENTS) return null
        return if (value.startsWith("-")) -cents else cents
    }
}

object Days {
    private fun pattern(text: String) = DateTimeFormatter.ofPattern(text, Dates.dutch)
    private val label = pattern("EEE d MMM yyyy")
    private val dayMonth = pattern("d MMM")
    private val dayMonthYear = pattern("d MMM yyyy")
    private val monthLong = pattern("MMMM yyyy")
    private val monthShort = pattern("MMM yyyy")
    private val monthOnly = pattern("MMMM")
    private val numeric = pattern("dd-MM-yyyy")

    private fun DateTimeFormatter.show(day: LocalDate) = format(day).replace(".", "")
    fun parse(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** "vr 23 okt 2026" */
    fun label(day: LocalDate) = label.show(day)
    fun label(day: String?) = parse(day)?.let(::label) ?: Money.NONE
    /** "23 okt" */
    fun dayMonth(day: LocalDate) = dayMonth.show(day)
    /** "23 okt 2026" */
    fun full(day: LocalDate) = dayMonthYear.show(day)
    fun full(day: String?) = parse(day)?.let(::full) ?: Money.NONE
    /** "oktober 2026" */
    fun month(day: LocalDate) = monthLong.show(day)
    /** "okt 2026" */
    fun shortMonth(day: LocalDate) = monthShort.show(day)
    /** "oktober" */
    fun monthName(day: LocalDate) = monthOnly.show(day)
    /** "23-10-2026" */
    fun numeric(day: String?) = parse(day)?.let(numeric::format) ?: Money.NONE

    /** "3 – 9 okt 2026", "28 sep – 9 okt 2026", "28 dec 2025 – 9 jan 2026". */
    fun range(from: LocalDate, to: LocalDate): String = when {
        from == to -> full(from)
        from.year != to.year -> "${full(from)} – ${full(to)}"
        from.month == to.month -> "${from.dayOfMonth} – ${full(to)}"
        else -> "${dayMonth(from)} – ${full(to)}"
    }
}
