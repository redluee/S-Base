package nl.sbase.lists

import java.net.URLDecoder
import java.text.NumberFormat
import kotlin.math.roundToLong
import nl.sbase.core.ui.Dates
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// Port of `frontend/src/app/lists/shared/parsers.ts`, `price.ts` and `quick-add-state.ts`.

/** What one typed or pasted line becomes. */
data class ItemInput(
    val title: String,
    val url: String? = null,
    val priceCents: Long? = null,
    val priceMaxCents: Long? = null,
    val author: String? = null,
    val note: String = "",
)

fun domainOf(url: String?): String? = url?.toHttpUrlOrNull()?.host?.removePrefix("www.")?.ifEmpty { null }

private val EXTENSION = Regex("\\.[a-z0-9]{2,5}$", RegexOption.IGNORE_CASE)
private val WORD = Regex("[a-z]{3,}", RegexOption.IGNORE_CASE)
private val HASH = Regex("^[0-9a-f]{12,}$", RegexOption.IGNORE_CASE)

fun titleFromUrl(url: String): String {
    val domain = domainOf(url) ?: return url
    val readable = url.toHttpUrlOrNull()?.encodedPathSegments.orEmpty().filter { it.isNotEmpty() }.reversed().map { part ->
        val text = runCatching { URLDecoder.decode(part.replace("+", "%2B"), "UTF-8") }.getOrDefault(part)
        text.replace(EXTENSION, "").replace(Regex("[-_+]+"), " ").trim()
    }
    val pick = readable.firstOrNull { WORD.containsMatchIn(it) && it.length <= 90 && !HASH.matches(it) } ?: return domain
    return pick.replaceFirstChar { it.uppercase(Dates.dutch) }
}

/** A readable title for a link whose page has not been read yet. */
fun displayTitle(title: String, url: String?): String = if (url != null && title == url) titleFromUrl(url) else title
val ListItem.shownTitle get() = displayTitle(title, url)
val ListOption.shownTitle get() = displayTitle(title, url)

private val WEB = Regex("^(https?://|www\\.)", RegexOption.IGNORE_CASE)
private val TOP_LEVEL = Regex("\\.[a-z]{2,}$", RegexOption.IGNORE_CASE)

private fun looksLikeUrl(token: String, explicitOnly: Boolean): String? {
    if (explicitOnly && !WEB.containsMatchIn(token)) return null
    val url = normalizeUrl(token) ?: return null
    return url.takeIf { TOP_LEVEL.containsMatchIn(domainOf(url).orEmpty()) }
}

private const val NUM = "(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"
private const val SUFFIX = "(?:,-|\\.-|-)?"
private val RANGE = Regex("(?:€\\s*)?$NUM\\s*$SUFFIX\\s*[-–—]\\s*(?:€\\s*)?$NUM\\s*$SUFFIX\\s*(?:euro|eur)?\\s*$", RegexOption.IGNORE_CASE)
private val EURO = Regex("(?:€\\s*$NUM|$NUM\\s*€|$NUM\\s*(?:euro|eur))\\s*$SUFFIX\\s*$", RegexOption.IGNORE_CASE)
private val DASHED = Regex("\\s$NUM\\s*[,.]-$")
private val BARE = Regex("\\s(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+[.,]\\d{2})$")
private val EURO_SIGN = Regex("€|eur", RegexOption.IGNORE_CASE)

private class Priced(val rest: String, val min: Long, val max: Long?)

private fun trailingPrice(text: String): Priced? {
    RANGE.find(text)?.takeIf { EURO_SIGN.containsMatchIn(it.value) }?.let { range ->
        val a = parseAmount(range.groupValues[1])
        val b = parseAmount(range.groupValues[2])
        if (a != null && b != null) return Priced(text.take(range.range.first), minOf(a, b), maxOf(a, b))
    }
    EURO.find(text)?.let { euro ->
        val cents = euro.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let(::parseAmount)
        if (cents != null) return Priced(text.take(euro.range.first), cents, null)
    }
    val bare = DASHED.find(text) ?: BARE.find(text) ?: return null
    return parseAmount(bare.groupValues[1])?.let { Priced(text.take(bare.range.first), it, null) }
}

private val TAIL = Regex("[\\s,:;–—-]+$")
private fun tidy(value: String) = normalizeLine(value).replace(TAIL, "").trim()

fun parseWishInput(input: String): ItemInput {
    val line = normalizeLine(input).take(Limits.TITLE)
    looksLikeUrl(line, false)?.let { return ItemInput(it, it) }
    val words = line.split(" ")
    val at = words.indexOfFirst { looksLikeUrl(it, true) != null }
    val url = words.getOrNull(at)?.let { looksLikeUrl(it, true) }
    val text = if (at < 0) line else words.filterIndexed { index, _ -> index != at }.joinToString(" ")
    val priced = trailingPrice(text)
    val title = tidy(priced?.rest ?: text)
    if (title.isEmpty()) return if (url != null) ItemInput(url, url, priced?.min, priced?.max) else ItemInput(line)
    return ItemInput(title, url, priced?.min, priced?.max)
}

private const val QUOTE_OPEN = "\"“„«‘'‚»"
private const val QUOTE_CLOSE = "\"”“»‘'’«"
private val SEPARATOR = Regex("\\s[-–—]\\s(?!.*\\s[-–—]\\s)")

private fun opens(text: String) = text.isNotEmpty() && text.first() in QUOTE_OPEN
private fun closes(text: String) = text.isNotEmpty() && text.last() in QUOTE_CLOSE

