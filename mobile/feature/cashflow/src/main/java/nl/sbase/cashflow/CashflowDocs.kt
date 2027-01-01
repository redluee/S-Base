package nl.sbase.cashflow

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.bool
import nl.sbase.core.store.doc
import nl.sbase.core.ui.Dates

const val MODULE = "cashflow"

/** What a change does, as the reducers know it. */
object Kind {
    const val CLIENT_SAVE = "client.save"
    const val CLIENT_DELETE = "client.delete"
    const val PROJECT_SAVE = "project.save"
    const val PROJECT_DELETE = "project.delete"
    const val TRADE_NAME_SAVE = "tradeName.save"
    const val TRADE_NAME_DELETE = "tradeName.delete"
    const val INVOICE_SAVE = "invoice.save"
    const val INVOICE_PAID = "invoice.paid"
    const val INVOICE_DELETE = "invoice.delete"
    const val EXPENSE_SAVE = "expense.save"
    const val EXPENSE_DELETE = "expense.delete"
    const val KOR_CHOOSE = "kor.choose"
    const val KOR_DRAFTS = "kor.drafts"
    const val UPLOAD = "file.upload"
}

/** The resources of cashflow, as `GET /api/cashflow/...` gives them. */
object CashflowDocs {
    val invoices: Doc<List<InvoiceRow>> = doc("/cashflow/invoices", MODULE, reduce = ::reduceInvoices)
    val clients: Doc<List<Client>> = doc("/cashflow/clients", MODULE, reduce = ::reduceClients)
    val projects: Doc<List<Project>> = doc("/cashflow/projects", MODULE, reduce = ::reduceProjects)
    val tradeNames: Doc<List<TradeName>> = doc("/cashflow/trade-names", MODULE, reduce = ::reduceTradeNames)
    val expenses: Doc<List<Expense>> = doc("/cashflow/expenses", MODULE, reduce = ::reduceExpenses)
    val kor: Doc<Kor> = doc("/cashflow/kor", MODULE, reduce = ::reduceKor)

    fun invoice(id: Long): Doc<Invoice> =
        doc("/cashflow/invoices/$id", MODULE) { value, change -> reduceInvoice(id, value, change) }

    fun dashboard(year: Int): Doc<YearStats> =
        doc("/cashflow/dashboard?year=$year", MODULE) { value, change -> reduceDashboard(year, value, change) }
}

private fun <T> Change.arg(name: String, serializer: DeserializationStrategy<T>): T? =
    (args?.get(name) as? JsonObject)?.let { AppJson.decodeFromJsonElement(serializer, it) }

/** The row as the server saved it, or as it will look once it does. */
private fun <T> Change.result(serializer: DeserializationStrategy<T>): T? =
    (answer as? JsonObject)?.takeIf { "id" in it }?.let { AppJson.decodeFromJsonElement(serializer, it) } ?: arg("after", serializer)

private val Change.savedClient get() = if (kind == Kind.CLIENT_SAVE) result(Client.serializer()) else null
private val Change.savedProject get() = if (kind == Kind.PROJECT_SAVE) result(Project.serializer()) else null
private val Change.savedTradeName get() = if (kind == Kind.TRADE_NAME_SAVE) result(TradeName.serializer()) else null
private val Change.before get() = args?.get("before") as? JsonObject
private val Change.rowId get() = id("invoices") ?: id("clients") ?: id("projects") ?: id("trade-names") ?: id("expenses")

/** The invoices as they were and as they are now, so every total can be moved from one to the other. */
private class Moved(val from: List<Invoice>, val to: List<Invoice>) {
    fun of(pick: (Invoice) -> Boolean) = Moved(from.filter(pick), to.filter(pick))
    val isEmpty get() = from.isEmpty() && to.isEmpty()
    val size get() = to.size - from.size
    fun sum(amount: (Invoice) -> Double) = sumAmounts(to.map(amount)) - sumAmounts(from.map(amount))
    fun count(pick: (Invoice) -> Boolean) = to.count(pick) - from.count(pick)
}

private val NOTHING = Moved(emptyList(), emptyList())

