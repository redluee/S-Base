package nl.sbase.finance

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import kotlin.math.abs

/** Ported from `frontend/src/app/finance/lib/finance-activity.ts` and `finance-search.ts`. */
enum class Kind(val key: String) { In("in"), Out("out"), Transfer("transfer") }
enum class Sort(val key: String) { Newest("newest"), Oldest("oldest"), Largest("largest"), Smallest("smallest") }
enum class Grouping(val key: String) { Day("day"), Source("source"), Account("account"), Type("type"), None("none") }

/** Own transfers never count as income or spending. */
val Transaction.kind get() = if (internalTransfer) Kind.Transfer else if (amountCents > 0) Kind.In else Kind.Out

@Immutable
data class Search(
    val name: String = "",
    val min: String = "",
    val max: String = "",
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    /** A payment type, or [UNKNOWN_METHOD] for rows that were imported before it was kept. */
    val method: String? = null,
) {
    val isActive get() = name.isNotBlank() || filters > 0
    /** How many filters are on, apart from the name. */
    val filters get() = listOf(min.isNotBlank() || max.isNotBlank(), from != null || to != null, method != null).count { it }

    val error: String?
        get() {
            val low = bound(min)
            val high = bound(max)
            return when {
                (min.isNotBlank() && low == null) || (max.isNotBlank() && high == null) -> "finance.invalidMoney"
                low != null && high != null && low > high -> "finance.search.amountOrder"
                from != null && to != null && from > to -> "finance.search.dateOrder"
                else -> null
            }
        }

    private fun bound(text: String) = Money.parse(text)?.let(::abs)

    /** Amounts compare without their sign. Only a start date means that single day. */
    fun matching(book: Book): List<Transaction> {
        if (error != null) return emptyList()
        val words = name.lowercase().split(' ', '\n', '\t', '\u00a0').filter { it.isNotEmpty() }
        val low = bound(min) ?: 0
        val high = bound(max) ?: Long.MAX_VALUE
        val first = from?.toString() ?: ""
        val last = (to ?: from)?.toString() ?: "9999"
        val texts = if (words.isEmpty()) null else book.texts
        return book.rows.filterIndexed { index, row ->
            abs(row.amountCents) in low..high && row.date in first..last &&
                (method == null || (row.method ?: UNKNOWN_METHOD) == method) &&
                (texts == null || words.all { it in texts[index] })
        }
    }

    companion object {
        const val UNKNOWN_METHOD = "unknown"
    }
}

sealed interface ActivityItem {
    data class Header(val key: String, val first: Transaction, val count: Int, val netCents: Long, val movedCents: Long) : ActivityItem
    data class Row(val entry: Transaction, val isFirst: Boolean, val isLast: Boolean) : ActivityItem
}

@Immutable
class Activity(val items: List<ActivityItem>, val count: Int, val incomeCents: Long, val spendingCents: Long)

private class Group(val key: String) {
    val rows = ArrayList<Transaction>()
    var net = 0L
    var moved = 0L
    val size get() = rows.sumOf { abs(it.amountCents) }
}

private fun orderOf(sort: Sort): Comparator<Transaction>? = when (sort) {
    Sort.Newest -> null
    Sort.Oldest -> Book.newestFirst.reversed()
    Sort.Largest -> compareByDescending<Transaction> { abs(it.amountCents) }.then(Book.newestFirst)
    Sort.Smallest -> compareBy<Transaction> { abs(it.amountCents) }.then(Book.newestFirst)
}

/** The list as it is shown: [rows] must be newest first. Runs over years of transactions, so never on the main thread. */
fun buildActivity(rows: List<Transaction>, kind: Kind?, sort: Sort, grouping: Grouping): Activity {
    val chosen = if (kind == null) rows else rows.filter { it.kind == kind }
    val list = orderOf(sort)?.let(chosen::sortedWith) ?: chosen
    var income = 0L
    var spending = 0L
    val groups = LinkedHashMap<String, Group>()
    for (row in list) {
        val key = when (grouping) {
            Grouping.Day -> row.date
            Grouping.Source -> counterpartyName(row.name)
            Grouping.Account -> row.accountId.toString()
            Grouping.Type -> row.kind.key
            Grouping.None -> ""
        }
        val group = groups.getOrPut(key) { Group(key) }
        group.rows += row
        when (row.kind) {
            Kind.In -> income += row.amountCents
            Kind.Out -> spending -= row.amountCents
            Kind.Transfer -> group.moved += abs(row.amountCents)
        }
        if (row.kind != Kind.Transfer) group.net += row.amountCents
    }
    val ordered = when (grouping) {
        Grouping.Day -> if (sort == Sort.Oldest) groups.values.sortedBy { it.key } else groups.values.sortedByDescending { it.key }
        Grouping.None -> groups.values.toList()
        else -> groups.values.map { it to it.size }.sortedWith(compareByDescending<Pair<Group, Long>> { it.second }.thenBy { it.first.key }).map { it.first }
    }
    val items = ArrayList<ActivityItem>(list.size + ordered.size)
    for (group in ordered) {
        if (grouping != Grouping.None) items += ActivityItem.Header(group.key, group.rows.first(), group.rows.size, group.net, group.moved)
        group.rows.forEachIndexed { index, row -> items += ActivityItem.Row(row, index == 0, index == group.rows.lastIndex) }
    }
    return Activity(items, list.size, income, spending)
}
