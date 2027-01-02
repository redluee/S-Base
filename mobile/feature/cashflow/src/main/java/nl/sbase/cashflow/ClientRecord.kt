package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.MapPin
import nl.sbase.core.ui.icons.ReceiptText
import com.composables.icons.lucide.ScrollText
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.WalletMinimal
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb

/** Everything about a client, with what can be done for it. */
@Composable
internal fun ClientRecord(client: Client, share: Int?, invoices: List<InvoiceRow>, onClose: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val openInvoice = rememberOpenInvoice()
    val mail = rememberMailTo()
    val path = "/cashflow/invoices?clientId=${client.id}"
    var contract by remember { mutableStateOf(false) }
    val latest = remember(invoices, client.id) { invoices.filter { it.clientId == client.id }.sortedByDescending { it.moment }.take(3).map(InvoiceRow::current) }
    Pane(onClose, client.name, lead = { ClientAvatar(client.id, client.name, size = 56.dp) }, footer = { EditButton(onEdit) }) { _ ->
        owed(client.totalOpen, client.totalOverdue).late?.let { late -> Attention(t("cashflow.amountOverdue", "total" to late)) { navigate("$path&status=overdue") } }
        if (client.stats.years.isNotEmpty()) ClientFigures(client, share)
        if (latest.isNotEmpty()) Titled(t("cashflow.latestInvoices")) {
            Group { latest.forEachIndexed { index, row -> InvoiceItem(row, Modifier.rowComesIn(index), hidesClient = true) { openInvoice(row) } } }
        }
        Facts(
            listOf(
                Fact(t("cashflow.emailShort"), client.email ?: t("cashflow.missing"), client.email == null, Lucide.Mail),
                Fact(t("Adres"), client.address ?: t("cashflow.missing"), client.address == null, Lucide.MapPin),
                Fact(t("cashflow.hourlyRate"), client.standardRate?.let(::rateText), icon = Lucide.WalletMinimal),
                Fact(t("cashflow.term"), termText(client.paymentTermDays), icon = Lucide.Timer),
                Fact(t("KVK-nummer"), client.kvkNumber, icon = Lucide.Hash),
                Fact(t("cashflow.clientSince"), clientSince(client), icon = Lucide.CalendarClock),
            ),
        )
        Group {
            LinkRow(t("Nieuwe factuur"), look = Look(Lucide.FilePlus, Hue.Green)) { navigate("/cashflow/invoices/new?clientId=${client.id}") }
            if (client.invoiceCount > 0) LinkRow(t("cashflow.allInvoices"), end = client.invoiceCount.toString(), look = Looks.invoices) { navigate(path) }
            if (client.projectCount > 0) LinkRow(t("Projecten"), end = client.projectCount.toString(), look = Looks.projects) { navigate("/cashflow/projects?clientId=${client.id}") }
            if (client.contractPdfPath != null) LinkRow(t("Contract bekijken"), look = Look(Lucide.ScrollText, Hue.Sand)) { contract = true }
            client.email?.let { address -> LinkRow(t("cashflow.writeMail"), look = Look(Lucide.Mail, Hue.Cyan)) { mail(address) } }
            LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false, onClick = onRemove)
        }
    }
    if (contract) client.contractPdfPath?.let { url ->
        DocumentDialog(client.name, { attachment(core, url, client.contractPdfName ?: t("Contract.pdf")) }) { contract = false }
    }
}

@Composable
private fun ClientFigures(client: Client, share: Int?) {
    val stats = client.stats
    Column(Modifier.clip(RoundedCornerShape(Sb.colors.cardRadius)).background(rowFill())) {
        StatGrid(
            listOfNotNull(
                Stat(INCOME_LOOK, t("Omzet"), stats.income, note = share?.let { t("cashflow.shareOfIncome", "share" to it) }),
                Stat(OPEN_LOOK, t("Openstaand"), client.totalOpen, note = count("cashflow.invoiceCount", stats.chargedCount - stats.paidCount)),
                stats.averageInvoice?.let { Stat(Look(Lucide.ReceiptText, Hue.Violet), t("cashflow.averageInvoice"), it, note = t("cashflow.withoutVatShort")) },
                stats.daysToPay?.let { Stat(DAYS_LOOK, t("cashflow.paysAfter"), value = count("cashflow.dayCount", it), note = t("cashflow.onAverage")) },
            ),
            fill = Color.Transparent,
        )
        PerYear(stats.years)
    }
}

private class YearPart(val label: String, private val tone: () -> Color, val amount: (ClientYear) -> Double) {
    val color get() = tone()
    val isPlanned = label == "cashflow.planned"
}

private val PARTS = listOf(
    YearPart("Omzet", { INCOME }, ClientYear::paid), YearPart("Openstaand", { Hue.Yellow.color }, ClientYear::open), YearPart("cashflow.planned", { Hue.Cyan.color }, ClientYear::planned),
)

/** What a client brought in per year, with what is still open or planned behind it. */
@Composable
private fun PerYear(years: List<ClientYear>) {
    val shown = years.sortedByDescending { it.year }.take(5)
    fun total(year: ClientYear) = sumAmounts(PARTS.map { maxOf(it.amount(year), 0.0) })
    val highest = maxOf(shown.maxOf(::total), 1.0)
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CapsTitle(t("cashflow.perYear"), Modifier.weight(1f))
            for (part in PARTS) if (shown.any { part.amount(it) > 0 }) LegendMark(part.color, t(part.label), part.isPlanned, size = 12)
        }
        for (year in shown) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                year.year.toString(), Modifier.widthIn(min = 40.dp), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = Sb.colors.subtle,
            )
            YearBar(PARTS.filter { it.amount(year) > 0 }, year, highest, Modifier.weight(1f))
            Text(euro(total(year)), style = figures(14), maxLines = 1)
        }
    }
}

@Composable
private fun YearBar(parts: List<YearPart>, year: ClientYear, highest: Double, modifier: Modifier) = Row(
    modifier.height(16.dp).comesIn(Entrance.Widen), horizontalArrangement = Arrangement.spacedBy(2.dp),
) {
    parts.forEachIndexed { index, part ->
        val (start, end) = (if (index == 0) 4.dp else 0.dp) to (if (index == parts.lastIndex) 6.dp else 0.dp)
        val box = Modifier.weight((part.amount(year) / highest).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(start, end, end, start))
        Box(if (part.isPlanned) box.background(part.color.copy(alpha = 0.12f)).dashed(part.color, 5.dp, 2.dp, 5.dp, 3.dp) else box.background(part.color))
    }
    val left = 1 - parts.sumOf(fun(part: YearPart) = part.amount(year)) / highest
    if (left > 0.001) Box(Modifier.weight(left.toFloat()))
}
