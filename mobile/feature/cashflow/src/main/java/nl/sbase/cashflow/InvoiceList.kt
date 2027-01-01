package nl.sbase.cashflow

import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** The orders of the list, the usual one first. */
enum class Sort(val by: String, val ascending: Boolean, val label: String) {
    Newest("date", false, "cashflow.sort.newest"),
    Oldest("date", true, "cashflow.sort.oldest"),
    DueFirst("dueDate", true, "cashflow.sort.dueFirst"),
    DueLast("dueDate", false, "cashflow.sort.dueLast"),
    Highest("total", false, "cashflow.sort.highest"),
    Lowest("total", true, "cashflow.sort.lowest"),
    ClientUp("client", true, "Klant (A - Z)"),
    ClientDown("client", false, "Klant (Z - A)"),
    NumberDown("number", false, "Factuurnummer (aflopend)"),
    NumberUp("number", true, "Factuurnummer (oplopend)");

    val isByDate get() = by == "date"

    companion object {
        fun of(by: String?, order: String?) = entries.firstOrNull { it.by == by && it.ascending == (order == "asc") } ?: Newest
    }
}

const val FILTER_OPEN = "open"

data class InvoiceFilters(
    val query: String = "",
    val clientId: Long? = null,
    val projectId: Long? = null,
    /** "2026" for the date on the invoice, "paid-2026" for when it was paid. */
    val year: String = "",
    val status: String = "",
    val sort: Sort = Sort.Newest,
) {
    val isNarrowed get() = clientId != null || projectId != null || year.isNotEmpty() || status.isNotEmpty()
}

fun paidIn(year: Int) = "paid-$year"

private fun matchesYear(row: InvoiceRow, filter: String): Boolean {
    if (filter.isEmpty() || filter == dayOf(row.moment).year.toString()) return true
    return row.status == Status.PAID && filter == paidIn(dayOf(row.bookedAt).year)
}

fun matchesStatus(status: String, filter: String) = when (filter) {
    "" -> true
    FILTER_OPEN, Status.SENT -> isOpen(status)
    else -> status == filter
}

data class YearOptions(val dated: List<Int>, val paid: List<Int>)

/** The years to choose from, newest first. The chosen one is always among them. */
fun yearOptions(rows: List<InvoiceRow>, chosen: String): YearOptions {
    fun newestFirst(years: List<Int?>) = years.filterNotNull().filter { it > 0 }.distinct().sortedDescending()
    return YearOptions(
        newestFirst(rows.map { dayOf(it.moment).year } + chosen.toIntOrNull()),
        newestFirst(rows.filter { it.status == Status.PAID }.map { dayOf(it.bookedAt).year } + chosen.removePrefix("paid-").takeIf { it != chosen }?.toIntOrNull()),
    )
}

/** Everything but the status, so each status can say how many invoices it would show. */
fun filterInvoices(rows: List<InvoiceRow>, filters: InvoiceFilters): List<InvoiceRow> {
    val typed = takeDate(filters.query)
    return rows.filter { row ->
        if (filters.clientId != null && row.clientId != filters.clientId) return@filter false
        if (filters.projectId != null && row.projectId != filters.projectId) return@filter false
        if (!matchesYear(row, filters.year)) return@filter false
        if (filters.query.isBlank()) return@filter true
        val texts = listOf(row.invoiceNumber, row.clientName, row.projectName, row.name, row.tradeNameDisplay, row.lineText) + amountTexts(row.total)
        if (typed == null) return@filter matches(filters.query, texts)
        // An invoice without a date is in the list under the month it was made in, but it is not of one day.
        val dated = (row.dateCreated != null || typed.date.day == null) && typed.date.isOn(row.moment)
        (dated || matches(typed.written, texts)) && matches(typed.rest, texts)
    }
}

fun sortInvoices(rows: List<InvoiceRow>, sort: Sort): List<InvoiceRow> {
    val newest = compareByDescending<InvoiceRow> { it.id }
    val order: Comparator<InvoiceRow> = when (sort.by) {
        "number" -> Comparator { a, b -> byNumber.compare(a.invoiceNumber, b.invoiceNumber) }
        "client" -> Comparator { a, b ->
            byDutchName.compare(a.clientName.trim(), b.clientName.trim()).takeIf { it != 0 }
                ?: byDutchName.compare((a.projectName ?: a.name).orEmpty().trim(), (b.projectName ?: b.name).orEmpty().trim())
        }
        "total" -> compareBy { it.total }
        "dueDate" -> compareBy { it.paymentDueDate ?: 0 }
        else -> compareBy { it.moment }
    }
    val directed = (if (sort.ascending) order else order.reversed()).then(newest)
    if (sort.by != "dueDate") return rows.sortedWith(directed)
    // Invoices without a due date always come last.
    val (due, undue) = rows.partition { it.paymentDueDate != null }
    return due.sortedWith(directed) + undue.sortedWith(newest)
}

/** [month] is "2026-12", or null for the drafts. [total] is of every invoice in the group, also those not in view yet. */
data class InvoiceGroup(val month: String?, val total: Double, val rows: List<InvoiceRow>)

fun totalOf(rows: List<InvoiceRow>) = sumAmounts(rows.map { it.total })

/** First the drafts, which still have to be sent, then the others per month. */
fun invoiceGroups(sorted: List<InvoiceRow>, shown: Int): List<InvoiceGroup> {
    val byMonth = sorted.groupBy { if (it.status == Status.DRAFT) null else dayOf(it.moment).toString().take(7) }
    var left = shown
    return buildList {
        for (month in listOf<String?>(null) + byMonth.keys.filterNotNull()) {
            val all = byMonth[month] ?: continue
            if (left <= 0) break
            add(InvoiceGroup(month, totalOf(all), all.take(left)))
            left -= all.size
        }
    }
}

