package nl.sbase.cashflow

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownUp
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.ScrollText
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.TrendingUp
import com.composables.icons.lucide.WalletMinimal
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc

/** Opens the mail app with a new message. */
@Composable
fun rememberMailTo(): (String) -> Unit {
    val context = LocalContext.current
    val notices = LocalNotices.current
    return { address ->
        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null))) }
            .onFailure { notices.error(t("app.noApp")) }
    }
}

@Composable
fun ClientsScreen(query: Query, bar: @Composable () -> Unit) {
    val state by rememberDoc(CashflowDocs.clients)
    val invoices by rememberDoc(CashflowDocs.invoices)
    val actions = rememberActions()
    val notices = LocalNotices.current
    val confirm = rememberConfirm()
    var text by rememberSaveable { mutableStateOf(query["q"].orEmpty()) }
    var sort by rememberSaveable { mutableStateOf(ClientSort.Relevance) }
    var opened by rememberSaveable { mutableStateOf(query.id("client")) }
    var form by rememberSaveable { mutableStateOf<Long?>(null) }
    var kept by rememberSaveable { mutableStateOf<Long?>(null) }
    val clients = state.data.orEmpty()
    val found = remember(state.data, text, sort) {
        sortClients(clients.filter { matches(text, listOf(it.name, it.email, it.address, it.kvkNumber)) }, sort)
    }

    SectionScreen(
        t("Klanten"), bar, state, listOf(CashflowDocs.clients, CashflowDocs.invoices), t("Nieuwe klant"), { form = 0 }, spacing = 0.dp,
        actions = {
            if (clients.size > 1) OverflowMenu(ClientSort.entries.map { MenuItem(it.label) { sort = it } }, sort.label, Lucide.ArrowDownUp)
        },
    ) { all ->
        if (all.isEmpty()) return@SectionScreen item { EmptyState(t("cashflow.noClientsTitle"), text = t("cashflow.noClientsText"), icon = Looks.clients.icon) }
        val active = all.filter { it.stats.chargedCount > 0 }
        if (active.size > 1) item("figures") { AllClients(all, active.size, Modifier.padding(bottom = 14.dp)) }
        item("find") {
            ListToolbar(text, { text = it }, t("cashflow.searchClients"), all.size, emptyList(), { text = "" }, count("cashflow.clientCount", found.size), Modifier.padding(bottom = 10.dp))
        }
        if (found.isEmpty()) item { NoMatch(true) { text = "" } }
        itemsIndexed(found, { _, client -> client.id }) { index, client ->
            val (value, note) = clientIncome(client)
            val meta = clientSummary(client)
            ListRow(
                client.name, meta.text, Modifier.animateItem().groupRow(index, found.size), metaDanger = meta.danger, value = value, note = note,
                lead = { ClientAvatar(client.id, client.name) },
            ) { opened = client.id }
        }
    }

    clients.byId(opened, Client::id)?.let { client ->
        ClientRecord(client, shareOf(client, clients), invoices.data.orEmpty(), { opened = null }, { form = client.id }) {
            if (client.invoiceCount > 0) kept = client.id
            else confirm(
                t("cashflow.deleteTitle", "name" to client.name),
                if (client.projectCount > 0) t("cashflow.clientProjectsGoToo", "projects" to count("cashflow.projectCount", client.projectCount)) else t("cashflow.clientIsEmpty"),
            ) {
                opened = null
                actions.submit(CashflowChanges.deleteClient(client))
                notices.say(t("cashflow.toast.deleted", "name" to client.name))
            }
        }
    }
    form?.let { id ->
        ClientSheet(clients.byId(id, Client::id), { form = null }) { saved ->
            notices.say(t(if (id == 0L) "cashflow.toast.added" else "cashflow.toast.saved", "name" to saved.name))
            form = null
        }
    }
    clients.byId(kept, Client::id)?.let { client ->
        InUseSheet(
            t("cashflow.clientStaysTitle", "name" to client.name),
            t("cashflow.clientStaysText", "invoices" to count("cashflow.invoiceCount", client.invoiceCount)), "/cashflow/invoices?clientId=${client.id}",
        ) { kept = null }
    }
}

private val INCOME_LOOK = Look(Lucide.TrendingUp, Hue.Green)
private val OPEN_LOOK = Look(Lucide.Hourglass, Hue.Yellow)
private val DAYS_LOOK = Look(Lucide.Timer, Hue.Cyan)

@Composable
private fun AllClients(clients: List<Client>, active: Int, modifier: Modifier) = StatGrid(
    listOfNotNull(
        Stat(INCOME_LOOK, t("Omzet"), sumAmounts(clients.map { it.stats.income })),
        Stat(OPEN_LOOK, t("Openstaand"), sumAmounts(clients.map { it.totalOpen })),
        averageDaysToPay(clients)?.let { Stat(DAYS_LOOK, t("cashflow.paysAfter"), value = count("cashflow.dayCount", it)) },
        Stat(Looks.clients, t("cashflow.withInvoices"), value = count("cashflow.clientCount", active)),
    ),
    modifier, Hue.Pink.color.copy(alpha = 0.1f),
)

