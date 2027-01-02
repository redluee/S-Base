package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.icons.Bell
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.Pencil
import nl.sbase.core.ui.icons.Send
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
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
    val edit = { navigate("/cashflow/invoices/new?edit=$id") }
    val visit = remember { Visit() }
    Box(Modifier.fillMaxSize()) {
        SbScreen(t("Factuur")) { padding ->
            val refresh = { does.refresh(CashflowDocs.invoice(id)) }
            PullRefresh(state.refreshing, refresh) {
                Loaded(state, refresh) { stored ->
                    val shown = stored.current()
                    CompositionLocalProvider(LocalVisit provides visit) {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + NAV_ROOM),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            PageHead(shown.invoiceNumber, aboutInvoice(shown), Modifier.part(0)) { RowMenu(menuOf(shown, actions, edit), shown.invoiceNumber) }
                            AmountCard(shown, actions, edit, Modifier.part(1))
                            MissingList(invoiceWarnings(shown), shown, Modifier.part(2), problems(shown, actions, edit))
                            Lines(shown, Modifier.part(2))
                            InvoiceFacts(shown, Modifier.part(3))
                        }
                    }
                }
            }
        }
        CashflowNav(Section.Invoices, Modifier.align(Alignment.BottomCenter)) { navigate(it.path) }
    }
}

/** What the page is about in large letters, and what it goes with. */
@Composable
internal fun PageHead(title: String, subtitle: String?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = Sb.type.display.copy(fontFeatureSettings = "tnum"), color = FinColors.strong)
        if (!subtitle.isNullOrEmpty()) Text(subtitle, style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.4.em), color = Sb.colors.muted)
    }
    actions()
}

/** The round button with everything that is not done often. */
@Composable
internal fun RowMenu(items: List<MenuItem>, subject: String, fill: Color = Sb.colors.surface) {
    var open by remember { mutableStateOf(false) }
    Box {
        SbIconButton(Lucide.Ellipsis, t("cashflow.actionsFor", "subject" to subject), { open = true }, fill = fill, size = 44.dp, iconSize = 18.dp)
        SbMenu(open, { open = false }, items)
    }
}

private fun menuOf(invoice: Invoice, actions: InvoiceActions, edit: () -> Unit): List<MenuItem> {
    val isDraft = invoice.status == Status.DRAFT
    val isPaid = invoice.status == Status.PAID
    val wasMailed = invoice.mailedAt != null || invoice.remindedAt != null
    return listOfNotNull(
        if (isDraft) null else MenuItem(t("Bewerken"), Lucide.Pencil, onClick = edit),
        MenuItem(t("cashflow.app.openPdf"), Lucide.Download) { actions.pdf(invoice) },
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
    if (!isTermPassed(invoice.status, invoice.paymentDueDate)) null else Problem(listOf(t("cashflow.termPassed")), t("Bewerken"), onOpen = edit),
)

private class Step(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The amount, what its status is and what is usually done next. */
@Composable
private fun AmountCard(invoice: Invoice, actions: InvoiceActions, edit: () -> Unit, modifier: Modifier) {
    val isLate = invoice.status == Status.OVERDUE
    val paid = Step("Markeer als betaald", Lucide.Check) { actions.askPaid(invoice) }
    val steps = when {
        invoice.status == Status.DRAFT -> listOf(Step("Versturen", Lucide.Mail) { actions.mail(invoice) }, Step("Bewerken", Lucide.Pencil, edit))
        isReminder(invoice.status, invoice.total) -> listOf(Step("cashflow.sendReminder", Lucide.Bell) { actions.mail(invoice, reminder = true) }, paid)
        isOpen(invoice.status) -> listOf(paid)
        else -> emptyList()
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            key(invoice.status) { IconTile(Looks.status(invoice.status), Modifier.comesIn(Entrance.Popped), 48.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.43.em, lineBreak = LineBreak.Heading)
                Amount(invoice.total, style = Sb.type.figure.copy(fontSize = 30.sp, lineHeight = 1.1.em, letterSpacing = (-0.02).em), color = FinColors.strong)
                Text(statusLine(invoice), style = style, color = if (isLate) Sb.colors.danger else Sb.colors.muted)
                if (isLate && invoice.remindedAt != null) Text(t("cashflow.lastReminded", "date" to dateText(invoice.remindedAt, DateStyle.Long)), style = style, color = Sb.colors.muted)
            }
        }
        if (steps.isNotEmpty()) NextSteps(steps)
    }
}

/** Two of them fit next to each other without their icons, unless the letters are large. */
@Composable
private fun NextSteps(steps: List<Step>) {
    val isTall = LocalDensity.current.fontScale > 1.15f
    @Composable
    fun button(index: Int, modifier: Modifier) {
        val step = steps[index]
        SbButton(
            t(step.label), step.onClick, modifier, if (index == 0) ButtonKind.Primary else ButtonKind.Default, step.icon.takeIf { steps.size == 1 || isTall }, compact = true,
        )
    }
    if (isTall) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (index in steps.indices) button(index, Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (index in steps.indices) button(index, Modifier.weight(1f)) }
}

/** What was charged. The total is at the top of the page. */
@Composable
private fun Lines(invoice: Invoice, modifier: Modifier) {
    if (invoice.lines.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Titled(t("Factuurregels")) {
            Group {
                invoice.lines.forEachIndexed { index, line ->
                    val (title, meta, isMissing) = lineText(line, invoice)
                    Row(
                        Modifier.rowComesIn(index).fillMaxWidth().background(rowFill()).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RowIcon(Looks.line(line.type))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.5.em), color = if (isMissing) Sb.colors.danger else Sb.colors.text)
                            if (meta.isNotEmpty()) Hint(meta)
                        }
                        Text(euro(line.totalCost), style = figures(16))
                    }
                }
            }
        }
        VatLines(vatGroups(invoice.lines.map { TaxedLine(it.type, it.totalCost, it.vatRate) }), invoice.net)
    }
}
