package nl.sbase.cashflow

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import kotlin.math.abs

/** What a line is called. Travel costs and a discount need no description of their own. */
fun lineTitle(line: Line) = line.taskDescription.trim().ifEmpty {
    when (line.type) {
        LineType.TRAVEL -> t("Reiskosten")
        LineType.DISCOUNT -> t("Korting")
        else -> ""
    }
}

fun unitOf(type: String) = when (type) {
    LineType.HOURS -> t("uur")
    LineType.TRAVEL -> t("km")
    else -> ""
}

/** How the amount of a line came about: "8 uur × € 75,00" or "Korting 10%". */
fun describeLine(line: Line): String {
    if (line.type == LineType.DISCOUNT) {
        val value = line.discountValue ?: 0.0
        return "${t("Korting")} ${if (line.discountType == PERCENTAGE) "${quantityText(value)}%" else euro(value)}"
    }
    return "${quantityAndUnit(line)} × ${price(line.unitPrice)}"
}

fun quantityAndUnit(line: Line) = listOf(quantityText(line.quantity), unitOf(line.type)).filter(String::isNotEmpty).joinToString(" ")

fun vatName(rate: Int) = t("cashflow.vatOf", "rate" to rate)

/** The btw of a line as far as it is not the usual one: "9% btw". A discount has none of its own. */
fun vatNote(type: String, vatRate: Int?) = when {
    type == LineType.DISCOUNT || vatRate == DEFAULT_VAT_RATE -> ""
    vatRate == null -> t("cashflow.withoutVat")
    else -> vatName(vatRate)
}

data class LineText(val title: String, val meta: String, val isMissing: Boolean)

/** A line of the invoice in two short texts: what it is, and how much with the day it was done. */
fun lineText(line: Line, invoice: Invoice): LineText {
    val amount = describeLine(line)
    val isPlainDiscount = line.type == LineType.DISCOUNT && line.taskDescription.isBlank()
    val title = if (isPlainDiscount) amount else lineTitle(line)
    val isSameYear = line.date != null && invoice.dateCreated != null && dayOf(line.date).year == dayOf(invoice.dateCreated).year
    return LineText(
        title.ifEmpty { t("cashflow.descriptionMissing") },
        joined(
            amount.takeUnless { isPlainDiscount },
            vatNote(line.type, line.vatRate).takeIf { invoice.vatTotal != 0.0 },
            line.date?.let { dateText(it, if (isSameYear) DateStyle.Day else DateStyle.Short) },
        ),
        title.isEmpty(),
    )
}

data class Period(val start: LocalDate, val end: LocalDate)

private fun utcDay(moment: Long) = Instant.ofEpochMilli(moment).atZone(ZoneOffset.UTC).toLocalDate()

/** When the work was done: the day that was set, or else from the first to the last line. Null while a line has no date. */
fun servicePeriod(dateService: Long?, lines: List<Pair<String, Long?>>): Period? {
    if (dateService != null) return utcDay(dateService).let { Period(it, it) }
    val dates = lines.filter { it.first != LineType.DISCOUNT }.map { it.second ?: return null }
    if (dates.isEmpty()) return null
    return Period(utcDay(dates.min()), utcDay(dates.max()))
}

fun Invoice.period() = servicePeriod(dateService, lines.map { it.type to it.date })

/** "18 dec 2026" or "3 dec 2026 – 18 dec 2026". */
fun periodText(period: Period?) = period?.let { listOf(it.start, it.end).distinct().joinToString(" – ") { day -> dateText(day) } }.orEmpty()

fun aboutInvoice(invoice: Invoice) = joined(invoice.clientName, invoice.projectName?.ifEmpty { null } ?: invoice.name)

enum class Where { Invoice, Sender, Client }

data class Warning(val key: String, val text: String, val where: Where)

private fun lineWarnings(line: Line, needsDate: Boolean) = buildList {
    val needsText = line.type != LineType.TRAVEL && line.type != LineType.DISCOUNT
    if (needsText && line.taskDescription.isBlank()) add("cashflow.missing.lineDescription")
    if (line.type == LineType.DISCOUNT) {
        if ((line.discountValue ?: 0.0) <= 0) add("cashflow.missing.lineDiscount")
        return@buildList
    }
    if (needsDate && line.date == null) add("cashflow.missing.lineDate")
    if (line.quantity == 0.0) add("cashflow.missing.lineQuantity")
}

private val VAT_WORD = Regex("""\bbtw\b""", RegexOption.IGNORE_CASE)

/** No btw is right for some work, but then the invoice has to say why. On older invoices the btw is a line of its own. */
private fun lacksVat(invoice: Invoice) = !invoice.isKor &&
    invoice.lines.any { it.type != LineType.DISCOUNT && it.vatRate == null } &&
    invoice.lines.none { VAT_WORD.containsMatchIn(it.taskDescription) }