fun statusWord(status: String) = t(
    when (status) {
        Status.DRAFT -> "Concept"
        Status.OVERDUE -> "Te laat"
        Status.PAID -> "Betaald"
        else -> "Openstaand"
    },
)

private fun daysFrom(from: LocalDate, to: LocalDate) = (to.toEpochDay() - from.toEpochDay()).toInt()

/** The status in a word, and of an invoice that is late how many days. */
fun statusNote(status: String, dueDate: Long?, today: LocalDate = Dates.today()) =
    if (status != Status.OVERDUE || dueDate == null) statusWord(status) else count("cashflow.daysOverdue", daysFrom(dayOf(dueDate), today))

/** What the status leaves out: how late, how long still, or when it was paid. */
fun statusDetail(status: String, dueDate: Long?, datePaid: Long?, today: LocalDate = Dates.today()): String {
    if (status == Status.PAID) return datePaid?.let { dateText(it) }.orEmpty()
    if (status == Status.DRAFT || dueDate == null) return ""
    val days = daysFrom(today, dayOf(dueDate))
    return when {
        days < 0 -> count("cashflow.dayCount", -days)
        days == 0 -> t("cashflow.dueToday")
        days == 1 -> t("cashflow.dueTomorrow")
        else -> t("cashflow.dueInDays", "count" to days)
    }
}

/** The one line under the amount: when it has to be paid, how late it is, or when it was paid. */
fun statusLine(invoice: Invoice, today: LocalDate = Dates.today()): String {
    if (invoice.status == Status.PAID && invoice.datePaid != null) return t("cashflow.paidOn", "date" to dateText(invoice.datePaid, DateStyle.Long))
    if (!isOpen(invoice.status) || invoice.paymentDueDate == null) return statusWord(invoice.status)
    return joined(
        t("cashflow.payUntil", "date" to dateText(invoice.paymentDueDate, DateStyle.Long)),
        if (invoice.status == Status.OVERDUE) statusNote(invoice.status, invoice.paymentDueDate, today)
        else statusDetail(invoice.status, invoice.paymentDueDate, invoice.datePaid, today),
    )
}

/** Which date a row shows. */
enum class RowDate { InMonth, Invoice, Draft, Due }

/** The one short line of an invoice in a list: "2026-022 · 20 dec". */
fun invoiceLine(row: InvoiceRow, rowDate: RowDate = RowDate.Invoice, today: LocalDate = Dates.today()): String {
    val isDue = rowDate == RowDate.Due && row.paymentDueDate != null
    val date = (if (isDue) row.paymentDueDate else row.dateCreated) ?: return "${row.invoiceNumber} · ${t("cashflow.withoutDate")}"
    val sayYear = rowDate != RowDate.InMonth && dayOf(date).year != today.year
    val text = dateText(date, if (sayYear) DateStyle.Short else DateStyle.Day)
    return "${row.invoiceNumber} · ${if (isDue) t("cashflow.payBefore", "date" to text) else text}"
}

/** The invoices that need an answer: longest overdue first, then the ones that are due soonest. */
fun openInvoices(rows: List<InvoiceRow>) =
    rows.filter { isOpen(it.status) }.sortedWith(compareBy({ it.paymentDueDate ?: Long.MAX_VALUE }, { it.id }))

/** The drafts with a date in this year, the first one first. */
fun plannedIn(rows: List<InvoiceRow>, year: Int): List<InvoiceRow> {
    fun momentOf(row: InvoiceRow) = row.dateCreated ?: row.dateService
    return rows.filter { it.status == Status.DRAFT && momentOf(it)?.let { at -> dayOf(at).year } == year }
        .sortedWith(compareBy({ momentOf(it) }, { it.id }))
}

/** Money that came in before the invoice was made can be right, but is more often a wrong year or month. */
fun earlyPaymentHint(paid: LocalDate?, dateCreated: Long?) =
    if (paid != null && dateCreated != null && paid < dayOf(dateCreated)) t("cashflow.paidBeforeInvoice", "date" to dateText(dateCreated, DateStyle.Long))
    else null

private val YEAR_NUMBER = Regex("""(\d{4})-(\d+)""")

/** The number that follows on the highest one of this year, as the server works it out: "2026-023". */
fun nextNumber(numbers: List<String>, year: Int = Dates.today().year): String {
    val highest = numbers.filter { it.startsWith("$year-") }
        .maxOfOrNull { number -> number.drop(5).takeWhile(Char::isDigit).toIntOrNull() ?: 0 } ?: 0
    return "$year-${(highest + 1).toString().padStart(3, '0')}"
}

/** The numbers that were skipped in the run of a year. The tax office wants a run without holes. */
fun missingNumbers(numbers: List<String>, year: Int): List<String> {
    val used = numbers.mapNotNull { YEAR_NUMBER.matchEntire(it.trim()) }.filter { it.groupValues[1] == year.toString() }
    val taken = used.mapNotNull { it.groupValues[2].toIntOrNull() }.toSortedSet()
    if (taken.isEmpty() || taken.last() - taken.first() > 5000) return emptyList()
    val width = used.minOf { it.groupValues[2].length }
    return (taken.first()..taken.last()).filterNot { it in taken }.map { "$year-${it.toString().padStart(width, '0')}" }
}

fun isNumberTaken(number: String, rows: List<InvoiceRow>, ownId: Long?) =
    rows.any { it.id != ownId && it.invoiceNumber.trim().equals(number.trim(), ignoreCase = true) }
