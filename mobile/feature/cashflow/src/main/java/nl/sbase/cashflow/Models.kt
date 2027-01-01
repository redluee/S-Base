package nl.sbase.cashflow

import kotlinx.serialization.Serializable
import nl.sbase.core.ui.Dates

@Serializable
data class TradeName(
    val id: Long,
    val displayName: String,
    val address: String? = null,
    val iban: String? = null,
    val kvkNumber: String? = null,
    val vatNumber: String? = null,
    val createdAt: String = "",
    val invoiceCount: Int = 0,
)

@Serializable
data class ClientYear(val year: Int, val paid: Double = 0.0, val open: Double = 0.0, val planned: Double = 0.0)

@Serializable
data class ClientStats(
    val income: Double = 0.0,
    val chargedCount: Int = 0,
    val paidCount: Int = 0,
    val averageInvoice: Double? = null,
    val daysToPay: Int? = null,
    val lastInvoiceAt: Long? = null,
    val years: List<ClientYear> = emptyList(),
)

@Serializable
data class Client(
    val id: Long,
    val name: String,
    val address: String? = null,
    val email: String? = null,
    val kvkNumber: String? = null,
    val standardRate: Double? = null,
    val paymentTermDays: Int = DEFAULT_TERM_DAYS,
    val contractPdfPath: String? = null,
    val contractPdfName: String? = null,
    val createdAt: String = "",
    val invoiceCount: Int = 0,
    val projectCount: Int = 0,
    val totalOpen: Double = 0.0,
    val totalOverdue: Double = 0.0,
    val lastTradeNameId: Long? = null,
    val stats: ClientStats = ClientStats(),
)

@Serializable
data class Project(
    val id: Long,
    val name: String,
    val description: String? = null,
    val location: String? = null,
    val createdAt: String = "",
    val clientId: Long,
    val clientName: String = "",
    val clientEmail: String? = null,
    val tradeNameId: Long? = null,
    val tradeNameDisplay: String? = null,
    val invoiceCount: Int = 0,
    val totalBilled: Double = 0.0,
    val totalOpen: Double = 0.0,
    val totalOverdue: Double = 0.0,
)

/** An invoice in the list. */
@Serializable
data class InvoiceRow(
    val id: Long,
    val invoiceNumber: String,
    val name: String? = null,
    val status: String,
    val dateCreated: Long? = null,
    val dateService: Long? = null,
    val paymentDueDate: Long? = null,
    val datePaid: Long? = null,
    val isKor: Boolean = true,
    val projectId: Long? = null,
    val projectName: String? = null,
    val clientId: Long,
    val clientName: String = "",
    val tradeNameDisplay: String? = null,
    val createdAt: String = "",
    val mailedAt: Long? = null,
    val remindedAt: Long? = null,
    val changedAt: Long? = null,
    val bookedAt: Long = 0,
    /** With btw. */
    val total: Double = 0.0,
    val lineText: String = "",
) {
    /** The date on it. A draft without one is of the day of the work, or else of the moment it was made. */
    val moment get() = dateCreated ?: dateService ?: createdMoment(createdAt)

    /** The server works out the status once a day; what is on the phone can be older than that. */
    fun current() = copy(status = computeStatus(status, paymentDueDate, dateCreated))
}

@Serializable
data class Line(
    val id: Long,
    val invoiceId: Long = 0,
    val date: Long? = null,
    val taskDescription: String = "",
    val quantity: Double = 1.0,
    val unitPrice: Double = 0.0,
    val totalCost: Double = 0.0,
    val type: String,
    val discountType: String? = null,
    val discountValue: Double? = null,
    val vatRate: Int? = null,
)