private fun Change.movedInvoices(): Moved = when (kind) {
    Kind.INVOICE_SAVE, Kind.INVOICE_PAID -> {
        val before = arg("before", Invoice.serializer())
        val after = result(Invoice.serializer())
        // From the list only part of it was known; the answer has the rest, which was the same before.
        val isPartial = args?.bool("partial") == true && before != null && after != null
        val from = if (isPartial) after.copy(status = before.status, datePaid = before.datePaid) else before
        Moved(listOfNotNull(from?.current()), listOfNotNull(after?.current()))
    }
    Kind.INVOICE_DELETE -> Moved(listOfNotNull(arg("before", Invoice.serializer())?.current()), emptyList())
    Kind.PROJECT_DELETE -> Moved(
        (args?.get("invoices") as? JsonArray)?.let { AppJson.decodeFromJsonElement(ListSerializer(Invoice.serializer()), it) }.orEmpty()
            .map(Invoice::current),
        emptyList(),
    )
    else -> NOTHING
}

private fun <T> List<T>.upsert(row: T, atFront: Boolean = true, same: (T) -> Boolean): List<T> =
    if (any(same)) map { if (same(it)) row else it } else if (atFront) listOf(row) + this else this + row

internal fun reduceInvoices(list: List<InvoiceRow>?, change: Change): List<InvoiceRow>? {
    if (list == null) return null
    return when (change.kind) {
        Kind.INVOICE_SAVE, Kind.INVOICE_PAID -> {
            val row = change.result(Invoice.serializer())?.row() ?: return list
            // The list of what was never opened on this phone knows more about the lines than the change does.
            val known = list.firstOrNull { it.id == row.id }
            list.upsert(if (row.lineText.isEmpty() && known != null) row.copy(lineText = known.lineText) else row) { it.id == row.id }
        }
        Kind.INVOICE_DELETE -> list.filterNot { it.id == change.rowId }
        Kind.CLIENT_SAVE -> change.savedClient?.let { client ->
            list.map { if (it.clientId == client.id) it.copy(clientName = client.name) else it }
        } ?: list
        Kind.PROJECT_SAVE -> change.savedProject?.let { project ->
            list.map { if (it.projectId == project.id) it.copy(projectName = project.name) else it }
        } ?: list
        Kind.PROJECT_DELETE ->
            if (change.args?.bool("withInvoices") == true) list.filterNot { it.projectId == change.rowId }
            else list.map { if (it.projectId == change.rowId) it.copy(projectId = null, projectName = null) else it }
        Kind.TRADE_NAME_SAVE -> {
            val old = change.arg("before", TradeName.serializer())?.displayName
            val new = change.savedTradeName?.displayName
            if (old == null || new == null || old == new) list
            else list.map { if (it.tradeNameDisplay == old) it.copy(tradeNameDisplay = new) else it }
        }
        Kind.KOR_DRAFTS -> {
            val isKor = change.args?.bool("isKor") ?: return list
            list.map { if (it.status == Status.DRAFT) it.copy(isKor = isKor) else it }
        }
        else -> list
    }
}

internal fun reduceInvoice(id: Long, value: Invoice?, change: Change): Invoice? = when (change.kind) {
    Kind.INVOICE_SAVE, Kind.INVOICE_PAID -> {
        val after = change.result(Invoice.serializer())
        when {
            after?.id != id -> value
            // Known from the list only: no lines to show.
            change.args?.bool("partial") == true && change.answer == null ->
                value?.copy(status = after.status, datePaid = after.datePaid, dateCreated = after.dateCreated, paymentDueDate = after.paymentDueDate)
            else -> after
        }
    }
    Kind.INVOICE_DELETE -> if (change.rowId == id) null else value
    Kind.CLIENT_SAVE -> change.savedClient?.takeIf { it.id == value?.clientId }?.let { value?.with(it) } ?: value
    Kind.TRADE_NAME_SAVE -> change.savedTradeName?.takeIf { it.id == value?.tradeNameId }?.let { value?.with(it) } ?: value
    Kind.PROJECT_SAVE -> change.savedProject?.takeIf { it.id == value?.projectId }
        ?.let { value?.copy(projectName = it.name, projectLocation = it.location) } ?: value
    Kind.PROJECT_DELETE -> when {
        value == null || value.projectId != change.rowId -> value
        change.args?.bool("withInvoices") == true -> null
        else -> value.copy(projectId = null, projectName = null, projectLocation = null)
    }
    Kind.KOR_DRAFTS -> change.args?.bool("isKor")?.takeIf { value?.status == Status.DRAFT && value.isKor != it }?.let { value?.withKor(it) } ?: value
    else -> value
}

