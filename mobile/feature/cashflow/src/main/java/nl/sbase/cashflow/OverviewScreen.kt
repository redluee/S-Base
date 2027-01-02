package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownRight
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.PiggyBank
import com.composables.icons.lucide.Plus
import nl.sbase.core.ui.icons.ReceiptEuro
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.map
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
fun OverviewScreen(query: Query) {
    val navigate = LocalNavigate.current
    val goTo = LocalSection.current
    val today = Dates.today()
    var year by rememberSaveable { mutableIntStateOf(query["year"]?.toIntOrNull() ?: today.year) }
    val invoiceState by rememberDoc(CashflowDocs.invoices)
    val clients by rememberDoc(CashflowDocs.clients)
    val names by rememberDoc(CashflowDocs.tradeNames)
    val korState by rememberDoc(CashflowDocs.kor)
    // Its own state per year, or the figures of one year are there as those of another for a moment.
    val stats by key(year) { rememberDoc(CashflowDocs.dashboard(year)) }
    // Keeps the figures of the year before in view until the new ones are there.
    val shown = remember { arrayOfNulls<Pair<Int, YearStats>>(1) }
    stats.data?.let { shown[0] = year to it }
    val current = shown[0]
    val invoices = remember(invoiceState.data) { invoiceState.data.orEmpty().map(InvoiceRow::current) }
    val state = if (current != null && stats.data == null && stats.isLoading) DocState(current.second, loaded = true, refreshing = true) else stats
    val kor = korState.data

    fun isEmpty(stats: YearStats) = year == today.year && invoices.isEmpty() && stats.totalExpenses12m == 0.0 &&
        stats.firstRecordYear >= today.year && stats.lastRecordYear <= today.year

    SectionScreen(
        t("Cashflow"), state,
        listOf(CashflowDocs.dashboard(year), CashflowDocs.invoices, CashflowDocs.clients, CashflowDocs.kor, CashflowDocs.tradeNames),
        t("Nieuwe factuur"), { navigate("/cashflow/invoices/new") }, actions = { AddExpense { navigate("/cashflow/expenses?new=1") } },
    ) { figures ->
        if (isEmpty(figures)) return@SectionScreen item { FirstSteps(names.data.orEmpty().isNotEmpty(), kor?.isChosen == true, clients.data.orEmpty().isNotEmpty()) }
        val shownYear = current?.first ?: year
        val isFuture = shownYear > today.year
        val isWaiting = shownYear != year
        val notice = kor?.notice
        item("years") { YearStepper(year, yearRange(current?.second, year, today.year), Modifier.part(0)) { year = it } }
        if (notice != null && !isFuture) item("notice") {
            Attention(
                if (notice.isOver) count("cashflow.kor.over", notice.withoutVat.size) else t("cashflow.kor.near", "amount" to euro(korMeter(kor).distance)),
                Modifier.part(1), soon = !notice.isOver,
            ) { goTo(Section.Business) }
        }
        item("year") { YearPanel(shownYear, today.year, figures, Modifier.part(1).waiting(isWaiting)) }
        item("chart") {
            MonthChart(remember(shownYear, figures) { monthFigures(shownYear, figures) }, today.toString().take(7), figures.hasVat, Modifier.part(2).waiting(isWaiting))
        }
        if (isFuture) item("planned") { Planned(invoices, shownYear, Modifier.part(3)) }
        item("open") { ToReceive(invoices, hidesDrafts = isFuture, Modifier.part(3)) }
        if (!isFuture && kor != null) item("kor") { KorTile(kor, Modifier.part(3)) { goTo(Section.Business) } }
        item("clients") { TopClients(clients.data.orEmpty(), shownYear, Modifier.part(3)) { goTo(Section.Clients) } }
    }
}

/** Figures of another year than the one that was asked for. */
private fun Modifier.waiting(isWaiting: Boolean) = graphicsLayer { alpha = if (isWaiting) 0.5f else 1f }

