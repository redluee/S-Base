package nl.sbase.cashflow

import java.time.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.body
import nl.sbase.core.net.encode
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

private fun args(before: JsonElement?, after: JsonElement?, vararg more: Pair<String, Any?>): JsonObject =
    body(*listOfNotNull(before?.let { "before" to it }, after?.let { "after" to it }).toTypedArray(), *more)

/** Everything a user can change in cashflow. Each one knows how it was and how it will be, for the totals that follow from it. */
object CashflowChanges {
    fun saveClient(after: Client, before: Client?): Change {
        val fields = body(
            "name" to after.name, "address" to after.address, "email" to after.email, "kvkNumber" to after.kvkNumber,
            "standardRate" to after.standardRate, "paymentTermDays" to after.paymentTermDays,
            "contractPdfPath" to after.contractPdfPath, "contractPdfName" to after.contractPdfName,
        )
        return save(Kind.CLIENT_SAVE, "/cashflow/clients", before?.id, after.id, fields,
            args(before?.let(Client.serializer()::encode), Client.serializer().encode(after)), after.name)
    }

    fun deleteClient(client: Client) = delete(Kind.CLIENT_DELETE, "/cashflow/clients/${client.id}", args(Client.serializer().encode(client), null), client.name)

    fun saveProject(after: Project, before: Project?): Change {
        val fields = body(
            "name" to after.name, "clientId" to after.clientId, "tradeNameId" to after.tradeNameId,
            "description" to after.description, "location" to after.location,
        )
        return save(Kind.PROJECT_SAVE, "/cashflow/projects", before?.id, after.id, fields,
            args(before?.let(Project.serializer()::encode), Project.serializer().encode(after)), after.name)
    }

    /** [invoices] are those of the project, for the totals when they go too. */
    fun deleteProject(project: Project, withInvoices: Boolean, invoices: List<Invoice> = emptyList()) = delete(
        Kind.PROJECT_DELETE,
        "/cashflow/projects/${project.id}" + if (withInvoices) "?deleteInvoices=true" else "",
        args(
            Project.serializer().encode(project), null, "withInvoices" to withInvoices,
            "invoices" to ListSerializer(Invoice.serializer()).encode(if (withInvoices) invoices else emptyList()),
        ),
        project.name,
    )

    fun saveTradeName(after: TradeName, before: TradeName?): Change {
        val fields = body(
            "displayName" to after.displayName, "address" to after.address, "iban" to after.iban,
            "kvkNumber" to after.kvkNumber, "vatNumber" to after.vatNumber,
        )
        return save(Kind.TRADE_NAME_SAVE, "/cashflow/trade-names", before?.id, after.id, fields,
            args(before?.let(TradeName.serializer()::encode), TradeName.serializer().encode(after)), after.displayName)
    }

    fun deleteTradeName(name: TradeName) =
        delete(Kind.TRADE_NAME_DELETE, "/cashflow/trade-names/${name.id}", args(TradeName.serializer().encode(name), null), name.displayName)

    fun saveExpense(after: Expense, before: Expense?): Change {
        val fields = body(
            "description" to after.description, "amount" to after.amount, "category" to after.category, "date" to after.date,
            "tradeNameId" to after.tradeNameId, "receiptPdfPath" to after.receiptPdfPath, "receiptPdfName" to after.receiptPdfName,
            "notes" to after.notes,
        )
        return save(Kind.EXPENSE_SAVE, "/cashflow/expenses", before?.id, after.id, fields,
            args(before?.let(Expense.serializer()::encode), Expense.serializer().encode(after)), after.description)
    }

    fun deleteExpense(expense: Expense) =
        delete(Kind.EXPENSE_DELETE, "/cashflow/expenses/${expense.id}", args(Expense.serializer().encode(expense), null), expense.description)

    /** A receipt or a contract. Use `file.url` as its address in the changes after this one. */
    fun upload(file: LocalFile) =
        Change(MODULE, Kind.UPLOAD, "POST", "/cashflow/upload", file = file, label = file.name)