private fun stripQuotes(value: String): String {
    val text = value.trim()
    return when {
        text.length > 1 && opens(text) && closes(text) -> text.substring(1, text.length - 1)
        opens(text) && !closes(text) -> text.drop(1)
        else -> text
    }.trim()
}

fun parseQuoteInput(input: String): ItemInput {
    val line = normalizeLine(input).take(Limits.TITLE)
    SEPARATOR.find(line)?.let { match ->
        val quote = line.take(match.range.first).trim()
        val author = line.substring(match.range.last + 1).trim()
        val splits = !(opens(quote) && !closes(quote))
        if (splits && stripQuotes(quote).isNotEmpty() && author.isNotEmpty()) {
            return ItemInput(stripQuotes(quote), author = author.take(Limits.AUTHOR))
        }
    }
    return ItemInput(stripQuotes(line).ifEmpty { line })
}

fun splitLines(input: String): List<String> = input.lines().map(::normalizeLine).filter { it.isNotEmpty() }

/** Several lines at once, or null when it is just one. */
fun pastedLines(text: String): List<String>? = splitLines(text).takeIf { it.size > 1 }

fun parseFor(list: SList, line: String): ItemInput = when {
    list.kind == Kind.WISHLIST -> parseWishInput(line)
    list.kind == Kind.COLLECTION && (list.style == Style.QUOTES || list.style == Style.STAGES) -> parseQuoteInput(line)
    list.kind == Kind.COLLECTION && list.style == Style.LINKS -> parseWishInput(line).let { ItemInput(it.title, it.url) }
    else -> ItemInput(normalizeLine(line).take(Limits.TITLE))
}

fun parseLines(list: SList, lines: List<String>): List<ItemInput> = lines.map { parseFor(list, it) }.filter { it.title.isNotBlank() }

fun needsPreview(list: SList, input: ItemInput): Boolean =
    input.url != null && (input.title == input.url || (list.kind == Kind.WISHLIST && input.priceCents == null))

/** What another app shared, as rows for [list]: one with the link and the text around it, or one per line. */
fun parseShared(list: SList, shared: String): List<ItemInput> {
    val words = shared.split(SPLIT).filter { it.isNotEmpty() }
    val at = words.indexOfFirst { looksLikeUrl(it, true) != null }
    val url = words.getOrNull(at)?.let { looksLikeUrl(it, true) }
    if (url == null) {
        val whole = list.style == Style.QUOTES
        return parseLines(list, if (whole) listOf(shared) else splitLines(shared))
    }
    if (list.kind == Kind.WISHLIST || list.style == Style.LINKS) return parseLines(list, listOf(shared))
    val text = words.filterIndexed { index, _ -> index != at }.joinToString(" ")
    val input = if (text.isBlank()) ItemInput(url) else parseFor(list, text)
    return listOf(
        if (list.kind == Kind.CHECKLIST) input.copy(title = if (text.isBlank()) titleFromUrl(url) else input.title, note = url)
        else input.copy(url = url),
    )
}

private val SPLIT = Regex("\\s+")
fun hasLink(text: String) = text.split(SPLIT).any { looksLikeUrl(it, true) != null }

private val AMOUNT = Regex("^(?:\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)$")
private val THOUSANDS = Regex("^\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?$")

fun parseAmount(raw: String): Long? {
    val text = raw.trim()
    if (!AMOUNT.matches(text)) return null
    val plain = (if (THOUSANDS.matches(text)) text.replace(".", "") else text).replace(",", ".")
    return (plain.toDouble() * 100).roundToLong().takeIf { it in 0..Limits.PRICE_CENTS }
}

private val EURO_WORD = Regex("€|eur(o)?", RegexOption.IGNORE_CASE)

fun parsePriceInput(value: String): Long? {
    val clean = value.replace(EURO_WORD, "").replace(",-", "").replace(".-", "").removeSuffix("-").trim()
    return if (clean.isEmpty()) null else parseAmount(clean)
}

private fun money(decimals: Int) = NumberFormat.getNumberInstance(Dates.dutch).apply {
    minimumFractionDigits = decimals
    maximumFractionDigits = decimals
}

fun formatPrice(cents: Long): String = "€ " + if (cents % 100 == 0L) money(0).format(cents / 100) else money(2).format(cents / 100.0)
fun formatRange(range: PriceRange): String =
    if (range.min == range.max) formatPrice(range.min) else "${formatPrice(range.min)} – ${formatPrice(range.max)}"

fun priceInputValue(cents: Long?): String = when {
    cents == null -> ""
    cents % 100 == 0L -> (cents / 100).toString()
    else -> "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"
}

/** The result of two price fields; [bad] says which one cannot be read. */
data class PriceEntry(val min: Long? = null, val max: Long? = null, val bad: Bad? = null) {
    enum class Bad { Min, Max }
}

fun resolvePrice(minText: String, maxText: String): PriceEntry {
    val min = parsePriceInput(minText)
    if (minText.isNotBlank() && min == null) return PriceEntry(bad = PriceEntry.Bad.Min)
    val max = parsePriceInput(maxText)
    if (maxText.isNotBlank() && max == null) return PriceEntry(bad = PriceEntry.Bad.Max)
    return when {
        min == null -> PriceEntry()
        max == null || max == min -> PriceEntry(min)
        else -> PriceEntry(minOf(min, max), maxOf(min, max))
    }
}