/** A receipt with a small plus, next to the main button of the page. */
@Composable
private fun AddExpense(onAdd: () -> Unit) = Box {
    SbIconButton(Lucide.ReceiptEuro, t("Nieuwe uitgave"), onAdd, fill = Sb.colors.raised, size = 44.dp, iconSize = 18.dp)
    Icon(Lucide.Plus, null, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 7.dp).size(14.dp).background(Sb.colors.raised, CircleShape), tint = Sb.colors.text)
}

/** One year back or on. The year comes in from the side it was on; a press on it gives all of them to choose from. */
@Composable
private fun YearStepper(year: Int, range: IntRange, modifier: Modifier, onChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var direction by rememberSaveable { mutableIntStateOf(0) }
    fun go(to: Int) {
        haptics.tick()
        direction = to.compareTo(year)
        onChange(to)
    }

    @Composable
    fun step(by: Int, label: String, icon: ImageVector) {
        val isThere = year + by in range
        SbIconButton(icon, t(label), { go(year + by) }, enabled = isThere, size = 44.dp, iconSize = 18.dp, tint = if (isThere) Sb.colors.subtle else FinColors.ring)
    }
    Row(modifier.fillMaxWidth().clip(CircleShape).background(Sb.colors.surface), verticalAlignment = Alignment.CenterVertically) {
        step(-1, "cashflow.app.previousYear", Lucide.ChevronLeft)
        Box(Modifier.weight(1f).height(44.dp).clipToBounds().tap(shape = CircleShape, scale = 0.96f) { choosing = true }, contentAlignment = Alignment.Center) {
            val swipe = Entrance.Swipe.let { it.copy(x = it.x * direction) }
            key(year) { Text(year.toString(), Modifier.then(if (direction == 0) Modifier else Modifier.comesIn(swipe, always = true)), style = figures(18), color = FinColors.strong) }
        }
        step(1, "cashflow.app.nextYear", Lucide.ChevronRight)
    }
    if (choosing) PickSheet(t("Jaar"), year.toString(), range.reversed().map { Option(it.toString(), it.toString()) }, { choosing = false }) { if (it.toInt() != year) go(it.toInt()) }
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
    val accent = Sb.colors.accent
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
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(BAND).drawBehind {
            // A large circle that is mostly outside the card.
            val radius = 128.dp.toPx()
            drawCircle(accent.copy(alpha = 0.1f), radius, Offset(size.width + 64.dp.toPx() - radius, radius - 96.dp.toPx()))
        },
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val look = if (isFuture) PLANNED else Look(Lucide.PiggyBank, Hue.Green)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(look.icon, null, Modifier.size(18.dp), tint = look.hue.color)
                Text(t(if (isFuture) "cashflow.plannedIn" else "cashflow.result", "year" to year), Modifier.semantics { heading() }, style = Sb.type.label, color = BAND_NOTE)
            }
            Amount(if (isFuture) stats.totalPlanned else stats.netProfit12m, style = Sb.type.figure, color = FinColors.strong)
            Hint(if (isFuture) plannedNote else t("Omzet minus uitgaven"), color = BAND_NOTE)
        }
        if (cells.isNotEmpty()) StatGrid(cells, Modifier.padding(top = 4.dp), Color.Transparent) else Gap(16.dp)
    }
}

/** The drafts of a year to come, in the order in which they go out. */
@Composable
private fun Planned(invoices: List<InvoiceRow>, year: Int, modifier: Modifier) {
    val navigate = LocalNavigate.current
    val open = rememberOpenInvoice()
    val planned = remember(invoices, year) { plannedIn(invoices, year) }
    if (planned.isNotEmpty()) Titled(t("cashflow.plannedIn", "year" to year), modifier) {
        Group {
            planned.take(8).forEachIndexed { index, row -> InvoiceItem(row, Modifier.rowComesIn(index)) { open(row) } }
            if (planned.size > 8) LinkRow(t("cashflow.showAllPlanned"), detail = planned.size.toString()) { navigate("/cashflow/invoices?status=draft&year=$year") }
        }
    }
}