    /** [autoNumber]: nobody typed the number, so it may move up when another device took it in the meantime. */
    fun saveInvoice(after: Invoice, before: Invoice?, fields: JsonObject, autoNumber: Boolean = false): Change = save(
        Kind.INVOICE_SAVE, "/cashflow/invoices", before?.id, after.id, fields,
        args(before?.let(Invoice.serializer()::encode), Invoice.serializer().encode(after), "autoNumber" to autoNumber),
        invoiceLabel(after),
    )

    fun markPaid(invoice: Invoice, day: LocalDate, partial: Boolean = false): Change {
        val paid = momentOf(day)
        val after = invoice.copy(status = Status.PAID, datePaid = paid)
        return Change(
            MODULE, Kind.INVOICE_PAID, "PATCH", "/cashflow/invoices/${invoice.id}/paid", body("datePaid" to paid),
            args(Invoice.serializer().encode(invoice), Invoice.serializer().encode(after), "partial" to partial),
            label = invoiceLabel(invoice),
        )
    }

    fun markUnpaid(invoice: Invoice, partial: Boolean = false) =
        setStatus(invoice, invoice.copy(status = Status.SENT, datePaid = null).current(), body("status" to Status.SENT, "datePaid" to null), partial)

    /** From now on it was sent, today when it had no date yet. */
    fun markSent(invoice: Invoice, termDays: Int): Change {
        val created = invoice.dateCreated ?: momentOf(Dates.today())
        val after = invoice.copy(status = Status.SENT, dateCreated = created, paymentDueDate = paymentDueDate(created, termDays))
        return setStatus(invoice, after.current(), body("status" to Status.SENT, "dateCreated" to created), false)
    }

    /** Back to how it was before its status was changed. */
    fun restoreStatus(now: Invoice, before: Invoice, partial: Boolean = false): Change {
        val status = if (before.status == Status.OVERDUE) Status.SENT else before.status
        val fields = if (before.status == Status.DRAFT) body("status" to status, "datePaid" to before.datePaid, "dateCreated" to before.dateCreated)
        else body("status" to status, "datePaid" to before.datePaid)
        return setStatus(now, before, fields, partial)
    }

    private fun setStatus(before: Invoice, after: Invoice, fields: JsonObject, partial: Boolean) = Change(
        MODULE, Kind.INVOICE_SAVE, "PUT", "/cashflow/invoices/${before.id}", fields,
        args(Invoice.serializer().encode(before), Invoice.serializer().encode(after), "partial" to partial),
        label = invoiceLabel(after),
    )

    fun deleteInvoice(invoice: Invoice) =
        delete(Kind.INVOICE_DELETE, "/cashflow/invoices/${invoice.id}", args(Invoice.serializer().encode(invoice), null), invoiceLabel(invoice))

    /** [drafts] is how many drafts there are, to know which of them differ afterwards. */
    fun chooseKor(usesKor: Boolean, drafts: Int) = Change(
        MODULE, Kind.KOR_CHOOSE, "PUT", "/cashflow/kor", body("usesKor" to usesKor), body("drafts" to drafts),
        merge = "kor", label = t("cashflow.app.korLabel"),
    )

    fun korToDrafts(isKor: Boolean) =
        Change(MODULE, Kind.KOR_DRAFTS, "POST", "/cashflow/kor/drafts", args = body("isKor" to isKor), label = t("cashflow.app.korLabel"))

    private fun invoiceLabel(invoice: Invoice) = joined(t("cashflow.invoiceTitle", "number" to invoice.invoiceNumber), invoice.clientName)

    private fun save(kind: String, path: String, id: Long?, newId: Long, fields: JsonObject, args: JsonObject, label: String) =
        if (id == null) Change(MODULE, kind, "POST", path, fields, args, newId = newId, label = label)
        else Change(MODULE, kind, "PUT", "$path/$id", fields, args, label = label)

    private fun delete(kind: String, path: String, args: JsonObject, label: String) =
        Change(MODULE, kind, "DELETE", path, args = args, label = label)
}

/** A row that the server does not know yet, made at this moment. */
fun newRowId() = Ids.next()
fun nowText() = Dates.nowIso()
