package nl.sbase.lists

import java.time.Instant
import java.time.LocalDate
import nl.sbase.core.ui.Dates
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// Port of `backend/src/shared/lists.ts` and the positions of `backend/src/shared/todo.ts`.

object Limits {
    const val NAME = 60
    const val TITLE = 2000
    const val AUTHOR = 120
    const val NOTE = 20_000
    const val URL = 4000
    const val PRICE_CENTS = 100_000_000L
    const val PAGE = 99_999
}

private val SPACES = Regex("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]+")
private val SCHEME = Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE)

fun normalizeLine(value: String): String = SPACES.replace(value, " ").trim()

fun normalizeUrl(value: String): String? {
    val text = value.trim()
    if (text.isEmpty() || SPACES.containsMatchIn(text) || text.length > Limits.URL) return null
    val url = (if (SCHEME.containsMatchIn(text)) text else "https://$text").toHttpUrlOrNull() ?: return null
    return url.toString().takeIf { '.' in url.host }
}

data class PriceRange(val min: Long, val max: Long)

data class WishTotal(val min: Long, val max: Long, val unpriced: Int)

fun wishPrice(wish: ListItem): PriceRange? {
    wish.options.firstOrNull { it.verdict == Verdict.CHOSEN && it.priceCents != null }?.priceCents?.let { return PriceRange(it, it) }
    wish.priceCents?.let { return PriceRange(it, maxOf(it, wish.priceMaxCents ?: it)) }
    val prices = wish.options.filter { it.verdict == Verdict.OPEN }.mapNotNull { it.priceCents }
    return if (prices.isEmpty()) null else PriceRange(prices.min(), prices.max())
}

fun wishTotal(wishes: List<ListItem>): WishTotal {
    val prices = wishes.map(::wishPrice)
    return WishTotal(prices.sumOf { it?.min ?: 0 }, prices.sumOf { it?.max ?: 0 }, prices.count { it == null })
}

fun weekdayOf(day: LocalDate): String = Schedule.weekdays[day.dayOfWeek.value - 1]

fun isDueOn(schedule: String, day: LocalDate) =
    schedule == Schedule.ALWAYS || schedule == Schedule.DAILY || schedule == weekdayOf(day)

/** The day a tick belongs to: empty for what is always due, so the other sections start fresh every day. */
fun checkDay(schedule: String, day: LocalDate): String = if (schedule == Schedule.ALWAYS) "" else day.toString()

data class Progress(val done: Int, val total: Int) {
    val isComplete get() = total > 0 && done == total
    val share get() = if (total == 0) 0f else done.toFloat() / total
}

fun runProgress(items: List<ListItem>, groups: List<ListGroup>, checks: List<ListCheck>, day: LocalDate): Progress {
    val schedules = groups.associate { it.id to it.schedule }
    val checked = checks.toSet()
    val due = items.mapNotNull { item ->
        val schedule = schedules[item.groupId] ?: Schedule.ALWAYS
        if (isDueOn(schedule, day)) ListCheck(item.id, checkDay(schedule, day)) else null
    }
    return Progress(due.count { it in checked }, due.size)
}

fun buildRunSnapshot(groups: List<ListGroup>, items: List<ListItem>, checks: List<ListCheck>, now: Instant): List<SnapshotGroup> {
    val day = now.atZone(Dates.zone).toLocalDate()
    val checked = checks.mapTo(HashSet()) { it.itemId }
    val known = groups.mapTo(HashSet()) { it.id }
    fun section(name: String?, rows: List<ListItem>, due: Boolean) = SnapshotGroup(
        name,
        rows.filter { due || it.id in checked }.sortedWith(byPosition).map { SnapshotItem(it.title, it.id in checked) },
    )
    val loose = section(null, items.filter { it.groupId == null || it.groupId !in known }, true)
    val named = groups.sortedWith(byPosition).map { group ->
        section(group.name, items.filter { it.groupId == group.id }, isDueOn(group.schedule, day))
    }
    return (listOf(loose) + named).filter { it.items.isNotEmpty() }
}

interface Positioned {
    val id: String
    val position: Double
}

val byPosition: Comparator<Positioned> = compareBy<Positioned> { it.position }.thenBy { it.id }

private const val STEP = 1.0
private const val MIN_GAP = 1e-9

data class Place(val id: String, val position: Double)

fun edgePosition(siblings: List<Positioned>, atStart: Boolean = false): Double = when {
    siblings.isEmpty() -> 0.0
    atStart -> siblings.minOf { it.position } - STEP
    else -> siblings.maxOf { it.position } + STEP
}

private fun between(before: Double?, after: Double?): Double? = when {
    before == null -> if (after == null) 0.0 else after - STEP
    after == null -> before + STEP
    after - before < MIN_GAP * 2 -> null
    else -> before + (after - before) / 2
}

/** The rows that get a new position when [id] is put in [order]; all of them when there is no room left in between. */
fun planMove(siblings: List<Positioned>, id: String, afterId: String?, beforeId: String?): List<Place> {
    val ordered = siblings.sortedWith(byPosition)
    val moved = ordered.firstOrNull { it.id == id } ?: return emptyList()
    val rest = ordered.filter { it.id != id }
    val anchor = afterId ?: beforeId
    val anchorAt = if (anchor == null) -1 else rest.indexOfFirst { it.id == anchor }
    if (anchor != null && anchorAt < 0) return emptyList()
    val at = if (anchor == null) 0 else anchorAt + if (afterId != null) 1 else 0
    val next = rest.take(at) + moved + rest.drop(at)
    if (next.map { it.id } == ordered.map { it.id }) return emptyList()
    between(rest.getOrNull(at - 1)?.position, rest.getOrNull(at)?.position)?.let { return listOf(Place(id, it)) }
    return next.mapIndexedNotNull { index, row ->
        val position = index * STEP
        if (row.position == position) null else Place(row.id, position)
    }
}
