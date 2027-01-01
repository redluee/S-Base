package nl.sbase.cashflow

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.body
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** A line as it is being typed. The amounts are text, so what someone types stays as it is. */
@Serializable
data class DraftLine(
    val localId: String = UUID.randomUUID().toString(),
    val date: String = "",
    val description: String = "",
    val quantity: String = "",
    val unitPrice: String = "",
    /** Typed by hand. Any other price is the rate of the client, which follows when another client is chosen. */
    val typedPrice: Boolean = false,
    val type: String = LineType.HOURS,
    val discountType: String = PERCENTAGE,
    val discountValue: String = "",
    /** Null for no btw at all. Counts only without the KOR. */
    val vatRate: Int? = DEFAULT_VAT_RATE,
) {
    /** A line nobody has filled in yet. The rate of the client and a date may already stand there. */
    val isBlank get() = when {
        description.isNotBlank() -> false
        type == LineType.DISCOUNT -> (parseAmount(discountValue) ?: 0.0) == 0.0
        else -> quantity.isBlank() && !(typedPrice && (parseAmount(unitPrice) ?: 0.0) != 0.0)
    }

    val day: LocalDate? get() = date.takeIf(String::isNotEmpty)?.let(LocalDate::parse)

    fun input(isKor: Boolean): LineInput {
        val isDiscount = type == LineType.DISCOUNT
        return LineInput(
            taskDescription = description,
            date = day?.let(::momentOf),
            type = type,
            quantity = if (isDiscount) null else parseAmount(quantity),
            unitPrice = if (isDiscount) null else parseAmount(unitPrice),
            discountType = discountType.takeIf { isDiscount },
            discountValue = if (isDiscount) parseAmount(discountValue) else null,
            vatRate = if (isKor) null else vatRate,
        )
    }

    /** What keeps this line from being saved, per field. */
    fun errors(): Map<String, String> = buildMap {
        fun number(field: String, text: String, check: (Double) -> String?) {
            if (text.isBlank()) return
            val value = parseAmount(text)
            (if (value == null) t("cashflow.notANumber") else check(value))?.let { put(field, it) }
        }
        if (type == LineType.DISCOUNT) {
            number("discountValue", discountValue) { value ->
                if (value <= 0 || discountType == PERCENTAGE && value > 100) t("cashflow.discountInvalid") else null
            }
        } else {
            number("quantity", quantity) { if (it == 0.0) t("cashflow.quantityInvalid") else null }
            number("unitPrice", unitPrice) { null }
        }
    }
}

@Serializable
data class DraftInvoice(
    val clientId: Long? = null,
    val projectId: Long? = null,
    val tradeNameId: Long? = null,
    val invoiceNumber: String = "",
    val name: String = "",
    val dateCreated: String = "",
    val dateService: String = "",
    /** The service period follows from the dates of the lines. */
    val automaticPeriod: Boolean = true,
    val status: String = Status.DRAFT,
    val datePaid: String = "",
    val isKor: Boolean = true,
    val lines: List<DraftLine> = emptyList(),
) {
    val filledLines get() = lines.filterNot { it.isBlank }

    /** What would be lost: a blank line and the payment date of an unpaid invoice are not saved either. */
    fun content() = copy(lines = filledLines, datePaid = if (status == Status.PAID) datePaid else "")
}

fun momentOf(day: String): Long? = day.takeIf(String::isNotEmpty)?.let { momentOf(LocalDate.parse(it)) }
private fun dayText(moment: Long?) = moment?.takeIf { it != 0L }?.let { dayOf(it).toString() }.orEmpty()

fun newLine(rate: Double?) = DraftLine(unitPrice = amountText(rate))

/** One more line. The same day and the same btw are the most likely, and otherwise only those have to be changed. */
fun nextLine(lines: List<DraftLine>, rate: Double?): DraftLine {
    val last = lines.lastOrNull() ?: return newLine(rate)
    return newLine(rate).copy(date = last.date, vatRate = last.vatRate)
}

