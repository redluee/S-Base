package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDownRight
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.ReceiptEuro
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
fun OverviewScreen(query: Query, bar: @Composable () -> Unit) {
    val navigate = LocalNavigate.current
    val goTo = LocalSection.current
    val today = Dates.today()
    var year by rememberSaveable { mutableIntStateOf(query["year"]?.toIntOrNull() ?: today.year) }
    val invoiceState by rememberDoc(CashflowDocs.invoices)
    val clients by rememberDoc(CashflowDocs.clients)
    val names by rememberDoc(CashflowDocs.tradeNames)
    val korState by rememberDoc(CashflowDocs.kor)
    val stats by rememberDoc(CashflowDocs.dashboard(year))
    // Keeps the figures of the year before in view until the new ones are there.
    val shown = remember { arrayOfNulls<Pair<Int, YearStats>>(1) }
    stats.data?.let { shown[0] = year to it }
    val current = shown[0]
    val invoices = remember(invoiceState.data) { invoiceState.data.orEmpty().map(InvoiceRow::current) }
    val state = if (current != null && stats.data == null && stats.isLoading) DocState(current.second, loaded = true, refreshing = true) else stats
    val isFuture = year > today.year
    val kor = korState.data

    fun isEmpty(stats: YearStats) = year == today.year && invoices.isEmpty() && stats.totalExpenses12m == 0.0 &&
        stats.firstRecordYear >= today.year && stats.lastRecordYear <= today.year

    SectionScreen(
        t("Cashflow"), bar, state,
        listOf(CashflowDocs.dashboard(year), CashflowDocs.invoices, CashflowDocs.clients, CashflowDocs.kor, CashflowDocs.tradeNames),
        t("Nieuwe factuur"), { navigate("/cashflow/invoices/new") }, spacing = 14.dp,
        actions = {
            if (stats.data?.let(::isEmpty) != true) YearStepper(year, yearRange(current?.second, year, today.year)) { year = it }
            if (LocalDensity.current.fontScale <= 1.15f) SbIconButton(Lucide.ReceiptEuro, t("Nieuwe uitgave"), { navigate("/cashflow/expenses?new=1") }, tint = Hue.Violet.color)
        },
    ) { figures ->
        if (isEmpty(figures)) return@SectionScreen item { FirstSteps(names.data.orEmpty().isNotEmpty(), kor?.isChosen == true, clients.data.orEmpty().isNotEmpty()) }
        val shownYear = current?.first ?: year
        val notice = kor?.notice
        if (notice != null && !isFuture) item("notice") {
            Attention(
                if (notice.isOver) count("cashflow.kor.over", notice.withoutVat.size) else t("cashflow.kor.near", "amount" to euro(korMeter(kor).distance)),
                soon = !notice.isOver,
            ) { goTo(Section.Business) }
        }
        item("year") { YearPanel(shownYear, today.year, figures, Modifier.graphicsLayer { alpha = if (shownYear == year) 1f else 0.6f }) }
        item("chart") { MonthChart(remember(shownYear, figures) { monthFigures(shownYear, figures) }, today.toString().take(7), figures.hasVat) }
        if (isFuture) item("planned") { Planned(invoices, year) }
        item("open") { ToReceive(invoices, hidesDrafts = isFuture) }
        if (!isFuture && kor != null) item("kor") { KorTile(kor) { goTo(Section.Business) } }
        item("clients") { TopClients(clients.data.orEmpty(), shownYear) { goTo(Section.Clients) } }
    }
}

