package nl.sbase.finance

import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store

/** All transactions, newest first, and all balances. */
class Book(rows: List<Transaction>, val history: History, val total: Int = rows.size) {
    val rows: List<Transaction> = rows.distinctBy { it.id }.sortedWith(newestFirst)

    /** What a search looks through, lowercase. Made when someone searches for the first time. */
    val texts: Array<String> by lazy { Array(this.rows.size) { with(this.rows[it]) { "$name $description".lowercase() } } }
    private val keys = ConcurrentHashMap<Pair<Long, String>, String>()

    /** The last day with a transaction, per account. */
    val lastImported: Map<Long, String> by lazy {
        HashMap<Long, String>().apply { for (row in this@Book.rows) putIfAbsent(row.accountId, row.date) }
    }

    fun keyOf(row: Transaction): String = keys.getOrPut(row.accountId to row.name) { sourceKey(row.accountId, row.name) }

    /** Transactions from [from] up to and including [to], newest first. */
    fun between(from: LocalDate, to: LocalDate): List<Transaction> {
        val first = firstAtOrBefore(to.toString())
        val after = firstAtOrBefore(from.minusDays(1).toString())
        return if (first >= after) emptyList() else rows.subList(first, after)
    }

    private fun firstAtOrBefore(date: String): Int {
        var low = 0
        var high = rows.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (rows[middle].date > date) low = middle + 1 else high = middle
        }
        return low
    }

    fun payments(entry: Subscription): List<Transaction> {
        val sources = entry.sourceKeys.toHashSet()
        val accounts = entry.accountIds.toHashSet()
        return rows.filter { it.amountCents < 0 && !it.internalTransfer && it.accountId in accounts && keyOf(it) in sources }
    }

    /** Spending that counts against the budget of this month: everything but own transfers and active subscriptions. */
    fun budgetRows(month: LocalDate, end: LocalDate, subscriptions: Subscriptions): List<Transaction> {
        val fixed = subscriptions.entries.filter { it.active }.flatMap { it.sourceKeys }.toHashSet()
        return between(month.withDayOfMonth(1), end).filter { it.amountCents < 0 && !it.internalTransfer && keyOf(it) !in fixed }
    }

    /** Whether this still holds everything that the server has now. */
    fun matches(data: FinanceData, probe: TransactionPage?): Boolean {
        if (rows.size != total) return false
        if (probe != null && (probe.total != total || probe.entries.firstOrNull() != rows.firstOrNull())) return false
        val own = history.tracks.filterNot { it.account.inferred }.associateBy { it.account.id }
        if (own.size != data.accounts.size) return false
        if (data.accounts.any { own[it.id]?.account?.openingDate != it.openingDate }) return false
        val days = HashMap<String, Int>()
        return data.observations.all { row ->
            val index = days.getOrPut(row.date) {
                Days.parse(row.date)?.takeIf { it in history.start..history.end }?.let(history::indexOf) ?: -1
            }
            index >= 0 && own[row.accountId]?.balanceAt(index) == row.balanceCents
        }
    }

    companion object {
        val newestFirst = compareByDescending<Transaction> { it.date }.thenByDescending { it.id }
    }
}

/**
 * Keeps the [Book] of the user on the phone. Every screen calculates from it, so periods, searches and payment
 * histories open at once and without a connection. It is loaded again only when a small question to the server shows
 * that something changed.
 */
class Ledger(private val core: Core) {
    data class State(val book: Book? = null, val busy: Boolean = false, val error: ApiException? = null)

    private val current = MutableStateFlow(State())
    private val working = Mutex()
    val state: StateFlow<State> = current

    /** Shows what is on the phone, then brings it up to date when needed or [force]d. */
    suspend fun sync(force: Boolean = false) = working.withLock {
        if (current.value.book == null) stored()?.let { current.value = State(it, busy = true) }
        current.value = current.value.copy(busy = true)
        val failure = try {
            update(force)
            null
        } catch (error: ApiException) {
            error
        }
        current.value = current.value.copy(busy = false, error = failure)
    }

    private suspend fun update(force: Boolean) {
        if (!force) {
            val data = core.store.peek(FinanceDocs.data) ?: run {
                core.store.refresh(FinanceDocs.data)?.let { throw it }
                core.store.peek(FinanceDocs.data) ?: return
            }
            val probe = core.api.get<TransactionPage>("/finance/transactions?pageSize=1")
            if (holds(current.value.book, data, probe)) return
            // Background work may have stored newer pages than the ones in memory.
            val stored = stored()
            if (holds(stored, data, probe)) {
                current.value = current.value.copy(book = stored)
                return
            }
        }
        reload()
    }

    private suspend fun holds(book: Book?, data: FinanceData, probe: TransactionPage) =
        book != null && withContext(Dispatchers.Default) { book.matches(data, probe) }

    private suspend fun reload() = coroutineScope {
        val history = async { core.store.refresh(FinanceDocs.history) }
        core.store.refresh(FinanceDocs.transactions(1))?.let { throw it }
        val total = core.store.peek(FinanceDocs.transactions(1))?.total ?: 0
        val lanes = Semaphore(3)
        (2..pagesFor(total)).map { page -> async { lanes.withPermit { core.store.refresh(FinanceDocs.transactions(page)) } } }
            .awaitAll().firstNotNullOfOrNull { it }?.let { throw it }
        history.await()?.let { throw it }
        stored()?.let { current.value = current.value.copy(book = it) }
    }

    private suspend fun stored(): Book? {
        val first = core.store.peek(FinanceDocs.transactions(1)) ?: return null
        val history = core.store.peek(FinanceDocs.history) ?: return null
        val rest = (2..pagesFor(first.total)).mapNotNull { core.store.peek(FinanceDocs.transactions(it)) }
        return withContext(Dispatchers.Default) { Book(first.entries + rest.flatMap { it.entries }, history, first.total) }
    }

}

private fun pagesFor(total: Int) = (total + PAGE_SIZE - 1) / PAGE_SIZE

/** The pages after the first, when the ones on the phone do not fit together. */
internal suspend fun missingPages(store: Store): List<Doc<*>> {
    val first = store.peek(FinanceDocs.transactions(1)) ?: return emptyList()
    val rest = (2..pagesFor(first.total)).map(FinanceDocs::transactions)
    val ids = first.entries.mapTo(HashSet()) { it.id }
    for (doc in rest) store.peek(doc)?.entries?.mapTo(ids) { it.id }
    return if (ids.size == first.total) emptyList() else rest
}
