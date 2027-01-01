package nl.sbase.cashflow

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.LocalDate
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.Actions
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Confirm
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDocById

internal sealed interface Window {
    val invoice: Invoice

    data class Paid(override val invoice: Invoice, val partial: Boolean) : Window
    data class Mail(override val invoice: Invoice, val reminder: Boolean) : Window
    data class Preview(override val invoice: Invoice) : Window

    /** Something is missing on the invoice that was asked for. */
    data class Incomplete(override val invoice: Invoice, val label: String, val anywayLabel: String, val run: (Invoice) -> Unit) : Window
}

/** Everything that can be done with an invoice: from its form, its own page and the list. */
@Stable
class InvoiceActions internal constructor(
    private val core: Core, private val actions: Actions, private val notices: Notices, private val confirm: Confirm, private val onRemoved: () -> Unit,
    private val onSent: () -> Unit,
) {
    internal var open by mutableStateOf<Window?>(null)

    /** Does something with all of an invoice of which a list knows only a few things. */
    fun withAll(row: InvoiceRow, block: (Invoice) -> Unit) {
        core.scope.launch {
            val doc = CashflowDocs.invoice(row.id)
            val failure = if (core.store.peek(doc) == null) core.store.refresh(doc) else null
            core.store.peek(doc)?.let { return@launch block(it.current()) }
            notices.error(failure?.userMessage() ?: t("app.notOnPhone"))
        }
    }

    /** [partial]: it comes from a list, so the change must not touch what the list does not know. */
    fun askPaid(invoice: Invoice, partial: Boolean = false) {
        open = Window.Paid(invoice, partial)
    }

    fun pay(before: Invoice, day: LocalDate, partial: Boolean = false) {
        val after = before.copy(status = Status.PAID, datePaid = momentOf(day))
        val text = t(if (before.status == Status.PAID) "cashflow.toast.paidDate" else "cashflow.toast.paid", "number" to before.invoiceNumber)
        actions.submitWithUndo(CashflowChanges.markPaid(before, day, partial), text) { back(after, before, partial) }
    }

    fun markUnpaid(before: Invoice) {
        val after = before.copy(status = Status.SENT, datePaid = null).current()
        actions.submitWithUndo(CashflowChanges.markUnpaid(before), t("cashflow.toast.unpaid", "number" to before.invoiceNumber)) { back(after, before) }
    }

    private fun back(after: Invoice, before: Invoice, partial: Boolean = false): nl.sbase.core.store.Change {
        val id = core.store.currentId(before.id)
        return CashflowChanges.restoreStatus(after.copy(id = id), before.copy(id = id), partial)
    }

    fun markSent(invoice: Invoice) = whenComplete(invoice, "cashflow.markSent", "cashflow.markSentAnyway") { before ->
        core.scope.launch {
            val term = core.store.peek(CashflowDocs.clients)?.firstOrNull { it.id == before.clientId }?.paymentTermDays ?: DEFAULT_TERM_DAYS
            val created = before.dateCreated ?: momentOf(Dates.today())
            val after = before.copy(status = Status.SENT, dateCreated = created, paymentDueDate = paymentDueDate(created, term)).current()
            actions.submitWithUndo(CashflowChanges.markSent(before, term), t("cashflow.toast.markedSent", "number" to before.invoiceNumber)) { back(after, before) }
            onSent()
        }
    }

    fun mail(invoice: Invoice, reminder: Boolean = false) {
        open = Window.Mail(invoice, reminder)
    }

    fun preview(invoice: Invoice) {
        open = Window.Preview(invoice)
    }

    /** The PDF to share or keep, after saying what is missing on it. */
    fun pdf(invoice: Invoice) = whenComplete(invoice, "cashflow.app.openPdf", "cashflow.app.openPdfAnyway", ::preview)

    fun remove(invoice: Invoice) = confirm(
        t("cashflow.deleteInvoiceTitle", "number" to invoice.invoiceNumber),
        t(if (invoice.status == Status.DRAFT) "cashflow.deleteDraftText" else "cashflow.deleteInvoiceText"),
    ) {
        actions.submit(CashflowChanges.deleteInvoice(invoice))
        notices.say(t("cashflow.toast.invoiceDeleted", "number" to invoice.invoiceNumber))
        onRemoved()
    }

    private fun whenComplete(invoice: Invoice, label: String, anywayLabel: String, run: (Invoice) -> Unit) {
        if (invoiceWarnings(invoice).isEmpty()) run(invoice) else open = Window.Incomplete(invoice, label, anywayLabel, run)
    }
}