@Composable
private fun RowScope.YearStepper(year: Int, range: IntRange, onChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    fun step(by: Int) {
        haptics.tick()
        onChange(year + by)
    }
    SbIconButton(Lucide.ChevronLeft, t("cashflow.app.previousYear"), { step(-1) }, enabled = year > range.first)
    Text(year.toString(), Modifier.widthIn(min = 44.dp), style = Sb.type.number, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
    SbIconButton(Lucide.ChevronRight, t("cashflow.app.nextYear"), { step(1) }, enabled = year < range.last)
}

private val PLANNED = Look(Lucide.CalendarClock, Hue.Cyan)

/** What was left over in the chosen year and the amounts that make it. Of a year to come it is what is planned. */
@Composable
private fun YearPanel(year: Int, currentYear: Int, stats: YearStats, modifier: Modifier) {
    val navigate = LocalNavigate.current
    fun countOf(status: String) = stats.statusTotals.firstOrNull { it.status == status }?.count ?: 0
    val expenses = stats.monthlyExpenses.sumOf { it.count }
    val drafts = countOf(Status.DRAFT)
    // A draft without a date is not planned yet, so its amount is not in here either.
    val plannedNote = if (stats.plannedCount == drafts) count("cashflow.draftCount", drafts) else t("cashflow.draftsOf", "count" to stats.plannedCount, "all" to drafts)
    val isFuture = year > currentYear
    val open = stats.open
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(BAND).padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val look = if (isFuture) PLANNED else Look(Lucide.PiggyBank, Hue.Green)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(look.icon, null, Modifier.size(18.dp), tint = look.hue.color)
                Text(t(if (isFuture) "cashflow.plannedIn" else "cashflow.result", "year" to year), Modifier.semantics { heading() }, style = Sb.type.label, color = BAND_NOTE)
            }
            Amount(if (isFuture) stats.totalPlanned else stats.netProfit12m, style = Sb.type.hero.copy(fontSize = 36.sp), color = STRONG)
            Text(if (isFuture) plannedNote else t("Omzet minus uitgaven"), style = Sb.type.small, color = BAND_NOTE)
        }
        val cells = listOfNotNull(
            if (stats.totalPaid12m == 0.0 && isFuture) null else Stat(
                Look(Lucide.ArrowDownRight, Hue.Green), t(if (stats.hasVat) "cashflow.netTurnover" else "Omzet"), stats.totalPaid12m,
                note = count("cashflow.paidCount", countOf(Status.PAID)),
            ) { navigate("/cashflow/invoices?year=${paidIn(year)}&status=paid") },
            if (expenses == 0 && isFuture) null else Stat(
                Look(Lucide.ArrowUpRight, Hue.Violet), t("Uitgaven"), stats.totalExpenses12m, note = count("cashflow.expenseCount", expenses),
            ) { navigate("/cashflow/expenses?year=$year") },
            if (isFuture) null else Stat(
                // It is of every year, so next to the figures of another year it says so.
                Look(Lucide.Hourglass, Hue.Yellow), t(if (year < currentYear) "cashflow.openNow" else "cashflow.toReceive"), open.total,
                note = if (open.overdueCount > 0) count("cashflow.overdueCount", open.overdueCount) else count("cashflow.invoiceCount", open.count),
                noteDanger = open.overdueCount > 0,
            ) { navigate("/cashflow/invoices?status=${if (open.overdueCount > 0 && open.overdueCount == open.count) Status.OVERDUE else FILTER_OPEN}") },
            if (stats.plannedCount == 0 || isFuture) null else Stat(PLANNED, t("cashflow.planned"), stats.totalPlanned, note = plannedNote) {
                navigate("/cashflow/invoices?status=draft&year=$year")
            },
        )
        if (cells.isNotEmpty()) StatGrid(cells, fill = androidx.compose.ui.graphics.Color.Transparent)
    }
}

/** The drafts of a year to come, in the order in which they go out. */
@Composable
private fun Planned(invoices: List<InvoiceRow>, year: Int) {
    val navigate = LocalNavigate.current
    val open = rememberOpenInvoice()
    val planned = remember(invoices, year) { plannedIn(invoices, year) }
    if (planned.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(t("cashflow.plannedIn", "year" to year))
        Group {
            for (row in planned.take(8)) InvoiceItem(row) { open(row) }
            if (planned.size > 8) LinkRow(t("cashflow.showAllPlanned"), detail = planned.size.toString()) { navigate("/cashflow/invoices?status=draft&year=$year") }
        }
    }
}