/** What a client would miss on this invoice. An empty list means that it is ready to be sent. */
fun invoiceWarnings(invoice: Invoice): List<Warning> {
    val hasSender = !invoice.tradeNameDisplay.isNullOrEmpty()
    val missing = listOf(
        Triple(invoice.invoiceNumber.isBlank(), Where.Invoice, "cashflow.missing.number"),
        Triple(!hasSender, Where.Invoice, "cashflow.missing.sender"),
        Triple(hasSender && invoice.tradeNameAddress.isNullOrBlank(), Where.Sender, "cashflow.missing.senderAddress"),
        Triple(hasSender && invoice.tradeNameIban.isNullOrBlank(), Where.Sender, "cashflow.missing.iban"),
        Triple(invoice.clientAddress.isNullOrBlank(), Where.Client, "cashflow.missing.clientAddress"),
        Triple(invoice.dateCreated == null, Where.Invoice, "cashflow.missing.date"),
        Triple(invoice.vatTotal != 0.0 && hasSender && invoice.tradeNameVat.isNullOrBlank(), Where.Sender, "cashflow.missing.vatNumber"),
        Triple(lacksVat(invoice), Where.Invoice, "cashflow.missing.vat"),
        Triple(exceedsKor(invoice), Where.Invoice, "cashflow.missing.kor"),
        Triple(invoice.lines.isEmpty(), Where.Invoice, "cashflow.missing.lines"),
    )
    return missing.filter { it.first }.map { (_, where, key) ->
        val withEmail = key == "cashflow.missing.clientAddress" && invoice.clientEmail.isNullOrEmpty()
        Warning(key, t(if (withEmail) "cashflow.missing.clientAddressAndEmail" else key), where)
    } + invoice.lines.flatMapIndexed { index, line ->
        lineWarnings(line, invoice.dateService == null).map { key ->
            Warning(key, t("cashflow.missing.onLine", "position" to index + 1, "text" to t(key)), Where.Invoice)
        }
    }
}

private fun turnoverWith(invoice: Invoice) = sumAmounts(invoice.turnoverBefore, invoice.net)

/** The KOR stops at the invoice that goes over the limit, so that one and the ones after it need btw. */
fun exceedsKor(invoice: Invoice) = invoice.isKor && invoice.net > 0 && korLevel(turnoverWith(invoice)) == KorLevel.Over

/** How far the limit still is with this invoice, or how far over it. */
fun korHint(invoice: Invoice): String {
    val left = sumAmounts(KOR_LIMIT, -turnoverWith(invoice))
    val year = invoice.dateCreated?.let(::dayOf)?.year ?: Dates.today().year
    return t(if (left < 0) "cashflow.kor.hintOver" else "cashflow.kor.hintLeft", "amount" to euro(abs(left)), "limit" to euro(KOR_LIMIT), "year" to year)
}

data class MailText(val subject: String, val message: String)

/** What the client is asked to do, which is nothing once it was paid or when money comes back. */
private fun paymentText(invoice: Invoice, today: LocalDate): String {
    if (invoice.total < 0) return t("cashflow.emailCredit", "total" to euro(-invoice.total))
    if (invoice.status == Status.PAID) return t("cashflow.emailPaid")
    val due = invoice.paymentDueDate
    if (due == null || invoice.total == 0.0) return ""
    return t(if (dayOf(due) < today) "cashflow.emailDueWas" else "cashflow.emailDueDate", "date" to dateText(due, DateStyle.Long))
}

/** The mail that is ready to be sent: the invoice, or a reminder of it. Says so when it takes the place of an earlier version. */
fun emailText(invoice: Invoice, reminder: Boolean = false, today: LocalDate = Dates.today()): MailText {
    val about = invoice.projectName?.ifEmpty { null } ?: invoice.name?.ifEmpty { null }
    val values = arrayOf<Pair<String, Any>>(
        "client" to invoice.clientName,
        "number" to invoice.invoiceNumber,
        "forSubject" to (about?.let { t("cashflow.emailForSubject", "subject" to it) }.orEmpty()),
        "total" to euro(invoice.total),
        "date" to dateText(invoice.paymentDueDate, DateStyle.Long),
    )
    val isNewer = hasNewerVersion(invoice.mailedAt, invoice.remindedAt, invoice.changedAt)
    val replaces = if (isNewer) t("cashflow.emailReplaces") else ""
    val closing = t("cashflow.emailClosing", "sender" to invoice.tradeNameDisplay.orEmpty())
    if (reminder) return MailText(t("cashflow.reminderSubject", *values), t("cashflow.reminderIntro", *values) + replaces + closing)
    val intro = t(if (invoice.total < 0) "cashflow.emailCreditIntro" else "cashflow.emailIntro", *values)
    return MailText(
        t(if (isNewer) "cashflow.emailSubjectAgain" else "cashflow.emailSubject", *values),
        intro + replaces + paymentText(invoice, today) + closing,
    )
}
