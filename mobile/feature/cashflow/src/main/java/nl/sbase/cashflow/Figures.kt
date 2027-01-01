package nl.sbase.cashflow

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** What someone still has to pay. What is late is also open, so [open] is only there when it is another amount. */
data class Owed(val late: String?, val open: String?)

fun owed(totalOpen: Double, totalOverdue: Double): Owed {
    val late = roundToCents(totalOverdue)
    val open = roundToCents(totalOpen)
    return Owed(if (late > 0) euro(late) else null, if (open != 0.0 && open != max(late, 0.0)) euro(open) else null)
}

data class Meta(val text: String, val danger: Boolean = false)

/** What matters most about a client, for its row in the list. */
fun clientSummary(client: Client): Meta {
    val (late, open) = owed(client.totalOpen, client.totalOverdue)
    // Without an address the invoice is not complete, so that needs a look before what is only open.
    val noAddress = client.address.isNullOrBlank()
    return when {
        late != null -> Meta(t(if (noAddress) "cashflow.amountOverdueNoAddress" else "cashflow.amountOverdue", "total" to late), true)
        noAddress -> Meta(t(if (client.email.isNullOrEmpty()) "cashflow.addressAndEmailMissing" else "cashflow.addressMissing"), true)
        open != null -> Meta(t("cashflow.amountOpen", "total" to open))
        client.invoiceCount == 0 -> Meta(t("cashflow.noInvoicesYet"))
        else -> Meta(count("cashflow.invoiceCount", client.invoiceCount))
    }
}

/** What a client brought in and when that last happened, or what is planned while nothing came in. */
fun clientIncome(client: Client, today: LocalDate = Dates.today()): Pair<String?, String?> {
    val stats = client.stats
    val planned = sumAmounts(stats.years.map { it.planned })
    if (stats.income == 0.0 && planned > 0) return euro(planned) to t("cashflow.plannedNote")
    val style = if (stats.lastInvoiceAt != null && dayOf(stats.lastInvoiceAt).year == today.year) DateStyle.Day else DateStyle.Short
    return (if (stats.income == 0.0) null else euro(stats.income)) to
        stats.lastInvoiceAt?.let { t("cashflow.lastInvoiceOn", "date" to dateText(it, style)) }
}

fun rateText(rate: Double) = "${price(rate)} ${t("per uur")}"
fun termText(days: Int) = count("cashflow.dayCount", days)

/** Since the first invoice or since it was added, whichever is earlier. */
fun clientSince(client: Client): String {
    val added = Dates.day(client.createdAt)?.year ?: Dates.today().year
    return minOf(added, client.stats.years.minOfOrNull { it.year } ?: added).toString()
}

/** The part of all income that comes from this client, in whole percents. */
fun shareOf(client: Client, all: List<Client>): Int? {
    val total = sumAmounts(all.map { max(it.stats.income, 0.0) })
    return if (total > 0 && client.stats.income > 0) Math.round(client.stats.income / total * 100).toInt() else null
}

/** How long clients take to pay on average, each invoice counting as much as the others. */
fun averageDaysToPay(clients: List<Client>): Int? {
    val paying = clients.mapNotNull { client -> client.stats.daysToPay?.let { it to client.stats.paidCount } }
    val count = paying.sumOf { it.second }
    return if (count == 0) null else Math.round(paying.sumOf { it.first * it.second }.toDouble() / count).toInt()
}

enum class ClientSort(val key: String) {
    Relevance("relevance"), Income("income"), LastInvoice("lastInvoice"), Added("added"), Name("name");

    val label get() = t("cashflow.clientSort.$key")
}

fun sortClients(clients: List<Client>, sort: ClientSort): List<Client> {
    val byName = Comparator<Client> { a, b -> byDutchName.compare(a.name, b.name) }
    return when (sort) {
        ClientSort.Relevance -> byRelevance(clients)
        ClientSort.Income -> clients.sortedWith(compareByDescending<Client> { it.stats.income }.then(byName))
        ClientSort.LastInvoice -> clients.sortedWith(compareByDescending<Client> { it.stats.lastInvoiceAt ?: 0 }.then(byName))
        ClientSort.Added -> clients.sortedWith(compareByDescending<Client> { createdMoment(it.createdAt) }.thenByDescending { it.id }.then(byName))
        ClientSort.Name -> clients.sortedWith(byName)
    }
}

data class BroughtIn(val isPlanned: Boolean, val amounts: List<Pair<Client, Double>>)

/** What every client paid in one year, the highest first. While nobody did: what is planned for that year. */
fun broughtIn(clients: List<Client>, year: Int): BroughtIn {
    fun amounts(part: (ClientYear) -> Double) = clients
        .map { client -> client to (client.stats.years.firstOrNull { it.year == year }?.let(part) ?: 0.0) }
        .filter { it.second > 0 }.sortedByDescending { it.second }
    val paid = amounts { it.paid }
    return if (paid.isNotEmpty()) BroughtIn(false, paid) else BroughtIn(true, amounts { it.planned })
}

data class MonthFigures(val month: String, val income: Double = 0.0, val open: Double = 0.0, val planned: Double = 0.0, val expenses: Double = 0.0) {
    val stacked get() = income + open + planned
}

fun monthFigures(year: Int, stats: YearStats): List<MonthFigures> {
    val income = stats.monthlyIncome.associateBy { it.month }
    val expenses = stats.monthlyExpenses.associate { it.month to it.total }
    return (1..12).map { index ->
        val month = "$year-${index.toString().padStart(2, '0')}"
        val entry = income[month]
        MonthFigures(month, entry?.paid ?: 0.0, entry?.open ?: 0.0, entry?.draft ?: 0.0, expenses[month] ?: 0.0)
    }
}