@Composable
private fun ClientRecord(client: Client, share: Int?, invoices: List<InvoiceRow>, onClose: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val openInvoice = rememberOpenInvoice()
    val mail = rememberMailTo()
    val path = "/cashflow/invoices?clientId=${client.id}"
    var contract by remember { mutableStateOf(false) }
    val latest = remember(invoices, client.id) { invoices.filter { it.clientId == client.id }.sortedByDescending { it.moment }.take(3).map(InvoiceRow::current) }
    SbSheet(onClose) { _ ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ClientAvatar(client.id, client.name, size = 52.dp)
            Text(client.name, Modifier.weight(1f), style = Sb.type.heading)
        }
        owed(client.totalOpen, client.totalOverdue).late?.let { late -> Attention(t("cashflow.amountOverdue", "total" to late)) { navigate("$path&status=overdue") } }
        if (client.stats.years.isNotEmpty()) ClientFigures(client, share)
        if (latest.isNotEmpty()) {
            GroupTitle(t("cashflow.latestInvoices"))
            Group(fill = Sb.colors.inset) { for (row in latest) InvoiceItem(row, hidesClient = true) { openInvoice(row) } }
        }
        Facts(
            listOf(
                Fact(t("cashflow.emailShort"), client.email ?: t("cashflow.missing"), client.email == null, Lucide.Mail, client.email?.let { { mail(it) } }),
                Fact(t("Adres"), client.address ?: t("cashflow.missing"), client.address == null, Lucide.MapPin),
                Fact(t("cashflow.hourlyRate"), client.standardRate?.let(::rateText), icon = Lucide.WalletMinimal),
                Fact(t("cashflow.term"), termText(client.paymentTermDays), icon = Lucide.Timer),
                Fact(t("KVK-nummer"), client.kvkNumber, icon = Lucide.Hash),
                Fact(t("cashflow.clientSince"), clientSince(client), icon = Lucide.CalendarClock),
            ),
        )
        Group(fill = Sb.colors.inset) {
            if (client.invoiceCount > 0) LinkRow(t("cashflow.allInvoices"), detail = client.invoiceCount.toString(), look = Looks.invoices) { navigate(path) }
            if (client.projectCount > 0) LinkRow(t("Projecten"), detail = client.projectCount.toString(), look = Looks.projects) { navigate("/cashflow/projects?clientId=${client.id}") }
            if (client.contractPdfPath != null) LinkRow(t("Contract bekijken"), look = Look(Lucide.ScrollText, Hue.Sand)) { contract = true }
            LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false, onClick = onRemove)
        }
        RecordFoot(onEdit) { SbButton(t("Nieuwe factuur"), { navigate("/cashflow/invoices/new?clientId=${client.id}") }, it, ButtonKind.Primary, Lucide.FilePlus) }
    }
    if (contract) client.contractPdfPath?.let { url ->
        DocumentDialog(client.name, { attachment(core, url, client.contractPdfName ?: t("Contract.pdf")) }) { contract = false }
    }
}

@Composable
private fun ClientFigures(client: Client, share: Int?) {
    val stats = client.stats
    StatGrid(
        listOfNotNull(
            Stat(INCOME_LOOK, t("Omzet"), stats.income, note = share?.let { t("cashflow.shareOfIncome", "share" to it) }),
            Stat(OPEN_LOOK, t("Openstaand"), client.totalOpen, note = count("cashflow.invoiceCount", stats.chargedCount - stats.paidCount)),
            stats.averageInvoice?.let { Stat(Look(Lucide.ReceiptText, Hue.Violet), t("cashflow.averageInvoice"), it, note = t("cashflow.withoutVatShort")) },
            stats.daysToPay?.let { Stat(DAYS_LOOK, t("cashflow.paysAfter"), value = count("cashflow.dayCount", it), note = t("cashflow.onAverage")) },
        ),
        fill = Sb.colors.inset,
    )
    val shown = stats.years.sortedByDescending { it.year }.take(5)
    fun parts(year: ClientYear) = listOf(year.paid to INCOME, year.open to Hue.Yellow.color, year.planned to Hue.Cyan.color.copy(alpha = 0.45f)).filter { it.first > 0 }
    fun total(year: ClientYear) = sumAmounts(parts(year).map { it.first })
    val highest = maxOf(shown.maxOf(::total), 1.0)
    GroupTitle(t("cashflow.perYear"))
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (year in shown) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(year.year.toString(), Modifier.width(40.dp), style = Sb.type.small, color = Sb.colors.subtle)
            Row(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(Sb.colors.raised)) {
                for ((amount, color) in parts(year)) Box(Modifier.weight((amount / highest).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(color))
                val left = 1 - total(year) / highest
                if (left > 0.001) Box(Modifier.weight(left.toFloat()))
            }
            Text(euro(total(year)), style = Sb.type.number, maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((color, label) in listOf(INCOME to "Omzet", Hue.Yellow.color to "Openstaand", Hue.Cyan.color.copy(alpha = 0.45f) to "cashflow.planned")) {
                if (shown.any { year -> parts(year).any { it.second == color } }) LegendMark(color, t(label))
            }
        }
    }
}

@Composable
fun LegendMark(color: androidx.compose.ui.graphics.Color, label: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, CircleShape))
        Text(label, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
