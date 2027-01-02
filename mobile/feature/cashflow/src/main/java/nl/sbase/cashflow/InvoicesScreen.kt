package nl.sbase.cashflow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberDoc

private val filterSaver = listSaver<InvoiceFilters, String>(
    { listOf(it.query, it.clientId?.toString().orEmpty(), it.projectId?.toString().orEmpty(), it.year, it.status, it.sort.name) },
    { InvoiceFilters(it[0], it[1].toLongOrNull(), it[2].toLongOrNull(), it[3], it[4], Sort.valueOf(it[5])) },
)

@Composable
fun InvoicesScreen(query: Query) {
    val store = LocalCore.current.store
    val navigate = LocalNavigate.current
    val state by rememberDoc(CashflowDocs.invoices)
    val clients by rememberDoc(CashflowDocs.clients)
    val projects by rememberDoc(CashflowDocs.projects)
    val pending by store.pending.collectAsStateWithLifecycle()
    val actions = rememberInvoiceActions()
    val open = rememberOpenInvoice()
    var filters by rememberSaveable(stateSaver = filterSaver) {
        mutableStateOf(
            InvoiceFilters(
                query["q"].orEmpty(), query.id("clientId"), query.id("projectId"), query["year"].orEmpty(),
                query["status"].orEmpty().let { if (it == Status.SENT) FILTER_OPEN else it }, Sort.of(query["sortBy"], query["sortOrder"]),
            ),
        )
    }
    val rows = remember(state.data) { state.data.orEmpty().map(InvoiceRow::current) }
    val inScope = remember(rows, filters, pending.size) {
        // A client made just now gets another id once the server knows it.
        filterInvoices(rows, filters.copy(clientId = filters.clientId?.let(store::currentId), projectId = filters.projectId?.let(store::currentId)))
    }
    val found = remember(inScope, filters.status, filters.sort) { sortInvoices(inScope.filter { matchesStatus(it.status, filters.status) }, filters.sort) }
    val groups = remember(found, filters.sort) { if (filters.sort.isByDate) invoiceGroups(found, Int.MAX_VALUE) else emptyList() }
    val unsaved = remember(pending) { unsavedInvoices(pending) }
    val list = rememberLazyListState()

    SectionScreen(
        t("Facturen"), state, listOf(CashflowDocs.invoices, CashflowDocs.clients, CashflowDocs.projects), t("Nieuwe factuur"),
        { navigate("/cashflow/invoices/new" + (filters.projectId?.let { "?projectId=$it" } ?: filters.clientId?.let { "?clientId=$it" }.orEmpty())) }, list, 0.dp,
    ) { all ->
        for (one in unsaved) item("unsaved-${one.seq}") {
            Attention(t("cashflow.app.notSaved", "number" to one.invoice.invoiceNumber, "reason" to one.error), Modifier.part(0).padding(bottom = 20.dp)) {
                navigate("/cashflow/invoices/new?restore=${one.seq}")
            }
        }
        if (all.isEmpty()) return@SectionScreen item { Nothing(t("cashflow.noInvoicesTitle"), t("cashflow.noInvoicesText"), Looks.invoices, Modifier.part(0)) }
        item("status") { StatusPanel(inScope, filters.status, Modifier.part(0).padding(bottom = 20.dp)) { filters = filters.copy(status = it) } }
        item("find") {
            ListToolbar(
                filters.query, { filters = filters.copy(query = it) }, t("cashflow.searchInvoices"), all.size,
                invoiceChoices(all, clients.data.orEmpty(), projects.data.orEmpty(), filters) { filters = it },
                { filters = InvoiceFilters(status = filters.status) },
                joined(count("cashflow.invoiceCount", found.size), if (found.isEmpty()) null else euro(totalOf(found))), Modifier.part(1), saysResult = false,
            )
        }
        if (found.isEmpty()) item("nothing") { NoMatch(!filters.isNarrowed, Modifier.part(2)) { filters = if (filters.isNarrowed) InvoiceFilters() else filters.copy(query = "") } }
        if (filters.sort.isByDate) for (group in groups) {
            item("group-${group.month}") {
                GroupTitle(group.month?.let(::monthText) ?: t("cashflow.drafts"), slides().part(2).padding(top = 22.dp, bottom = 8.dp), euro(group.total))
            }
            invoiceRows(group.rows, if (group.month == null) RowDate.Draft else RowDate.InMonth, actions, open)
        } else {
            item("gap") { Gap(20.dp) }
            invoiceRows(found, if (filters.sort.by == "dueDate") RowDate.Due else RowDate.Invoice, actions, open)
        }
        val year = filters.year.ifEmpty { Dates.today().year.toString() }.toIntOrNull()
        val missing = if (year == null || filters.copy(year = "", sort = Sort.Newest) != InvoiceFilters()) emptyList() else missingNumbers(all.map { it.invoiceNumber }, year)
        if (missing.isNotEmpty()) item("missing") {
            val more = missing.size - 6
            Hint(
                t("cashflow.app.skipped", "year" to year!!, "numbers" to missing.take(6).joinToString(", ") + if (more > 0) " (+$more)" else ""),
                Modifier.part(3).padding(horizontal = 4.dp, vertical = 20.dp),
            )
        }
    }
}

