package nl.sbase.cashflow

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Send
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.UserRound
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDocById

@Composable
fun InvoiceScreen(id: Long) = SbTheme(FinPalette) {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val state by rememberDocById(id, CashflowDocs::invoice)
    val does = rememberActions()
    val actions = rememberInvoiceActions(onRemoved = back)
    val invoice = state.data?.current()
    val edit = { navigate("/cashflow/invoices/new?edit=$id") }
    SbScreen(
        invoice?.invoiceNumber ?: t("Factuur"),
        actions = {
            if (invoice != null) {
                SbIconButton(Lucide.FileText, t("cashflow.app.openPdf"), { actions.pdf(invoice) })
                OverflowMenu(menuOf(invoice, actions, edit))
            }
        },
    ) { padding ->
        val refresh = { does.refresh(CashflowDocs.invoice(id)) }
        PullRefresh(state.refreshing, refresh) {
            Loaded(state, refresh) { stored ->
                val shown = stored.current()
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Head(shown, actions, edit)
                    MissingList(invoiceWarnings(shown), shown, problems(shown, actions, edit))
                    Lines(shown)
                    InvoiceFacts(shown)
                }
            }
        }
    }
}

private fun menuOf(invoice: Invoice, actions: InvoiceActions, edit: () -> Unit): List<MenuItem> {
    val isDraft = invoice.status == Status.DRAFT
    val isPaid = invoice.status == Status.PAID
    val wasMailed = invoice.mailedAt != null || invoice.remindedAt != null
    return listOfNotNull(
        if (isDraft) null else MenuItem(t("Bewerken"), Lucide.Pencil, onClick = edit),
        if (!isDraft) null else MenuItem(t("cashflow.markSent"), Lucide.Send) { actions.markSent(invoice) },
        if (isDraft) null else MenuItem(t(if (wasMailed) "cashflow.sendInvoiceAgain" else "cashflow.mailTitle"), Lucide.Mail) { actions.mail(invoice) },
        if (!isPaid) null else MenuItem(t("Betaaldatum wijzigen"), Lucide.CalendarDays) { actions.askPaid(invoice) },
        if (!isPaid) null else MenuItem(t("cashflow.markUnpaid"), Lucide.Undo2) { actions.markUnpaid(invoice) },
        MenuItem(t("Verwijderen"), Lucide.Trash2, danger = true) { actions.remove(invoice) },
    )
}

/** What is not missing on the invoice but still wrong with it. */
private fun problems(invoice: Invoice, actions: InvoiceActions, edit: () -> Unit) = listOfNotNull(
    if (!hasNewerVersion(invoice.mailedAt, invoice.remindedAt, invoice.changedAt)) null
    else Problem(listOf(t("cashflow.changedAfterMail")), t("cashflow.sendAgain")) { actions.mail(invoice) },
    if (!isTermPassed(invoice.status, invoice.paymentDueDate)) null else Problem(listOf(t("cashflow.termPassed")), t("Bewerken"), edit),
)

/** What it is about, the amount, what its status is and what is usually done next. */
@Composable
private fun Head(invoice: Invoice, actions: InvoiceActions, edit: () -> Unit) {
    val reminded = invoice.remindedAt
    Group {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(aboutInvoice(invoice), style = Sb.type.text, color = Sb.colors.subtle)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Looks.status(invoice.status), size = 52.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Amount(invoice.total, style = Sb.type.figure.copy(fontSize = 30.sp), color = STRONG)
                    Hint(statusLine(invoice), danger = invoice.status == Status.OVERDUE)
                    if (invoice.status == Status.OVERDUE && reminded != null) Hint(t("cashflow.lastReminded", "date" to dateText(reminded, DateStyle.Long)))
                }
            }
            when {
                invoice.status == Status.DRAFT -> TwoButtons(
                    { SbButton(t("Bewerken"), edit, it, ButtonKind.Outline, Lucide.Pencil) },
                    { SbButton(t("Versturen"), { actions.mail(invoice) }, it, ButtonKind.Primary, Lucide.Mail) },
                )
                isReminder(invoice.status, invoice.total) -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SbButton(t("cashflow.sendReminder"), { actions.mail(invoice, reminder = true) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Bell)
                    SbButton(t("Markeer als betaald"), { actions.askPaid(invoice) }, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Check)
                }
                isOpen(invoice.status) -> SbButton(t("Markeer als betaald"), { actions.askPaid(invoice) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Check)
            }
        }
    }
}