/** What still has to be paid, the longest overdue first, and what still has to be sent. */
@Composable
private fun ToReceive(invoices: List<InvoiceRow>, hidesDrafts: Boolean) {
    val navigate = LocalNavigate.current
    val openInvoice = rememberOpenInvoice()
    val open = remember(invoices) { openInvoices(invoices) }
    val drafts = invoices.count { it.status == Status.DRAFT }
    val nothingSent = invoices.size == drafts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(t("cashflow.toReceive"), total = if (open.isEmpty()) null else euro(totalOf(open)))
        Group {
            if (open.isEmpty()) Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                RowIcon(Looks.status(if (nothingSent) Status.DRAFT else Status.PAID))
                Text(t(if (invoices.isEmpty()) "cashflow.noInvoicesYet" else if (nothingSent) "cashflow.nothingSent" else "cashflow.allPaid"), style = Sb.type.text, color = Sb.colors.subtle)
            }
            for (row in open.take(3)) InvoiceItem(row, rowDate = RowDate.Due) { openInvoice(row) }
            if (open.size > 3) LinkRow(t("cashflow.showAllOpen"), detail = open.size.toString()) { navigate("/cashflow/invoices?status=open") }
            if (drafts > 0 && !hidesDrafts) LinkRow(
                count("cashflow.draftCount", drafts), detail = if (nothingSent) null else t("cashflow.notSentYet"), look = Looks.status(Status.DRAFT),
            ) { navigate("/cashflow/invoices?status=draft") }
        }
    }
}

/** Who brought in the most in the chosen year, with their part of all of it. A year to come has what is planned instead. */
@Composable
private fun TopClients(clients: List<Client>, year: Int, onAll: () -> Unit) {
    val navigate = LocalNavigate.current
    val (isPlanned, amounts) = remember(clients, year) { broughtIn(clients, year) }
    if (amounts.isEmpty()) return
    val all = sumAmounts(amounts.map { it.second })
    Group {
        LinkRow(t(if (isPlanned) "cashflow.plannedPerClient" else "cashflow.topClients"), look = Looks.clients, detail = t("cashflow.allClients"), onClick = onAll)
        for ((client, amount) in amounts.take(4)) {
            val share = Math.round(amount / all * 100).toInt()
            Row(
                Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(0.dp)) { navigate("/cashflow/clients?client=${client.id}") }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                ClientAvatar(client.id, client.name)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(client.name, Modifier.weight(1f), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(euro(amount), style = Sb.type.number)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProgressBar(share / 100f, Modifier.weight(1f).height(6.dp), if (isPlanned) Hue.Cyan.color else INCOME)
                        Text("$share%", style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
            }
        }
    }
}

/** What a first invoice needs, in the order that saves the most typing. */
@Composable
private fun FirstSteps(hasName: Boolean, hasKor: Boolean, hasClient: Boolean) {
    val navigate = LocalNavigate.current
    val goTo = LocalSection.current
    val notices = LocalNotices.current
    var adding by rememberSaveable { mutableStateOf("") }
    val steps = listOf(
        Triple("tradeName", Looks.business, hasName), Triple("kor", Looks.kor, hasKor), Triple("client", Looks.clients, hasClient), Triple("invoice", Looks.invoices, false),
    )
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("cashflow.welcomeTitle"), Modifier.semantics { heading() }, style = Sb.type.heading)
            Text(t("cashflow.welcomeText"), style = Sb.type.text, color = Sb.colors.subtle)
        }
        Group {
            for ((step, look, done) in steps) Row(
                Modifier.fillMaxWidth().tap(!done, shape = RoundedCornerShape(0.dp)) {
                    when (step) {
                        "kor" -> goTo(Section.Business)
                        "invoice" -> navigate("/cashflow/invoices/new")
                        else -> adding = step
                    }
                }.heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(if (done) Look(Lucide.Check, Hue.Green) else look)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t("cashflow.step.$step"), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = if (done) Sb.colors.muted else Sb.colors.text)
                    Hint(t(if (done) "cashflow.step.done" else "cashflow.step.${step}Text"))
                }
                if (!done) Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.muted)
            }
        }
    }
    val added = { name: String ->
        adding = ""
        notices.say(t("cashflow.toast.added", "name" to name))
    }
    if (adding == "tradeName") TradeNameSheet(null, { adding = "" }) { added(it.displayName) }
    if (adding == "client") ClientSheet(null, { adding = "" }) { added(it.name) }
}