/** With the usual btw on every line that has none, or without any. */
private fun Invoice.withKor(isKor: Boolean): Invoice {
    val changed = lines.map { line ->
        line.copy(vatRate = if (isKor) null else if (line.type == LineType.DISCOUNT) line.vatRate else line.vatRate ?: DEFAULT_VAT_RATE)
    }
    val vat = if (isKor) 0.0 else vatTotal(changed.map { TaxedLine(it.type, it.totalCost, it.vatRate) })
    return copy(isKor = isKor, lines = changed, vatTotal = vat, total = sumAmounts(net, vat))
}

fun Invoice.with(client: Client) =
    copy(clientId = client.id, clientName = client.name, clientAddress = client.address, clientEmail = client.email, clientKvk = client.kvkNumber)

fun Invoice.with(tradeName: TradeName?) = copy(
    tradeNameId = tradeName?.id, tradeNameDisplay = tradeName?.displayName, tradeNameAddress = tradeName?.address,
    tradeNameIban = tradeName?.iban, tradeNameKvk = tradeName?.kvkNumber, tradeNameVat = tradeName?.vatNumber,
)

internal fun reduceClients(list: List<Client>?, change: Change): List<Client>? {
    if (list == null) return null
    change.savedClient?.let { saved ->
        val known = list.firstOrNull { it.id == saved.id } ?: return list + saved
        val row = saved.copy(
            invoiceCount = known.invoiceCount, projectCount = known.projectCount, totalOpen = known.totalOpen,
            totalOverdue = known.totalOverdue, lastTradeNameId = known.lastTradeNameId, stats = known.stats, createdAt = known.createdAt,
        )
        return list.map { if (it.id == row.id) row else it }
    }
    if (change.kind == Kind.CLIENT_DELETE) return list.filterNot { it.id == change.rowId }
    val moved = change.movedInvoices()
    val newProject = change.savedProject?.takeIf { change.before == null }?.clientId
    val oldProject = if (change.kind == Kind.PROJECT_DELETE) change.arg("before", Project.serializer())?.clientId else null
    if (moved.isEmpty && newProject == null && oldProject == null) return list
    return list.map { client ->
        val own = moved.of { it.clientId == client.id }
        val projects = client.projectCount + (if (client.id == newProject) 1 else 0) - (if (client.id == oldProject) 1 else 0)
        if (own.isEmpty) client.copy(projectCount = projects) else client.copy(projectCount = projects).with(own)
    }
}

private fun Client.with(moved: Moved): Client = copy(
    invoiceCount = invoiceCount + moved.size,
    totalOpen = sumAmounts(totalOpen, moved.sum { if (isOpen(it.status)) it.total else 0.0 }),
    totalOverdue = sumAmounts(totalOverdue, moved.sum { if (it.status == Status.OVERDUE) it.total else 0.0 }),
    lastTradeNameId = moved.to.firstOrNull()?.tradeNameId ?: lastTradeNameId,
    stats = stats.with(moved),
)