/** What was charged. The total is at the top of the page. */
@Composable
private fun Lines(invoice: Invoice) {
    if (invoice.lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(t("Factuurregels"))
        Group {
            for (line in invoice.lines) {
                val (title, meta, isMissing) = lineText(line, invoice)
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    RowIcon(Looks.line(line.type))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = if (isMissing) Sb.colors.danger else Sb.colors.text)
                        if (meta.isNotEmpty()) Hint(meta)
                    }
                    Text(euro(line.totalCost), style = Sb.type.number)
                }
            }
            VatLines(vatGroups(invoice.lines.map { TaxedLine(it.type, it.totalCost, it.vatRate) }), invoice.net)
        }
    }
}

/** How the total came about: what it is without btw, and the btw per rate. Nothing when none is charged. */
@Composable
fun VatLines(groups: List<VatGroup>, net: Double) {
    if (groups.isEmpty()) return
    val rows = listOf(t("cashflow.withoutVatTotal") to net) + groups.map { group ->
        // Over which part only needs saying when it is not all of it.
        (if (group.net == net) vatName(group.rate) else t("cashflow.vatOver", "vat" to vatName(group.rate), "amount" to euro(group.net))) to group.vat
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((label, amount) in rows) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Hint(label, Modifier.weight(1f))
            Text(euro(amount), style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.subtle)
        }
    }
}

/** Everything about an invoice that is not at the top of its page or in its lines, folded with the main value in view. */
@Composable
private fun InvoiceFacts(invoice: Invoice) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val mail = rememberMailTo()
    fun copy(label: String, value: String): () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, value)))
            notices.say(t("common.copy.copied"))
        }
    }
    fun address(value: String?) = Fact(t("Adres"), value?.ifEmpty { null } ?: t("cashflow.missing"), value.isNullOrEmpty())
    val email = invoice.clientEmail?.ifEmpty { null }
    val iban = invoice.tradeNameIban?.ifEmpty { null }
    val name = invoice.tradeNameDisplay
    val isDueInView = isOpen(invoice.status) && invoice.paymentDueDate != null
    Group {
        Disclosure(t("cashflow.payment"), Look(Lucide.Landmark, Hue.Green), iban ?: invoice.invoiceNumber) {
            Facts(
                listOf(
                    Fact(t("IBAN"), iban, icon = Lucide.Copy, onClick = iban?.let { copy(t("IBAN"), it) }),
                    Fact(t("Betalingsreferentie"), invoice.invoiceNumber, icon = Lucide.Copy, onClick = copy(t("Betalingsreferentie"), invoice.invoiceNumber)),
                ),
            )
        }
        Disclosure(t("Klant"), Look(Lucide.UserRound, Hue.Pink), email ?: invoice.clientAddress?.ifEmpty { null } ?: invoice.clientName) {
            Facts(
                listOf(
                    Fact(t("cashflow.name"), invoice.clientName) { navigate("/cashflow/clients?client=${invoice.clientId}") },
                    address(invoice.clientAddress),
                    Fact(t("cashflow.emailShort"), email, onClick = email?.let { { mail(it) } }),
                    Fact(t("KVK-nummer"), invoice.clientKvk),
                ),
            )
        }
        if (!name.isNullOrEmpty()) Disclosure(t("cashflow.sender"), Looks.business, name) {
            Facts(listOf(Fact(t("cashflow.name"), name), address(invoice.tradeNameAddress), Fact(t("KVK-nummer"), invoice.tradeNameKvk), Fact(t("BTW-nummer"), invoice.tradeNameVat)))
        }
        fun date(moment: Long?) = moment?.let { dateText(it) }
        Disclosure(t("Factuurdetails"), Look(Lucide.CalendarDays, Hue.Cyan), date(invoice.dateCreated) ?: t("cashflow.withoutDate")) {
            Facts(
                listOf(
                    Fact(t("Project"), invoice.projectName) { navigate("/cashflow/projects?project=${invoice.projectId}") },
                    // Without a project it is at the top, next to the client.
                    Fact(t("cashflow.subject"), if (invoice.projectName.isNullOrEmpty()) null else invoice.name),
                    Fact(t("Factuurdatum"), date(invoice.dateCreated)),
                    Fact(t("cashflow.period"), periodText(invoice.period())),
                    Fact(t("cashflow.dueDate"), if (isDueInView) null else date(invoice.paymentDueDate)),
                    Fact(t("cashflow.mailedOn"), date(invoice.mailedAt)),
                    Fact(t("cashflow.reminderMailedOn"), if (invoice.status == Status.OVERDUE) null else date(invoice.remindedAt)),
                    Fact(t("cashflow.withKor"), t(if (invoice.isKor) "Van toepassing" else "Niet van toepassing")),
                ),
            )
        }
    }
}