/**
 * The actions with their own sheets. [onEdit] is for the invoice form, which is already under them; anywhere else the
 * missing parts of an invoice lead to that form.
 */
@Composable
fun rememberInvoiceActions(
    onRemoved: () -> Unit = {}, onSent: () -> Unit = {}, onEdit: (() -> Unit)? = null, onMailClosed: () -> Unit = {}, onMailed: (Invoice) -> Unit = {},
): InvoiceActions {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val does = rememberActions()
    val confirm = rememberConfirm()
    val removed by rememberUpdatedState(onRemoved)
    val sent by rememberUpdatedState(onSent)
    val actions = remember(core, does, confirm) { InvoiceActions(core, does, notices, confirm, { removed() }, { sent() }) }
    val close = { actions.open = null }
    when (val open = actions.open) {
        is Window.Paid -> PaidSheet(open.invoice, close) { day ->
            actions.pay(open.invoice, day, open.partial)
            close()
        }
        is Window.Mail -> MailSheet(
            open.invoice, open.reminder, onEdit?.let {
                {
                    close()
                    it()
                }
            },
            {
                close()
                onMailClosed()
            },
        ) {
            close()
            onMailed(it)
        }
        is Window.Preview -> DocumentDialog(t("cashflow.invoiceTitle", "number" to open.invoice.invoiceNumber), { invoicePdf(core, open.invoice) }, close)
        is Window.Incomplete -> IncompleteSheet(open, close, onEdit)
        null -> Unit
    }
    return actions
}

/** The invoice as it is now: after filling in its client or sender it says so at once. */
@Composable
internal fun rememberCurrent(invoice: Invoice): Invoice {
    val state by rememberDocById(invoice.id, CashflowDocs::invoice)
    return state.data?.current() ?: invoice
}

/** Comes before something that is meant for a complete invoice. It can be done anyway, or after filling in what is missing. */
@Composable
private fun IncompleteSheet(window: Window.Incomplete, onClose: () -> Unit, onEdit: (() -> Unit)?) {
    val invoice = rememberCurrent(window.invoice)
    val warnings = invoiceWarnings(invoice)
    val complete = warnings.isEmpty()
    SbSheet(onClose, title = t(if (complete) "cashflow.completeTitle" else "cashflow.incompleteTitle")) { close ->
        Text(joined(invoice.invoiceNumber, invoice.clientName), style = Sb.type.text, color = Sb.colors.muted)
        if (complete) Text(t("cashflow.completeText"), style = Sb.type.text)
        MissingList(warnings, invoice, onEdit = onEdit?.let {
            {
                close()
                it()
            }
        })
        TwoButtons(
            { SbButton(t("Annuleren"), close, it, ButtonKind.Outline) },
            {
                SbButton(t(if (complete) window.label else window.anywayLabel), {
                    onClose()
                    window.run(invoice)
                }, it, if (complete) ButtonKind.Primary else ButtonKind.Outline, compact = true)
            },
        )
    }
}

/** Asks when an invoice was paid; that date decides in which year the income counts. */
@Composable
private fun PaidSheet(invoice: Invoice, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = Dates.today()
    var day by rememberSaveable { mutableStateOf((invoice.datePaid?.let(::dayOf) ?: today).toString()) }
    val date = LocalDate.parse(day)
    SbSheet(onClose, title = t("cashflow.paidTitle", "number" to invoice.invoiceNumber)) { _ ->
        Text("${invoice.clientName} · ${euro(invoice.total)}", style = Sb.type.text, color = Sb.colors.muted)
        DayField(date, { if (it != null) day = it.toString() }, t("Datum van betaling"), error = if (date > today) t("cashflow.paidInFuture") else null)
        Hint(earlyPaymentHint(date, invoice.dateCreated) ?: t("cashflow.paidHint"))
        SaveButton(t(if (invoice.datePaid == null) "Markeer als betaald" else "Opslaan"), enabled = date <= today) { onPick(date) }
    }
}