fun draftOf(invoice: Invoice, rate: Double?) = DraftInvoice(
    clientId = invoice.clientId,
    projectId = invoice.projectId,
    tradeNameId = invoice.tradeNameId,
    invoiceNumber = invoice.invoiceNumber,
    name = invoice.name.orEmpty(),
    dateCreated = dayText(invoice.dateCreated).ifEmpty { if (invoice.status == Status.DRAFT) Dates.today().toString() else "" },
    dateService = dayText(invoice.dateService),
    automaticPeriod = invoice.dateService == null,
    status = if (invoice.status == Status.OVERDUE) Status.SENT else invoice.status,
    datePaid = dayText(invoice.datePaid),
    isKor = invoice.isKor,
    lines = invoice.lines.map { line ->
        DraftLine(
            localId = "saved-${line.id}",
            date = dayText(line.date),
            description = line.taskDescription,
            quantity = quantityText(line.quantity),
            unitPrice = if (line.unitPrice == 0.0) "" else amountText(line.unitPrice),
            typedPrice = line.type != LineType.HOURS || line.unitPrice == 0.0 || line.unitPrice != rate,
            type = line.type,
            discountType = line.discountType ?: PERCENTAGE,
            discountValue = amountText(line.discountValue, isMoney = line.discountType == AMOUNT),
            // With the KOR nothing was chosen, so without it the usual rate applies.
            vatRate = if (invoice.isKor) DEFAULT_VAT_RATE else line.vatRate,
        )
    }.ifEmpty { listOf(newLine(rate)) },
)

/** What goes to the server. */
fun Invoice.fields(): JsonObject = body(
    "clientId" to clientId,
    "projectId" to projectId,
    "tradeNameId" to tradeNameId,
    "invoiceNumber" to invoiceNumber,
    "name" to name,
    "dateCreated" to dateCreated,
    "dateService" to dateService,
    "datePaid" to datePaid,
    "status" to if (status == Status.OVERDUE) Status.SENT else status,
    "isKor" to isKor,
    "lines" to lines.map { line ->
        val isDiscount = line.type == LineType.DISCOUNT
        body(
            "taskDescription" to line.taskDescription, "date" to line.date, "type" to line.type,
            "quantity" to line.quantity.takeUnless { isDiscount }, "unitPrice" to line.unitPrice.takeUnless { isDiscount },
            "discountType" to line.discountType, "discountValue" to line.discountValue, "vatRate" to line.vatRate,
        )
    },
)

/** What an invoice shows of its project. */
data class ProjectChoice(val id: Long, val name: String, val location: String?, val clientName: String)

/** The invoice as it will be saved: for the preview, and for the phone until the server has it. */
fun DraftInvoice.asInvoice(
    saved: Invoice?,
    id: Long,
    client: Client?,
    project: ProjectChoice?,
    tradeName: TradeName?,
    dueDate: Long?,
    turnoverBefore: Double,
    createdAt: String = saved?.createdAt.orEmpty(),
): Invoice {
    val inputs = filledLines.map { it.input(isKor) }
    val totals = lineTotals(inputs)
    val vat = vatTotal(inputs.mapIndexed { index, line -> TaxedLine(line.type, totals[index], line.vatRate) })
    return Invoice(
        id = id, invoiceNumber = invoiceNumber.trim(), name = name.trim().ifEmpty { null }, status = status,
        dateCreated = momentOf(dateCreated), dateService = if (automaticPeriod) null else momentOf(dateService),
        paymentDueDate = dueDate, datePaid = if (status == Status.PAID) momentOf(datePaid) else null, isKor = isKor, vatTotal = vat,
        turnoverBefore = turnoverBefore, createdAt = createdAt, mailedAt = saved?.mailedAt, remindedAt = saved?.remindedAt,
        changedAt = saved?.changedAt, projectId = project?.id, projectName = project?.name, projectLocation = project?.location,
        clientId = client?.id ?: clientId ?: 0,
        lines = inputs.mapIndexed { index, line ->
            Line(
                index.toLong(), id, line.date, line.taskDescription, effectiveQuantity(line), effectiveUnitPrice(line), totals[index],
                line.type, line.discountType, line.discountValue, line.vatRate,
            )
        },
        total = sumAmounts(totals + vat),
    ).let { if (client != null) it.with(client) else it }.with(tradeName)
}

