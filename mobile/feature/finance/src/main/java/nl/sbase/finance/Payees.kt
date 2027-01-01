package nl.sbase.finance

import androidx.compose.runtime.Immutable
import kotlin.math.abs

/**
 * Income or spending per counterparty. The server knows account numbers that are not part of a transaction; until its
 * answer is there, and offline, this groups by what the phone knows. Totals are the same either way. Ported from
 * `backend/src/modules/finance/breakdown.ts` and `breakdown-names.ts`.
 */
private val IBAN = Regex("\\bIBAN:\\s*([A-Z]{2}\\d{2}[A-Z0-9]{4,30})\\b", RegexOption.IGNORE_CASE)
private val WORD_BREAK = Regex("[^\\p{L}\\p{N}]+")
private val VIA = Regex("\\s(?:via|by)\\s")
private val NUMBER = Regex("\\d+")
private val LEGAL_FORMS = setOf("bv", "nv", "vof", "cv")
private val COMMON_WORDS = setOf(
    "bv", "nv", "vof", "cv", "ltd", "limited", "gmbh", "sarl", "inc", "llc", "and", "the", "van", "der", "den", "het", "inz", "inzake",
    "stichting", "nederland", "netherlands", "europe", "international", "internationaal", "holding", "group", "services", "payments",
    "payment", "bank", "store", "shop", "online",
)

internal fun payeeName(name: String): String {
    val plain = counterpartyName(name)
    val words = plain.split(VIA, limit = 2).first().replace(".", "").split(WORD_BREAK)
        .filter { it.isNotEmpty() && it !in LEGAL_FORMS && !NUMBER.matches(it) }
    return words.joinToString(" ").ifEmpty { plain }
}

/** Names of one account number that belong to the same payee share a word that says something. */
internal fun payeeClusters(payees: Collection<String>): Map<String, String> {
    val unique = payees.distinct()
    val compact = unique.map { it.replace(" ", "") }
    val words = unique.map { payee -> payee.split(' ').filter { it.length >= 3 && it !in COMMON_WORDS }.toSet() }
    val parent = IntArray(unique.size) { it }
    fun root(index: Int): Int {
        var at = index
        while (parent[at] != at) at = parent[at]
        return at
    }
    for (a in unique.indices) for (b in a + 1 until unique.size) {
        if (compact[a] == compact[b] || words[a].any { it in words[b] }) parent[root(b)] = root(a)
    }
    return unique.indices.associate { unique[it] to unique[root(it)] }
}

fun localBreakdown(rows: List<Transaction>, income: Boolean): Breakdown {
    class Entry(val row: Transaction, val iban: String?, val payee: String)

    val entries = rows.filter { !it.internalTransfer && (if (income) it.amountCents > 0 else it.amountCents < 0) }
        .map { Entry(it, IBAN.find(it.description)?.groupValues?.get(1)?.uppercase(), payeeName(it.name)) }
    val clusters = entries.filter { it.iban != null }.groupBy { it.iban!! }.mapValues { (_, list) -> payeeClusters(list.map { it.payee }) }
    fun clusterKey(iban: String, payee: String) = "iban:$iban:${clusters[iban]?.get(payee)}"
    val byPayee = HashMap<String, MutableSet<String>>()
    for (entry in entries) if (entry.iban != null) byPayee.getOrPut(entry.payee) { HashSet() } += clusterKey(entry.iban, entry.payee)
    val groups = LinkedHashMap<String, BreakdownGroup>()
    for (entry in entries) {
        val key = entry.iban?.let { clusterKey(it, entry.payee) } ?: byPayee[entry.payee]?.singleOrNull() ?: "name:${entry.payee}"
        val group = groups[key] ?: BreakdownGroup(key)
        groups[key] = group.copy(
            name = group.name.ifEmpty { entry.row.name.trim() },
            iban = group.iban ?: entry.iban,
            totalCents = group.totalCents + abs(entry.row.amountCents),
            count = group.count + 1,
        )
    }
    return Breakdown(entries.sumOf { abs(it.row.amountCents) }, entries.size, groups.values.toList())
}

@Immutable
data class BreakdownItem(
    val key: String,
    val rank: String,
    val name: String,
    val iban: String,
    val count: Int,
    val totalCents: Long,
    val share: String,
    /** Length of the bar compared with the largest, from 0 to 1. */
    val width: Float,
)

/** Searching is offered when there are more counterparties than this. */
const val BREAKDOWN_SEARCH_MIN = 6

internal fun sharePercent(part: Long, total: Long): String {
    if (total <= 0) return "0%"
    val ratio = part * 100.0 / total
    return if (ratio > 0 && ratio < 1) "<1%" else "${Math.round(ratio)}%"
}

internal fun formatIban(iban: String?): String {
    val compact = iban.orEmpty().filterNot { it.isWhitespace() }.uppercase()
    return if (Regex("[A-Z]{2}\\d{2}[A-Z0-9]+").matches(compact)) compact.chunked(4).joinToString(" ") else compact
}

fun breakdownItems(breakdown: Breakdown): List<BreakdownItem> {
    val ranked = breakdown.groups.filter { it.totalCents > 0 }
        .sortedWith(compareByDescending<BreakdownGroup> { it.totalCents }.thenByDescending { it.count }.thenBy { it.name.lowercase() })
    val largest = ranked.firstOrNull()?.totalCents ?: 1
    return ranked.mapIndexed { index, group ->
        BreakdownItem(
            group.key, (index + 1).toString().padStart(2, '0'), group.name, formatIban(group.iban), group.count, group.totalCents,
            sharePercent(group.totalCents, breakdown.totalCents), maxOf(0.02f, group.totalCents.toFloat() / largest),
        )
    }
}

fun filterBreakdown(items: List<BreakdownItem>, query: String): List<BreakdownItem> {
    val terms = query.lowercase().split(' ').filter { it.isNotBlank() }
    if (terms.isEmpty()) return items
    return items.filter { item ->
        val text = "${item.name} ${item.iban}".lowercase()
        val compact = text.replace(" ", "")
        terms.all { it in text || it in compact }
    }
}
