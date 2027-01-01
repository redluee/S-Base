package nl.sbase.finance

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the server answers for one period (`FinanceDashboard`), made on the phone so that any period opens at once. */
@Immutable
class Report(
    val start: LocalDate,
    val end: LocalDate,
    /** The total on each day, or null when the balance of an account is unknown that day. */
    val totals: List<Long?>,
    /** The total just before the period. */
    val opening: Long?,
    val closing: Long?,
    val accounts: List<AccountBalance>,
    val complete: Boolean,
    val changeCents: Long?,
    val activity: PeriodActivity,
    /** The most recent day with a balance or a transaction. */
    val latest: LocalDate?,
) {
    val days get() = totals.size
    fun dateAt(index: Int): LocalDate = start.plusDays(index.toLong())
    val missing: List<Account> get() = if (complete) emptyList() else accounts.filter { it.balanceCents == null }.map { it.account }
    val netCents: Long? get() = changeCents ?: activity.takeIf { it.count > 0 }?.let { it.incomeCents - it.spendingCents }
}

@Immutable
data class AccountBalance(val account: Account, val balanceCents: Long?, val lastDate: LocalDate?)

@Immutable
data class PeriodActivity(
    val incomeCents: Long,
    val spendingCents: Long,
    val count: Int,
    val transfers: Int,
    val perAccount: Map<Long, Flow>,
)

@Immutable
data class Flow(val incomeCents: Long, val spendingCents: Long)

private fun History.accountsOn(date: LocalDate): List<AccountBalance> {
    val index = indexOf(date)
    return tracks.filter { it.openingDay == null || it.openingDay <= date }
        .map { AccountBalance(it.account, it.balanceAt(index), it.lastDateAt(index)) }
}

private fun List<AccountBalance>.total(): Long? = mapNotNull { it.balanceCents }.takeIf { it.isNotEmpty() }?.sum()

/** Ported from `compare` in `backend/src/modules/finance/calculations.ts`. */
private fun changeBetween(from: LocalDate, first: List<AccountBalance>, to: LocalDate, last: List<AccountBalance>): Long? {
    if (from >= to || first.isEmpty() || last.isEmpty()) return null
    if (first.map { it.account.id }.toSet() != last.map { it.account.id }.toSet()) return null
    if ((first + last).any { it.balanceCents == null }) return null
    val later = last.associateBy { it.account.id }
    if (first.all { later[it.account.id]?.lastDate == it.lastDate }) return null
    return last.total()!! - first.total()!!
}

fun activityOf(rows: List<Transaction>): PeriodActivity {
    var income = 0L
    var spending = 0L
    var transfers = 0
    val accounts = HashMap<Long, LongArray>()
    for (row in rows) {
        if (row.internalTransfer) {
            transfers++
            continue
        }
        val own = accounts.getOrPut(row.accountId) { LongArray(2) }
        if (row.amountCents > 0) {
            income += row.amountCents
            own[0] += row.amountCents
        } else {
            spending -= row.amountCents
            own[1] -= row.amountCents
        }
    }
    return PeriodActivity(income, spending, rows.size, transfers, accounts.mapValues { Flow(it.value[0], it.value[1]) })
}

fun buildReport(book: Book, period: Period, earliest: LocalDate, today: LocalDate): Report {
    val history = book.history
    val end = period.end(today)
    val start = (if (period.mode == PeriodMode.All) history.start else period.start(earliest)).coerceAtMost(end)
    val days = ChronoUnit.DAYS.between(start, end).toInt() + 1
    val totals = List(days) { offset ->
        val date = start.plusDays(offset.toLong())
        val index = history.indexOf(date)
        var sum = 0L
        var known = false
        var unknown = false
        for (track in history.tracks) {
            if (track.openingDay != null && track.openingDay > date) continue
            val balance = track.balanceAt(index)
            if (balance == null) {
                unknown = true
                break
            }
            known = true
            sum += balance
        }
        if (unknown || !known) null else sum
    }
    val before = if (period.mode == PeriodMode.All) start else start.minusDays(1)
    val first = history.accountsOn(before)
    val last = history.accountsOn(end)
    val newest = Days.parse(book.rows.firstOrNull()?.date)
    return Report(
        start, end, totals,
        opening = first.total(),
        closing = last.total(),
        accounts = last,
        complete = last.isNotEmpty() && last.all { it.balanceCents != null },
        changeCents = changeBetween(before, first, end, last),
        activity = activityOf(book.between(start, end)),
        latest = (last.mapNotNull { it.lastDate } + listOfNotNull(newest)).maxOrNull(),
    )
}

/** The daily balance of one account from the first known day; null when there is no course to show. */
fun accountSeries(history: History, accountId: Long): Pair<LocalDate, List<Long>>? {
    val track = history.tracks.firstOrNull { it.account.id == accountId } ?: return null
    val first = track.balances.indexOfFirst { it != Track.UNKNOWN }
    if (first < 0 || history.days - first < 2) return null
    var last = 0L
    val values = ArrayList<Long>(history.days - first)
    for (index in first until history.days) {
        if (track.balances[index] != Track.UNKNOWN) last = track.balances[index]
        values += last
    }
    return history.start.plusDays(first.toLong()) to values
}

@Immutable
data class AccountCard(val account: Account, val tracked: Boolean, val balanceCents: Long?, val lastDate: LocalDate?, val flow: Flow)

/** Open accounts, then those the server derives from transfers, then archived ones (`finance-accounts.ts`). */
fun accountCards(data: FinanceData, month: Report): List<AccountCard> {
    val reported = month.accounts.associateBy { it.account.id }
    fun flow(id: Long) = month.activity.perAccount[id] ?: Flow(0, 0)
    val latest = HashMap<Long, Observation>()
    for (row in data.observations) if (row.date >= (latest[row.accountId]?.date ?: "")) latest[row.accountId] = row
    val tracked = data.accounts.map { account ->
        val now = reported[account.id]?.takeIf { it.balanceCents != null }
        val seen = latest[account.id]
        AccountCard(account, true, now?.balanceCents ?: seen?.balanceCents, now?.lastDate ?: Days.parse(seen?.date), flow(account.id))
    }
    val known = data.accounts.map { it.id }.toSet()
    val derived = month.accounts.filter { it.account.id !in known }
        .map { AccountCard(it.account, false, it.balanceCents, it.lastDate, flow(it.account.id)) }
    return (tracked + derived).sortedBy { it.account.archived }
}

enum class HistoryNotice { None, Insufficient }

fun historyNotice(report: Report, data: FinanceData): HistoryNotice? {
    if (report.totals.all { it == null }) return HistoryNotice.None
    val end = report.end.toString()
    var first: String? = null
    for (row in data.observations) {
        if (row.date > end) continue
        if (first == null) first = row.date else if (first != row.date) return null
    }
    return HistoryNotice.Insufficient
}
