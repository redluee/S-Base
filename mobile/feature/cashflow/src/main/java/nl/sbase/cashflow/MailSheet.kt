package nl.sbase.cashflow

import android.util.Base64
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Send
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics

@Serializable
private data class MailAnswer(val sent: Boolean = true, val invoice: Invoice)

/** What the server needs to know before a mail can go out is not there yet. [invoice] is how it is there now. */
internal class ChangedInvoice(val invoice: Invoice) : Exception()

/**
 * Mails the invoice as the server has it, with the PDF made of that. What waits on the phone goes first; when the
 * invoice turns out to have another number by then, nothing is sent and [ChangedInvoice] tells so.
 */
internal suspend fun sendMail(
    core: Core, shown: Invoice, mail: MailText, to: String, reminder: Boolean, makePdf: suspend (Invoice) -> File = { invoicePdf(core, it) },
): Invoice {
    core.sync.run(false)
    val waiting = core.store.pending.value.filter { it.change.module == MODULE }
    waiting.firstOrNull { it.isRefused && it.change.kind == Kind.INVOICE_SAVE && core.store.currentId(shown.id) < 0 }
        ?.let { throw ApiException("cashflow.app.saveFirst", 409) }
    if (waiting.any { !it.isRefused }) throw ApiException(ApiException.OFFLINE, 0)
    val doc = CashflowDocs.invoice(core.store.currentId(shown.id))
    core.store.refresh(doc)?.let { throw it }
    val invoice = core.store.peek(doc) ?: throw ApiException("cashflow.invoiceNotFound", 404)
    if (invoice.invoiceNumber != shown.invoiceNumber || invoice.total != shown.total) throw ChangedInvoice(invoice)
    val pdf = withContext(Dispatchers.IO) { Base64.encodeToString(makePdf(invoice).readBytes(), Base64.NO_WRAP) }
    try {
        val answer = core.api.call<MailAnswer>(
            "POST", "/cashflow/invoices/${invoice.id}/send-email",
            body("to" to to, "subject" to mail.subject.trim(), "message" to mail.message, "pdfBase64" to pdf, "reminder" to reminder),
            readTimeoutSeconds = 90,
        )
        core.store.put(doc, answer.invoice)
        return answer.invoice
    } finally {
        // Also after a failure: the connection may have gone just after the mail went out, and then the invoice says so.
        core.store.invalidate(MODULE)
    }
}

/** What was mailed before, so nobody sends the same twice without knowing. */
private fun earlierMail(invoice: Invoice): String? = when {
    invoice.remindedAt != null && invoice.remindedAt > (invoice.mailedAt ?: 0) -> t("cashflow.lastReminded", "date" to dateText(invoice.remindedAt, DateStyle.Long))
    invoice.mailedAt != null -> t("cashflow.lastMailed", "date" to dateText(invoice.mailedAt, DateStyle.Long))
    else -> null
}

/** Mails an invoice, or a reminder of one that is late. What is missing on it can be filled in without losing the mail. */
@Composable
internal fun MailSheet(opened: Invoice, reminder: Boolean, onEdit: (() -> Unit)?, onClose: () -> Unit, onSent: (Invoice) -> Unit) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val actions = rememberActions()
    val invoice = rememberCurrent(opened)
    val usual = emailText(invoice, reminder)
    // Only what was typed: the rest follows from the invoice, also when that is filled in further.
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    val online by core.online.isOnline.collectAsStateWithLifecycle()

    val address = to ?: invoice.clientEmail.orEmpty()
    val mail = MailText(subject ?: usual.subject, message ?: usual.message)
    val recipients = readRecipients(address)
    fun send() {
        checked = true
        if (recipients == null || mail.subject.isBlank() || mail.message.isBlank()) return haptics.reject()
        busy = true
        actions.live({ busy = false }) {
            try {
                val sent = sendMail(core, invoice, mail, recipients, reminder)
                haptics.confirm()
                notices.say(t(if (reminder) "cashflow.toast.reminded" else "cashflow.toast.mailed", "number" to sent.invoiceNumber, "to" to recipients))
                onSent(sent)
            } catch (_: ChangedInvoice) {
                notices.error(t("cashflow.app.changedMeanwhile"))
            }
        }
    }
    SbSheet(
        onClose, title = t(if (reminder) "cashflow.sendReminder" else "cashflow.mailTitle"), unsaved = busy || to != null || subject != null || message != null,
    ) { _ ->
        Hint("${invoice.invoiceNumber} · ${invoice.clientName} · ${euro(invoice.total)}")
        MissingList(invoiceWarnings(invoice), invoice, onEdit = onEdit ?: {
            onClose()
            navigate("/cashflow/invoices/new?edit=${invoice.id}")
        })
        earlierMail(invoice)?.let { Hint(it) }
        SbField(
            address, { to = it }, t("Aan"), placeholder = t("naam@bedrijf.nl"), keyboard = Keys.email,
            error = if (checked && recipients == null) t("Vul een geldig e-mailadres in") else null,
        )
        SbField(
            mail.subject, { subject = it }, t("Onderwerp"), keyboard = Keys.text, error = if (checked && mail.subject.isBlank()) t("cashflow.emailSubjectRequired") else null,
        )
        SbField(
            mail.message, { message = it }, t("Bericht"), singleLine = false, minLines = 5, maxLines = 14, keyboard = Keys.long,
            error = if (checked && mail.message.isBlank()) t("cashflow.emailMessageRequired") else null,
        )
        Group(fill = Sb.colors.inset) {
            LinkRow(pdfName(invoice.invoiceNumber), look = Look(Lucide.Paperclip, Hue.Sand), detail = t("cashflow.attachment")) { previewing = true }
        }
        if (!online) Hint(t("cashflow.app.mailOffline"))
        SbButton(
            t(if (busy) "cashflow.sending" else "Versturen"), ::send, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Send,
            enabled = online && !busy, busy = busy,
        )
    }
    if (previewing) DocumentDialog(t("PDF-voorbeeld"), { invoicePdf(core, invoice) }) { previewing = false }
}
