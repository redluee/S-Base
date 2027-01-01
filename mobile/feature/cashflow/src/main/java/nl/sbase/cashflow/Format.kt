package nl.sbase.cashflow

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Collator
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

private const val NBSP = '\u00a0'

private fun numbers(min: Int, max: Int) = NumberFormat.getNumberInstance(Dates.dutch).apply {
    minimumFractionDigits = min
    maximumFractionDigits = max
    roundingMode = RoundingMode.HALF_UP
}

private fun money(amount: Double, decimals: Int): String {
    val value = BigDecimal.valueOf(amount).setScale(decimals, RoundingMode.HALF_UP)
    return "€$NBSP" + (if (value.signum() < 0) "-" else "") + numbers(2, decimals).format(value.abs())
}

/** "€ 1.234,56", always with its cents. */
fun euro(amount: Double) = money(amount, 2)

/** A price per hour, kilometre or piece, which can be finer than a cent: "€ 0,225". */
fun price(amount: Double) = money(amount, 4)

fun whole(amount: Double): String = numbers(0, 0).format(amount)

/** "1 factuur" or "2 facturen": a text key, with its singular under the same key ending in "One". */
fun count(key: String, count: Int, vararg values: Pair<String, Any>) =
    t(if (count == 1) "${key}One" else key, *values, "count" to count)

private val LONG_MONTHS = listOf(
    "januari", "februari", "maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december",
)
private val SHORT_MONTHS = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")

enum class DateStyle { Long, Short, Day }

fun dateText(day: LocalDate, style: DateStyle = DateStyle.Short) = when (style) {
    DateStyle.Long -> "${day.dayOfMonth} ${LONG_MONTHS[day.monthValue - 1]} ${day.year}"
    DateStyle.Short -> "${day.dayOfMonth} ${SHORT_MONTHS[day.monthValue - 1]} ${day.year}"
    DateStyle.Day -> "${day.dayOfMonth} ${SHORT_MONTHS[day.monthValue - 1]}"
}

fun dateText(moment: Long?, style: DateStyle = DateStyle.Short, empty: String = "—") =
    if (moment == null || moment == 0L) empty else dateText(dayOf(moment), style)

/** "december 2026" for the key "2026-12". */
fun monthText(month: String): String {
    val value = YearMonth.parse(month)
    return "${LONG_MONTHS[value.monthValue - 1]} ${value.year}"
}

fun monthName(index: Int) = LONG_MONTHS[index]
fun monthShort(index: Int) = SHORT_MONTHS[index]

private val TYPED_NUMBER = Regex("""\d*(?:[.,]\d+)*[.,]?""")
private val DOT_THOUSANDS = Regex("""[1-9]\d{0,2}(?:\.\d{3})+""")

/**
 * Reads a typed amount the Dutch way: "1.234,56", "24,20" and "24.20" all work. Null when it is not a number.
 * A single dot followed by three digits groups thousands ("1.250"), unless the number starts with a zero.
 */
fun parseAmount(text: String): Double? {
    val typed = text.filterNot { it.isWhitespace() || it == '€' || it == NBSP }.replaceFirst("−", "-")
    if (typed.startsWith("-")) return if (typed.getOrNull(1) == '-') null else parseAmount(typed.drop(1))?.let { 0.0 - it }
    if (!TYPED_NUMBER.matches(typed) || typed.none(Char::isDigit)) return null
    val decimalAt = maxOf(typed.lastIndexOf(','), typed.lastIndexOf('.'))
    if (decimalAt == -1) return typed.toDouble()
    if (typed[decimalAt] == '.' && DOT_THOUSANDS.matches(typed)) return typed.replace(".", "").toDouble()
    val whole = typed.take(decimalAt)
    val grouped = Regex(if (typed[decimalAt] == ',') """\d{1,3}(?:\.\d{3})+""" else """\d{1,3}(?:,\d{3})+""")
    if (whole.any { it == '.' || it == ',' } && !grouped.matches(whole)) return null
    return "${whole.filter(Char::isDigit).ifEmpty { "0" }}.${typed.drop(decimalAt + 1).ifEmpty { "0" }}".toDouble()
}

private fun plain(value: Double) = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

/** The text of an amount in a field: "82,50", "75", "0,225" or, for a quantity, "7,5". */
fun amountText(value: Double?, isMoney: Boolean = true): String {
    if (value == null) return ""
    val cents = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
    val showsCents = isMoney && value % 1.0 != 0.0 && cents.toDouble() == value
    return (if (showsCents) cents.toPlainString() else plain(value)).replace('.', ',')
}

fun quantityText(value: Double) = amountText(value, isMoney = false)

private val collator: Collator = Collator.getInstance(Dates.dutch).apply { strength = Collator.TERTIARY }
val byDutchName = Comparator<String> { a, b -> synchronized(collator) { collator.compare(a, b) } }