/** An invoice with everything that is printed on it. */
@Serializable
data class Invoice(
    val id: Long,
    val invoiceNumber: String,
    val name: String? = null,
    val status: String,
    val dateCreated: Long? = null,
    val dateService: Long? = null,
    val paymentDueDate: Long? = null,
    val datePaid: Long? = null,
    val isKor: Boolean = true,
    val vatTotal: Double = 0.0,
    val turnoverBefore: Double = 0.0,
    val createdAt: String = "",
    val mailedAt: Long? = null,
    val remindedAt: Long? = null,
    val changedAt: Long? = null,
    val projectId: Long? = null,
    val projectName: String? = null,
    val projectLocation: String? = null,
    val clientId: Long,
    val clientName: String = "",
    val clientAddress: String? = null,
    val clientEmail: String? = null,
    val clientKvk: String? = null,
    val tradeNameId: Long? = null,
    val tradeNameDisplay: String? = null,
    val tradeNameAddress: String? = null,
    val tradeNameIban: String? = null,
    val tradeNameKvk: String? = null,
    val tradeNameVat: String? = null,
    val lines: List<Line> = emptyList(),
    val total: Double = 0.0,
) {
    val net get() = sumAmounts(total, -vatTotal)
    val chargedAt get() = dateCreated ?: dateService ?: createdMoment(createdAt)
    val bookedAt get() = datePaid ?: chargedAt
    val isDated get() = dateCreated != null || dateService != null

    fun current() = copy(status = computeStatus(status, paymentDueDate, dateCreated))

    fun row() = InvoiceRow(
        id, invoiceNumber, name, status, dateCreated, dateService, paymentDueDate, datePaid, isKor, projectId, projectName,
        clientId, clientName, tradeNameDisplay, createdAt, mailedAt, remindedAt, changedAt, bookedAt, total,
        lines.joinToString(" ") { it.taskDescription },
    )
}

/** What the list knows about an invoice that was never opened on this phone. Its lines and btw are not in it. */
fun InvoiceRow.asInvoice(tradeNameId: Long? = null) = Invoice(
    id, invoiceNumber, name, status, dateCreated, dateService, paymentDueDate, datePaid, isKor, createdAt = createdAt,
    mailedAt = mailedAt, remindedAt = remindedAt, changedAt = changedAt, projectId = projectId, projectName = projectName,
    clientId = clientId, clientName = clientName, tradeNameId = tradeNameId, tradeNameDisplay = tradeNameDisplay, total = total,
)

fun createdMoment(createdAt: String) = Dates.moment(createdAt)?.toEpochMilli() ?: 0L

@Serializable
data class Expense(
    val id: Long,
    val description: String,
    val amount: Double,
    val category: String? = null,
    val date: Long? = null,
    val tradeNameId: Long? = null,
    val tradeNameDisplay: String? = null,
    val receiptPdfPath: String? = null,
    val receiptPdfName: String? = null,
    val notes: String? = null,
    val createdAt: String = "",
) {
    val moment get() = date ?: createdMoment(createdAt)
    val day get() = dayOf(moment)
    /** "2026-03" */
    val month get() = day.toString().take(7)
    val kind get() = category?.takeIf(String::isNotEmpty) ?: DEFAULT_CATEGORY
}

@Serializable
data class KorYear(val year: Int, val turnover: Double)

@Serializable
data class KorInvoice(val id: Long, val invoiceNumber: String)

@Serializable
data class KorNotice(val level: String, val year: Int, val turnover: Double, val withoutVat: List<KorInvoice> = emptyList()) {
    val isOver get() = level == "over"
}

@Serializable
data class Kor(
    val usesKor: Boolean = true,
    val isChosen: Boolean = false,
    val isActive: Boolean = true,
    val differentDrafts: Int = 0,
    val years: List<KorYear> = emptyList(),
    val notice: KorNotice? = null,
)

@Serializable
data class IncomeMonth(
    val month: String,
    val paid: Double = 0.0,
    val open: Double = 0.0,
    val draft: Double = 0.0,
    val expected: Double = 0.0,
)

@Serializable
data class ExpenseMonth(val month: String, val total: Double = 0.0, val count: Int = 0)

@Serializable
data class StatusTotal(val status: String, val count: Int = 0, val total: Double = 0.0)

@Serializable
data class OpenTotal(val total: Double = 0.0, val count: Int = 0, val overdueCount: Int = 0)

@Serializable
data class YearStats(
    val monthlyIncome: List<IncomeMonth> = emptyList(),
    val statusTotals: List<StatusTotal> = emptyList(),
    val open: OpenTotal = OpenTotal(),
    val totalPaid12m: Double = 0.0,
    val totalPlanned: Double = 0.0,
    val plannedCount: Int = 0,
    val hasVat: Boolean = false,
    val monthlyExpenses: List<ExpenseMonth> = emptyList(),
    val totalExpenses12m: Double = 0.0,
    val netProfit12m: Double = 0.0,
    val firstRecordYear: Int = Dates.today().year,
    val lastRecordYear: Int = Dates.today().year,
)

@Serializable
data class LineInput(
    val taskDescription: String,
    val date: Long?,
    val type: String,
    val quantity: Double?,
    val unitPrice: Double?,
    val discountType: String?,
    val discountValue: Double?,
    val vatRate: Int? = null,
)