private fun ClientStats.with(moved: Moved): ClientStats {
    val charged = moved.of { it.status != Status.DRAFT }
    val paid = moved.of { it.status == Status.PAID }
    val newCount = chargedCount + charged.size
    val chargedNet = (averageInvoice ?: 0.0) * chargedCount + charged.sum(Invoice::net)
    fun daysOf(invoice: Invoice) =
        if (invoice.dateCreated == null || invoice.datePaid == null) 0
        else maxOf(dayOf(invoice.datePaid).toEpochDay() - dayOf(invoice.dateCreated).toEpochDay(), 0).toInt()
    val newPaid = paidCount + paid.size
    val days = (daysToPay ?: 0) * paidCount + paid.to.sumOf(::daysOf) - paid.from.sumOf(::daysOf)
    val perYear = years.associateBy(ClientYear::year).toMutableMap()
    for ((list, sign) in listOf(moved.from to -1.0, moved.to to 1.0)) for (invoice in list) {
        val year = dayOf(invoice.bookedAt).year
        val entry = perYear[year] ?: ClientYear(year)
        val net = sign * invoice.net
        perYear[year] = when {
            invoice.status == Status.PAID -> entry.copy(paid = sumAmounts(entry.paid, net))
            invoice.status == Status.DRAFT -> entry.copy(planned = sumAmounts(entry.planned, net))
            else -> entry.copy(open = sumAmounts(entry.open, net))
        }
    }
    return copy(
        income = sumAmounts(income, paid.sum(Invoice::net)),
        chargedCount = newCount,
        paidCount = newPaid,
        averageInvoice = if (newCount <= 0) null else roundToCents(chargedNet / newCount),
        daysToPay = if (newPaid <= 0) null else Math.round(days.toDouble() / newPaid).toInt(),
        lastInvoiceAt = if (newCount <= 0) null else listOfNotNull(lastInvoiceAt, charged.to.maxOfOrNull { it.chargedAt }).maxOrNull(),
        years = perYear.values.filter { it.paid != 0.0 || it.open != 0.0 || it.planned != 0.0 }.sortedBy { it.year },
    )
}

internal fun reduceProjects(list: List<Project>?, change: Change): List<Project>? {
    if (list == null) return null
    return when (change.kind) {
        Kind.PROJECT_SAVE -> {
            val saved = change.savedProject ?: return list
            val asked = change.arg("after", Project.serializer())
            val known = list.firstOrNull { it.id == saved.id }
            list.upsert(
                saved.copy(
                    clientName = saved.clientName.ifEmpty { asked?.clientName.orEmpty() },
                    tradeNameDisplay = saved.tradeNameDisplay ?: asked?.tradeNameDisplay,
                    invoiceCount = known?.invoiceCount ?: 0, totalBilled = known?.totalBilled ?: 0.0,
                    totalOpen = known?.totalOpen ?: 0.0, totalOverdue = known?.totalOverdue ?: 0.0,
                ),
            ) { it.id == saved.id }
        }
        Kind.PROJECT_DELETE -> list.filterNot { it.id == change.rowId }
        Kind.CLIENT_DELETE -> list.filterNot { it.clientId == change.rowId }
        Kind.CLIENT_SAVE -> change.savedClient?.let { client ->
            list.map { if (it.clientId == client.id) it.copy(clientName = client.name, clientEmail = client.email) else it }
        } ?: list
        Kind.TRADE_NAME_SAVE -> change.savedTradeName?.let { name ->
            list.map { if (it.tradeNameId == name.id) it.copy(tradeNameDisplay = name.displayName) else it }
        } ?: list
        else -> {
            val moved = change.movedInvoices()
            if (moved.isEmpty) list else list.map { project ->
                val own = moved.of { it.projectId == project.id }
                if (own.isEmpty) project else project.copy(
                    invoiceCount = project.invoiceCount + own.size,
                    totalBilled = sumAmounts(project.totalBilled, own.sum { if (it.status == Status.PAID) it.total else 0.0 }),
                    totalOpen = sumAmounts(project.totalOpen, own.sum { if (isOpen(it.status)) it.total else 0.0 }),
                    totalOverdue = sumAmounts(project.totalOverdue, own.sum { if (it.status == Status.OVERDUE) it.total else 0.0 }),
                )
            }
        }
    }
}

internal fun reduceTradeNames(list: List<TradeName>?, change: Change): List<TradeName>? {
    if (list == null) return null
    return when (change.kind) {
        Kind.TRADE_NAME_SAVE -> {
            val saved = change.savedTradeName ?: return list
            val known = list.firstOrNull { it.id == saved.id }
            list.upsert(saved.copy(invoiceCount = known?.invoiceCount ?: 0), atFront = false) { it.id == saved.id }
        }
        Kind.TRADE_NAME_DELETE -> list.filterNot { it.id == change.rowId }
        else -> {
            val moved = change.movedInvoices()
            if (moved.isEmpty) list else list.map { name ->
                val own = moved.of { it.tradeNameId == name.id }
                if (own.size == 0) name else name.copy(invoiceCount = name.invoiceCount + own.size)
            }
        }
    }
}