/** Round steps in whole euros for an axis that starts at zero and just covers the highest value. */
fun axisTicks(highest: Double, steps: Int = 4): List<Double> {
    if (highest <= 0) return listOf(0.0)
    val rough = highest / steps
    val magnitude = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.firstOrNull { it >= rough && it % 1.0 == 0.0 } ?: 1.0
    return (0..ceil(highest / step).toInt()).map { it * step }
}

/** The month that is worth reading first: the current one, else the last one with money in it, or of a year to come the first. */
fun monthToShow(months: List<MonthFigures>, currentMonth: String): Int {
    val current = months.indexOfFirst { it.month == currentMonth }
    if (current != -1) return current
    fun hasMoney(entry: MonthFigures) = entry.stacked + entry.expenses > 0
    return max(0, if (months.first().month > currentMonth) months.indexOfFirst(::hasMoney) else months.indexOfLast(::hasMoney))
}

/** The years to step through. One in the future is only among them once there is something in it, or while it is in view. */
fun yearRange(stats: YearStats?, shown: Int, currentYear: Int): IntRange =
    minOf(stats?.firstRecordYear ?: currentYear, shown)..maxOf(currentYear, stats?.lastRecordYear ?: currentYear, shown)

enum class KorState { On, Ended, Off }

fun korState(kor: Kor) = if (!kor.usesKor) KorState.Off else if (kor.isActive) KorState.On else KorState.Ended

data class KorMeter(val year: Int, val turnover: Double, val level: KorLevel, val hue: Hue, val distance: Double, val share: Float)

/** How much of the limit is used: of this year, or of the year in which invoices still lack their btw. */
fun korMeter(kor: Kor, currentYear: Int = Dates.today().year): KorMeter {
    val year = kor.notice?.year ?: currentYear
    val turnover = kor.years.firstOrNull { it.year == year }?.turnover ?: 0.0
    val level = korLevel(turnover)
    val hue = when (level) {
        KorLevel.Ok -> Hue.Green
        KorLevel.Near -> Hue.Yellow
        KorLevel.Over -> Hue.Danger
    }
    return KorMeter(year, turnover, level, hue, kotlin.math.abs(sumAmounts(KOR_LIMIT, -turnover)), (turnover / KOR_LIMIT).coerceIn(0.0, 1.0).toFloat())
}

const val ALL_YEARS = "all"
const val NO_TRADE_NAME = "none"
const val WITH_RECEIPT = "with"
const val WITHOUT_RECEIPT = "without"

/** [year] is empty until one is chosen; the page then shows [defaultYear]. */
data class ExpenseFilters(
    val query: String = "", val year: String = "", val category: String = "", val tradeNameId: String = "", val receipt: String = "",
) {
    val isSelection get() = query.isNotBlank() || category.isNotEmpty() || tradeNameId.isNotEmpty() || receipt.isNotEmpty()
}

/** What the total of the list stands for: all that was spent in a year, or what is left of it after filtering. */
fun totalLabel(filters: ExpenseFilters, year: String): String =
    if (year == ALL_YEARS) t(if (filters.isSelection) "cashflow.selectionInAll" else "cashflow.spentInAll")
    else t(if (filters.isSelection) "cashflow.selectionIn" else "cashflow.spentIn", "year" to year)

fun yearsOf(expenses: List<Expense>): List<String> = expenses.map { it.day.year.toString() }.distinct().sortedDescending()

/** This year, or while that is still empty the last year with expenses. */
fun defaultYear(expenses: List<Expense>, currentYear: String = Dates.today().year.toString()): String {
    val years = yearsOf(expenses)
    return if (currentYear in years) currentYear else years.firstOrNull() ?: currentYear
}

/** Everything but the category, so the breakdown per category can show what else there is. */
fun filterExpenses(expenses: List<Expense>, filters: ExpenseFilters, year: String) = expenses.filter { expense ->
    (year == ALL_YEARS || expense.day.year.toString() == year) &&
        (filters.tradeNameId.isEmpty() || (expense.tradeNameId?.toString() ?: NO_TRADE_NAME) == filters.tradeNameId) &&
        (filters.receipt.isEmpty() || (expense.receiptPdfPath.isNullOrEmpty()) == (filters.receipt == WITHOUT_RECEIPT)) &&
        (filters.query.isBlank() || matches(
            filters.query,
            listOf(expense.description, expense.notes, expense.kind, expense.tradeNameDisplay) + amountTexts(expense.amount),
        ))
}

data class ExpenseGroup(val key: String, val total: Double, val expenses: List<Expense>)

private fun groupBy(expenses: List<Expense>, key: (Expense) -> String) =
    expenses.groupBy(key).map { (name, list) -> ExpenseGroup(name, sumAmounts(list.map { it.amount }), list) }

/** Newest month first, and the newest expense first within it. */
fun byMonth(expenses: List<Expense>) =
    groupBy(expenses.sortedWith(compareByDescending<Expense> { it.moment }.thenByDescending { it.id })) { it.month }

/** The category with the highest amount first. */
fun byCategory(expenses: List<Expense>) = groupBy(expenses) { it.kind }
    .sortedWith(compareByDescending<ExpenseGroup> { it.total }.then { a, b -> byDutchName.compare(a.key, b.key) })