/** The amount per line, in the same order. A line that is still blank counts for nothing and is not saved. */
fun DraftInvoice.amounts(): Map<String, Double> {
    val filled = filledLines
    return filled.map { it.localId }.zip(lineTotals(filled.map { it.input(isKor) })).toMap()
}

/** The hourly rate of a newly chosen client, on the lines where no other price was typed. */
fun List<DraftLine>.withClientRate(rate: Double?) =
    map { if (it.type == LineType.HOURS && !it.typedPrice) it.copy(unitPrice = amountText(rate)) else it }

/** An hourly rate says nothing about a kilometre or a fixed price, so it goes and comes back with the type. */
fun DraftLine.withType(type: String, rate: Double?) =
    if (typedPrice) copy(type = type) else copy(type = type, unitPrice = if (type == LineType.HOURS) amountText(rate) else "")

/** Who sends an invoice when nobody chose: the trade name of the project, else the last one for this client, else the only one. */
fun usualSender(tradeNames: List<TradeName>, client: Client?, project: Project?): Long? =
    project?.tradeNameId ?: client?.lastTradeNameId ?: tradeNames.singleOrNull()?.id

/**
 * What was charged in the year of this invoice, without this one. A sent invoice with the same date only looks at what
 * came before it: later ones do not put it over the limit.
 */
fun turnoverBefore(kor: Kor, dateCreated: String, saved: Invoice?): Double {
    val counts = saved != null && saved.status != Status.DRAFT
    if (counts && dayText(saved?.dateCreated) == dateCreated) return saved!!.turnoverBefore
    val year = dateCreated.take(4).toIntOrNull() ?: Dates.today().year
    val turnover = kor.years.firstOrNull { it.year == year }?.turnover ?: 0.0
    val isInIt = counts && saved?.dateCreated?.let { dayOf(it).year } == year
    return if (isInIt) sumAmounts(turnover, -saved!!.net) else turnover
}

/** What keeps the form from being saved, per field. */
fun DraftInvoice.errors(toSend: Boolean, rows: List<InvoiceRow>, ownId: Long?, today: LocalDate = Dates.today()): Map<String, String> = buildMap {
    if (clientId == null) put("clientId", t("Selecteer een klant."))
    if ((toSend || status != Status.DRAFT) && filledLines.isEmpty()) put("lines", t("cashflow.linesRequired"))
    if (filledLines.any { it.errors().isNotEmpty() }) put("lines", t("cashflow.app.checkLines"))
    if (invoiceNumber.isBlank()) put("invoiceNumber", t("Factuurnummer is verplicht."))
    else if (isNumberTaken(invoiceNumber, rows, ownId)) put("invoiceNumber", t("cashflow.invoiceNumberInUse"))
    if (toSend && dateCreated.isEmpty()) put("dateCreated", t("cashflow.dateNeeded"))
    if (status == Status.PAID && datePaid.isEmpty()) put("datePaid", t("cashflow.paidDateRequired"))
    if (status == Status.PAID && datePaid > today.toString()) put("datePaid", t("cashflow.paidInFuture"))
}

/** What a folded part of the form says: what is filled in, or what needs a look. */
data class Summary(val value: String = "", val attention: String? = null)

fun DraftLine.summary(isKor: Boolean): LineText {
    if (isBlank) return LineText(t("cashflow.newLine"), "", false)
    val input = input(isKor)
    val line = Line(
        0, 0, null, description.trim(), input.quantity ?: 1.0, input.unitPrice ?: 0.0, 0.0, type, input.discountType, input.discountValue,
    )
    val amount = joined(describeLine(line), vatNote(type, vatRate).takeUnless { isKor })
    return when {
        description.isNotBlank() -> LineText(description.trim(), amount, false)
        type == LineType.DISCOUNT -> LineText(amount, "", false)
        type == LineType.TRAVEL -> LineText(t("Reiskosten"), amount, false)
        else -> LineText(t("cashflow.descriptionMissing"), amount, true)
    }
}