internal fun reduceExpenses(list: List<Expense>?, change: Change): List<Expense>? {
    if (list == null) return null
    return when (change.kind) {
        Kind.EXPENSE_SAVE -> {
            val saved = change.result(Expense.serializer()) ?: return list
            val asked = change.arg("after", Expense.serializer())
            val row = saved.copy(tradeNameDisplay = saved.tradeNameDisplay ?: asked?.tradeNameDisplay?.takeIf { saved.tradeNameId == asked.tradeNameId })
            list.upsert(row) { it.id == row.id }
        }
        Kind.EXPENSE_DELETE -> list.filterNot { it.id == change.rowId }
        Kind.TRADE_NAME_SAVE -> change.savedTradeName?.let { name ->
            list.map { if (it.tradeNameId == name.id) it.copy(tradeNameDisplay = name.displayName) else it }
        } ?: list
        Kind.TRADE_NAME_DELETE -> list.map { if (it.tradeNameId == change.rowId) it.copy(tradeNameId = null, tradeNameDisplay = null) else it }
        else -> list
    }
}

internal fun reduceKor(value: Kor?, change: Change): Kor? {
    if (value == null) return null
    val year = Dates.today().year
    fun turnover(kor: Kor, of: Int) = kor.years.firstOrNull { it.year == of }?.turnover ?: 0.0
    fun settled(kor: Kor) = kor.copy(
        isActive = kor.usesKor && korLevel(turnover(kor, year)) != KorLevel.Over && kor.notice?.isOver != true,
    )
    when (change.kind) {
        Kind.KOR_CHOOSE -> {
            (change.answer as? JsonObject)?.let { return AppJson.decodeFromJsonElement(Kor.serializer(), it) }
            val usesKor = change.body?.bool("usesKor") ?: return value
            val notice = value.notice?.takeIf { it.isOver || usesKor }
            val chosen = settled(value.copy(usesKor = usesKor, isChosen = true, notice = notice))
            val drafts = (change.args?.get("drafts") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
            return if (chosen.isActive == value.isActive) chosen else chosen.copy(differentDrafts = maxOf(drafts - value.differentDrafts, 0))
        }
        Kind.KOR_DRAFTS -> return value.copy(differentDrafts = 0)
    }
    val moved = change.movedInvoices()
    if (moved.isEmpty) return value
    // Until it is chosen, the setting follows the last invoice that was made.
    val made = moved.to.singleOrNull()?.takeIf { !value.isChosen && moved.from.isEmpty() }
    val usesKor = made?.isKor ?: value.usesKor
    val charged = moved.of { it.status != Status.DRAFT }
    val years = value.years.associate { it.year to it.turnover }.toMutableMap()
    for (invoice in charged.from) dayOf(invoice.chargedAt).year.let { years[it] = sumAmounts(years[it] ?: 0.0, -invoice.net) }
    for (invoice in charged.to) dayOf(invoice.chargedAt).year.let { years[it] = sumAmounts(years[it] ?: 0.0, invoice.net) }
    val next = value.copy(usesKor = usesKor, years = years.entries.sortedBy { it.key }.filter { it.value != 0.0 }.map { KorYear(it.key, it.value) })
    val withNotice = next.copy(notice = noticeOf(value, next, charged, year))
    val result = settled(withNotice)
    val different = moved.count { it.status == Status.DRAFT && it.isKor != value.isActive }
    return result.copy(differentDrafts = maxOf(value.differentDrafts + different, 0))
}

private fun noticeOf(old: Kor, next: Kor, charged: Moved, currentYear: Int): KorNotice? {
    for (year in listOf(currentYear, currentYear - 1)) {
        val turnover = next.years.firstOrNull { it.year == year }?.turnover ?: 0.0
        if (korLevel(turnover) != KorLevel.Over) continue
        val gone = charged.from.map { it.id }
        val known = old.notice?.takeIf { it.isOver && it.year == year }?.withoutVat.orEmpty().filterNot { it.id in gone }
        val added = charged.to.filter { dayOf(it.chargedAt).year == year && it.isKor && it.net > 0 }.map { KorInvoice(it.id, it.invoiceNumber) }
        val withoutVat = known + added
        if (withoutVat.isNotEmpty()) return KorNotice("over", year, turnover, withoutVat)
    }
    val turnover = next.years.firstOrNull { it.year == currentYear }?.turnover ?: 0.0
    return if (next.usesKor && korLevel(turnover) == KorLevel.Near) KorNotice("near", currentYear, turnover) else null
}

internal fun reduceDashboard(year: Int, value: YearStats?, change: Change): YearStats? {
    if (value == null) return null
    if (change.kind == Kind.EXPENSE_SAVE || change.kind == Kind.EXPENSE_DELETE) {
        val from = change.arg("before", Expense.serializer())
        val to = if (change.kind == Kind.EXPENSE_SAVE) change.result(Expense.serializer()) else null
        return value.withExpense(from, -1, year).withExpense(to, 1, year)
    }
    val moved = change.movedInvoices()
    if (moved.isEmpty) return value
    val open = moved.of { isOpen(it.status) }
    val own = moved.of { dayOf(it.bookedAt).year == year }
    val months = value.monthlyIncome.associateBy { it.month }.toMutableMap()
    for ((list, sign) in listOf(own.from to -1.0, own.to to 1.0)) for (invoice in list) {
        val month = dayOf(invoice.bookedAt).toString().take(7)
        val entry = months[month] ?: IncomeMonth(month)
        val net = sign * invoice.net
        months[month] = when {
            invoice.status == Status.PAID -> entry.copy(paid = sumAmounts(entry.paid, net))
            isOpen(invoice.status) -> entry.copy(open = sumAmounts(entry.open, net), expected = sumAmounts(entry.expected, net))
            invoice.isDated -> entry.copy(draft = sumAmounts(entry.draft, net), expected = sumAmounts(entry.expected, net))
            else -> entry
        }
    }
    val totals = listOf(Status.PAID, Status.SENT, Status.OVERDUE, Status.DRAFT).mapNotNull { status ->
        val known = value.statusTotals.firstOrNull { it.status == status } ?: StatusTotal(status)
        val ofStatus = own.of { it.status == status }
        StatusTotal(status, known.count + ofStatus.size, sumAmounts(known.total, ofStatus.sum(Invoice::total))).takeIf { it.count > 0 }
    }
    val income = months.values.filterNot { it.paid == 0.0 && it.expected == 0.0 }.sortedBy { it.month }
    val paid = sumAmounts(income.map { it.paid })
    return value.copy(
        monthlyIncome = income,
        statusTotals = totals,
        open = OpenTotal(
            sumAmounts(value.open.total, open.sum(Invoice::total)),
            value.open.count + open.size,
            value.open.overdueCount + open.count { it.status == Status.OVERDUE },
        ),
        totalPaid12m = paid,
        totalPlanned = sumAmounts(income.map { it.draft }),
        plannedCount = value.plannedCount + own.count { it.status == Status.DRAFT && it.isDated },
        hasVat = value.hasVat || own.to.any { it.vatTotal != 0.0 },
        netProfit12m = sumAmounts(paid, -value.totalExpenses12m),
    ).reaching(moved.to.filter { it.status != Status.DRAFT || it.isDated }.map { dayOf(it.bookedAt).year })
}

private fun YearStats.reaching(years: List<Int>) = if (years.isEmpty()) this else
    copy(firstRecordYear = minOf(firstRecordYear, years.min()), lastRecordYear = maxOf(lastRecordYear, years.max()))

private fun YearStats.withExpense(expense: Expense?, sign: Int, year: Int): YearStats {
    if (expense == null) return this
    val reached = if (sign > 0) reaching(listOf(expense.day.year)) else this
    if (expense.day.year != year) return reached
    val months = monthlyExpenses.associateBy { it.month }.toMutableMap()
    val entry = months[expense.month] ?: ExpenseMonth(expense.month)
    months[expense.month] = entry.copy(total = sumAmounts(entry.total, sign * expense.amount), count = entry.count + sign)
    val list = months.values.filter { it.count > 0 }.sortedBy { it.month }
    val total = sumAmounts(list.map { it.total })
    return reached.copy(monthlyExpenses = list, totalExpenses12m = total, netProfit12m = sumAmounts(totalPaid12m, -total))
}