/** "2026-9" before "2026-10", as people count. */
val byNumber = Comparator<String> { a, b ->
    val left = PARTS.findAll(a).map { it.value }.toList()
    val right = PARTS.findAll(b).map { it.value }.toList()
    for (index in 0 until minOf(left.size, right.size)) {
        val x = left[index]
        val y = right[index]
        val order = if (x[0].isDigit() && y[0].isDigit()) x.toBigDecimal().compareTo(y.toBigDecimal()) else byDutchName.compare(x, y)
        if (order != 0) return@Comparator order
    }
    left.size - right.size
}
private val PARTS = Regex("""\d+|\D+""")

private val ACCENTS = mapOf(
    'a' to "áàâäãå", 'c' to "ç", 'e' to "éèêë", 'i' to "íìîï", 'n' to "ñ", 'o' to "óòôöõ", 'u' to "úùûü", 'y' to "ýÿ",
).flatMap { (plain, letters) -> letters.map { it to plain } }.toMap()

/** Mirrors `backend/src/shared/search.ts`. */
fun normalized(text: String) = buildString(text.length) {
    for (char in java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC).lowercase(Locale.ROOT)) {
        if (char != ' ' && char != '-' && char != '/') append(ACCENTS[char] ?: char)
    }
}

/** Whether every word that was typed is somewhere in the texts of a record. Accents and capitals don't matter. */
fun matches(query: String, texts: List<String?>): Boolean {
    val words = query.split(Regex("\\s+")).map(::normalized).filter(String::isNotEmpty)
    if (words.isEmpty()) return true
    val text = texts.joinToString(" ") { normalized(it.orEmpty()) }
    return words.all { it in text }
}

/** An amount the ways it can be typed: "1210.50", "1210,50" and "€1.210,50". */
fun amountTexts(amount: Double): List<String> {
    val text = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toPlainString()
    return listOf(text, text.replace('.', ','), euro(amount).filterNot { it.isWhitespace() || it == NBSP })
}

/** A date the way people type it, with at least a month. */
data class TypedDate(val day: Int?, val month: Int, val year: Int?) {
    fun isOn(moment: Long) = dayOf(moment).let {
        it.monthValue == month && (day ?: it.dayOfMonth) == it.dayOfMonth && (year ?: it.year) == it.year
    }
}

data class TakenDate(val date: TypedDate, val written: String, val rest: String)

private val NUMERIC_DATE = Regex("""(\d{1,2})[-/](\d{1,2})(?:[-/](\d{4}|\d{2}))?""")

private fun monthNumber(word: String): Int {
    val name = word.removeSuffix(".")
    if (name == "mrt") return 3
    return if (name.length < 3) 0 else LONG_MONTHS.indexOfFirst { it.startsWith(name) } + 1
}

private fun numericDate(word: String): TypedDate? {
    val (day, month, year) = NUMERIC_DATE.matchEntire(word)?.destructured ?: return null
    if (day.toInt() !in 1..31 || month.toInt() !in 1..12) return null
    return TypedDate(day.toInt(), month.toInt(), year.toIntOrNull()?.takeIf { it > 0 }?.let { if (it < 100) 2000 + it else it })
}

/** Takes a date like "20 dec", "december 2026" or "20-12-2026" out of a search, with the words that are left. */
fun takeDate(query: String): TakenDate? {
    val words = query.lowercase().split(Regex("\\s+")).filter(String::isNotEmpty)
    fun taken(date: TypedDate, from: Int, to: Int) =
        TakenDate(date, words.subList(from, to + 1).joinToString(""), (words.take(from) + words.drop(to + 1)).joinToString(" "))
    words.forEachIndexed { index, word ->
        numericDate(word)?.let { return taken(it, index, index) }
        val month = monthNumber(word)
        if (month == 0) return@forEachIndexed
        val day = words.getOrNull(index - 1)?.takeIf { it.length <= 2 }?.toIntOrNull()?.takeIf { it in 1..31 }
        val year = words.getOrNull(index + 1)?.takeIf { it.length == 4 }?.toIntOrNull()
        return taken(TypedDate(day, month, year), if (day != null) index - 1 else index, if (year != null) index + 1 else index)
    }
    return null
}

private val ADDRESS = Regex("""[^\s@<>]+@[^\s@<>]+\.[^\s@<>]+""")
private val NAMED = Regex("""[^<>@]+<([^<>]+)>""")

/** One or more mail addresses, with a comma or semicolon in between. Null when one of them is no address. */
fun readRecipients(text: String): String? {
    val recipients = text.split(',', ';').map(String::trim).filter(String::isNotEmpty)
    val valid = recipients.isNotEmpty() && recipients.all { ADDRESS.matches(NAMED.matchEntire(it)?.groupValues?.get(1) ?: it) }
    return if (valid) recipients.joinToString(", ") else null
}

fun joined(vararg parts: String?) = parts.filterNot(String?::isNullOrEmpty).joinToString(" · ")
