package nl.sbase.cashflow

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import nl.sbase.core.ui.Dates
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign

/** The rules of `backend/src/shared/cashflow.ts` and `cashflow-clients.ts`. Keep them equal. */
object Status {
    const val DRAFT = "draft"
    const val SENT = "sent"
    const val PAID = "paid"
    const val OVERDUE = "overdue"
}

object LineType {
    const val HOURS = "hours"
    const val SERVICE = "service"
    const val TRAVEL = "travel_costs"
    const val DISCOUNT = "discount"
    val all = listOf(HOURS, SERVICE, TRAVEL, DISCOUNT)
}

const val PERCENTAGE = "percentage"
const val AMOUNT = "amount"
const val DEFAULT_CATEGORY = "Overig"
const val DEFAULT_TERM_DAYS = 14
const val MAX_TERM_DAYS = 365
const val DEFAULT_VAT_RATE = 21
val VAT_RATES = listOf(21, 9, 0)
const val KOR_LIMIT = 20_000.0
const val DAY_MS = 86_400_000L

enum class KorLevel { Ok, Near, Over }

fun isOpen(status: String) = status == Status.SENT || status == Status.OVERDUE

fun roundToCents(amount: Double): Double {
    if (amount == 0.0 || !amount.isFinite()) return 0.0
    val cents = Math.round(BigDecimal(abs(amount) * 100).round(MathContext(12, RoundingMode.HALF_UP)).toDouble())
    return sign(amount) * cents / 100 + 0.0
}

fun sumAmounts(amounts: Iterable<Double>) = roundToCents(amounts.sum())
fun sumAmounts(vararg amounts: Double) = roundToCents(amounts.sum())

fun effectiveQuantity(line: LineInput) =
    if (line.type == LineType.DISCOUNT || line.quantity == null || line.quantity == 0.0) 1.0 else line.quantity

fun effectiveUnitPrice(line: LineInput) = if (line.type == LineType.DISCOUNT) 0.0 else line.unitPrice ?: 0.0

fun lineTotals(lines: List<LineInput>): List<Double> {
    fun amountOf(line: LineInput) = roundToCents(effectiveQuantity(line) * effectiveUnitPrice(line))
    val subtotal = sumAmounts(lines.filter { it.type != LineType.DISCOUNT }.map(::amountOf))
    return lines.map { line ->
        if (line.type != LineType.DISCOUNT) return@map amountOf(line)
        val value = line.discountValue ?: 0.0
        0.0 - roundToCents(if (line.discountType == PERCENTAGE) subtotal * value / 100 else abs(value))
    }
}

data class TaxedLine(val type: String, val totalCost: Double, val vatRate: Int?)
data class VatGroup(val rate: Int, val net: Double, val vat: Double)

private fun netPerRate(lines: List<TaxedLine>): Map<Int?, Double> {
    val net = LinkedHashMap<Int?, Double>()
    fun add(rate: Int?, amount: Double) { net[rate] = sumAmounts(net[rate] ?: 0.0, amount) }
    for (line in lines) if (line.type != LineType.DISCOUNT) add(line.vatRate, line.totalCost)
    val discounts = lines.filter { it.type == LineType.DISCOUNT }
    val subtotal = sumAmounts(net.values)
    if (subtotal == 0.0) {
        for (line in discounts) add(line.vatRate, line.totalCost)
        return net
    }
    val discount = sumAmounts(discounts.map { it.totalCost })
    val charged = net.toList()
    var left = discount
    charged.forEachIndexed { index, (rate, amount) ->
        val share = if (index == charged.lastIndex) left else roundToCents(discount * amount / subtotal)
        left = sumAmounts(left, -share)
        add(rate, share)
    }
    return net
}

fun vatGroups(lines: List<TaxedLine>): List<VatGroup> {
    val perRate = netPerRate(lines)
    return VAT_RATES.mapNotNull { rate ->
        val net = perRate[rate]
        if (net == null || net == 0.0) null else VatGroup(rate, net, roundToCents(net * rate / 100))
    }
}

fun vatTotal(lines: List<TaxedLine>) = sumAmounts(vatGroups(lines).map { it.vat })

fun korLevel(turnover: Double) = when {
    turnover > KOR_LIMIT -> KorLevel.Over
    turnover >= KOR_LIMIT * 0.8 -> KorLevel.Near
    else -> KorLevel.Ok
}

/** The day in the Netherlands that a moment falls on. */
fun dayOf(moment: Long): LocalDate = Instant.ofEpochMilli(moment).atZone(Dates.zone).toLocalDate()

/** The server keeps a day as its midnight in UTC. */
fun momentOf(day: LocalDate): Long = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun computeStatus(status: String, dueDate: Long?, dateCreated: Long?, today: LocalDate = Dates.today()): String = when {
    status == Status.PAID || status == Status.DRAFT -> status
    dueDate != null && dueDate != 0L && dayOf(dueDate) < today -> Status.OVERDUE
    dateCreated != null && dateCreated != 0L -> Status.SENT
    else -> status
}

fun paymentDueDate(dateCreated: Long?, termDays: Int) = dateCreated?.let { it + termDays * DAY_MS }

/** Once it was sent, an invoice keeps the day it has to be paid, unless the client or its own date changes. */
fun keepsDueDate(stored: Invoice, clientId: Long?, dateCreated: Long?) =
    stored.status != Status.DRAFT && stored.paymentDueDate != null && stored.clientId == clientId && stored.dateCreated == dateCreated

fun isReminder(status: String, total: Double) = status == Status.OVERDUE && total > 0

fun hasNewerVersion(mailedAt: Long?, remindedAt: Long?, changedAt: Long?): Boolean {
    val lastMail = max(mailedAt ?: 0, remindedAt ?: 0)
    return lastMail > 0 && (changedAt ?: 0) > lastMail
}

fun pdfName(invoiceNumber: String) = "factuur-$invoiceNumber.pdf"

private fun recency(moment: Long?, now: Long) =
    if (moment == null) 0.0 else 0.5.pow(max(now - moment, 0L).toDouble() / DAY_MS / 180)

fun byRelevance(clients: List<Client>, now: Long = System.currentTimeMillis()): List<Client> {
    val mostInvoices = max(1, clients.maxOfOrNull { it.invoiceCount } ?: 1)
    val highestIncome = max(1.0, clients.maxOfOrNull { it.stats.income } ?: 1.0)
    fun relevance(client: Client) = 0.4 * client.invoiceCount / mostInvoices +
        0.3 * max(client.stats.income, 0.0) / highestIncome +
        0.2 * recency(client.stats.lastInvoiceAt, now) +
        0.1 * recency(Dates.moment(client.createdAt)?.toEpochMilli(), now)
    return clients.map { it to relevance(it) }
        .sortedWith(compareByDescending<Pair<Client, Double>> { it.second }.then { a, b -> byDutchName.compare(a.first.name, b.first.name) })
        .map { it.first }
}