private fun LazyListScope.invoiceRows(rows: List<InvoiceRow>, rowDate: RowDate, actions: InvoiceActions, open: (InvoiceRow) -> Unit) =
    itemsIndexed(rows, { _, row -> row.id }) { index, row ->
        var menu by remember { mutableStateOf(false) }
        val navigate = LocalNavigate.current
        val isOpen = isOpen(row.status)
        Box(slides().rowComesIn(index).groupRow(index, rows.size)) {
            SwipeRow(
                radius = 0.dp,
                toRight = when {
                    isOpen -> SwipeAction(Lucide.Check, Sb.colors.accent, t("Markeer als betaald"), leaves = false) { actions.pay(row.asInvoice(), Dates.today(), partial = true) }
                    row.status == Status.DRAFT -> SwipeAction(Lucide.Mail, Sb.colors.accent, t("Versturen"), leaves = false) { actions.withAll(row) { actions.mail(it) } }
                    else -> null
                },
                toLeft = if (!isReminder(row.status, row.total)) null
                else SwipeAction(Lucide.Bell, Hue.Yellow.color, t("cashflow.sendReminder"), leaves = false) { actions.withAll(row) { actions.mail(it, reminder = true) } },
            ) { InvoiceItem(row, rowDate = rowDate, onLongPress = { menu = true }) { open(row) } }
            SbMenu(
                menu, { menu = false },
                listOfNotNull(
                    if (isOpen) MenuItem(t("Markeer als betaald"), Lucide.Check) { actions.askPaid(row.asInvoice(), partial = true) } else null,
                    MenuItem(t("cashflow.app.openPdf"), Lucide.FileText) { actions.withAll(row, actions::pdf) },
                    MenuItem(t("Bewerken"), Lucide.Pencil) { navigate("/cashflow/invoices/new?edit=${row.id}") },
                    MenuItem(t("Verwijderen"), Lucide.Trash2, danger = true) { actions.withAll(row, actions::remove) },
                ),
            )
        }
    }

/** How many invoices there are of each status and what they add up to. A tap shows only those, a second tap all of them again. */
@Composable
private fun StatusPanel(rows: List<InvoiceRow>, chosen: String, modifier: Modifier, onChoose: (String) -> Unit) {
    val parts = listOf(FILTER_OPEN to "Openstaand", Status.OVERDUE to "Te laat", Status.DRAFT to "cashflow.drafts", Status.PAID to "Betaald")
    StatGrid(
        parts.map { (status, label) ->
            val own = rows.filter { matchesStatus(it.status, status) }
            val look = Looks.status(status)
            // Nothing late is good news: no red for it.
            val shown = if (status == Status.OVERDUE && own.isEmpty()) look.copy(hue = Hue.Grey) else look
            Stat(shown, t(label), totalOf(own), count = own.size.toString(), selected = chosen == status, faint = own.isEmpty()) { onChoose(if (chosen == status) "" else status) }
        },
        modifier, BAND,
    )
}

private fun yearLabel(year: String) = if (year.startsWith("paid-")) t("cashflow.paidInYear", "year" to year.removePrefix("paid-")) else year

private fun invoiceChoices(
    rows: List<InvoiceRow>, clients: List<Client>, projects: List<Project>, filters: InvoiceFilters, onChange: (InvoiceFilters) -> Unit,
): List<Choice> {
    val years = yearOptions(rows, filters.year)
    val project = projects.firstOrNull { it.id == filters.projectId }
    fun chooseClient(id: Long?) = onChange(filters.copy(clientId = id, projectId = if (id == null || project?.clientId == id) filters.projectId else null))
    return listOf(
        Choice(
            t("Klant"), filters.clientId?.toString().orEmpty(), listOf(Option("", t("Alle klanten"))) + clients.map { Option(it.id.toString(), it.name) },
            filters.clientId?.let { id -> clients.firstOrNull { it.id == id }?.name ?: t("Klant") }, { chooseClient(null) },
        ) { chooseClient(it.toLongOrNull()) },
        Choice(
            t("Project"), filters.projectId?.toString().orEmpty(),
            listOf(Option("", t("Alle projecten"))) + projects.filter { filters.clientId == null || it.clientId == filters.clientId }.map { Option(it.id.toString(), it.name, detail = it.clientName) },
            filters.projectId?.let { project?.name ?: t("Project") }, { onChange(filters.copy(projectId = null)) },
        ) { chosen ->
            val id = chosen.toLongOrNull()
            onChange(filters.copy(projectId = id, clientId = projects.firstOrNull { it.id == id }?.clientId ?: filters.clientId))
        },
        Choice(
            t("Jaar"), filters.year,
            listOf(Option("", t("Alle jaren"))) + years.dated.map { Option(it.toString(), it.toString(), t("cashflow.yearOfInvoice")) } +
                years.paid.map { Option(paidIn(it), yearLabel(paidIn(it)), t("cashflow.yearOfPayment")) },
            filters.year.ifEmpty { null }?.let(::yearLabel), { onChange(filters.copy(year = "")) },
        ) { onChange(filters.copy(year = it)) },
        Choice(
            t("Sorteer op"), filters.sort.name, Sort.entries.map { Option(it.name, t(it.label)) }, if (filters.sort == Sort.Newest) null else t(filters.sort.label),
            { onChange(filters.copy(sort = Sort.Newest)) },
        ) { onChange(filters.copy(sort = Sort.valueOf(it))) },
    )
}