private fun firstOf(vararg reasons: Pair<Boolean, String>) = reasons.firstOrNull { it.first }?.let { t(it.second) }

/** What this client still misses to get the invoice. An address to mail to only matters until it was sent. */
fun clientGap(client: Client?, gaps: Set<String>, status: String): String? {
    if (client == null) return null
    val noAddress = "cashflow.missing.clientAddress" in gaps
    val noEmail = status == Status.DRAFT && client.email.isNullOrBlank()
    return firstOf(
        (noAddress && noEmail) to "cashflow.addressAndEmailMissing", noAddress to "cashflow.addressMissing", noEmail to "cashflow.emailMissing",
    )
}

/** A draft that would already be late on the day it is sent. */
fun isTermPassed(status: String, dueDate: Long?, today: LocalDate = Dates.today()) =
    status == Status.DRAFT && dueDate != null && dayOf(dueDate) < today

fun DraftInvoice.numberSummary(dueDate: Long?, gaps: Set<String>, today: LocalDate = Dates.today()): Summary {
    val sameYear = dateCreated.take(4) == today.year.toString()
    return Summary(
        joined(invoiceNumber.trim(), momentOf(dateCreated)?.let { dateText(it, if (sameYear) DateStyle.Day else DateStyle.Short) }),
        firstOf(
            ("cashflow.missing.number" in gaps) to "cashflow.numberMissing",
            ("cashflow.missing.date" in gaps) to "cashflow.dateMissing",
            isTermPassed(status, dueDate, today) to "cashflow.termPassed",
        ),
    )
}

/** [openLine] is still being filled in, so its date is not missed yet. */
fun DraftInvoice.periodSummary(openLine: String?): Summary {
    if (!automaticPeriod) return if (dateService.isEmpty()) Summary(attention = t("cashflow.missing")) else Summary(dateText(momentOf(dateService)))
    val undated = lines.indexOfFirst { !it.isBlank && it.type != LineType.DISCOUNT && it.date.isEmpty() && it.localId != openLine }
    if (undated >= 0) return Summary(attention = t("cashflow.lineWithoutDate", "position" to undated + 1))
    val period = servicePeriod(null, filledLines.map { it.type to momentOf(it.date) }) ?: return Summary(t("cashflow.periodFromLines"))
    return Summary(periodText(period))
}

/** When a mail about it last went out, in a few words. */
private fun lastMail(saved: Invoice?) = when {
    saved?.remindedAt != null && saved.remindedAt > (saved.mailedAt ?: 0) -> t("cashflow.remindedOn", "date" to dateText(saved.remindedAt, DateStyle.Day))
    saved?.mailedAt != null -> t("cashflow.mailedShort", "date" to dateText(saved.mailedAt, DateStyle.Day))
    else -> null
}

fun DraftInvoice.statusSummary(saved: Invoice?): Summary {
    val name = statusWord(status)
    if (status != Status.PAID) return Summary(joined(name, lastMail(saved)))
    return if (datePaid.isEmpty()) Summary(attention = t("cashflow.paidDateMissing")) else Summary(joined(name, dateText(momentOf(datePaid))))
}

/** What misses about the sender. Until a client is chosen nobody has to be it: that often follows from the client. */
fun DraftInvoice.senderGap(gaps: Set<String>): String? = if (clientId == null) null else firstOf(
    ("cashflow.missing.sender" in gaps) to "cashflow.noTradeName",
    ("cashflow.missing.iban" in gaps) to "cashflow.noIban",
    ("cashflow.missing.senderAddress" in gaps) to "cashflow.addressMissing",
    ("cashflow.missing.vatNumber" in gaps) to "cashflow.vatNumberMissing",
)
