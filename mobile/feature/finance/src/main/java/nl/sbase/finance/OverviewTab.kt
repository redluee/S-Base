package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.Unit
import kotlinx.coroutines.isActive
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

@Composable
internal fun OverviewTab(scene: Scene, padding: PaddingValues) {
    val book = scene.book ?: return
    val period = scene.shared.period
    val made by scene.rememberReport(period)
    val report = made ?: return FinanceSkeleton(Modifier.padding(padding))
    var breakdown by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val label = period.label(book.history.start)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(remember { ScrollState(0) }).padding(padding),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            val budget = if (period.mode == PeriodMode.Month) rememberBudget(scene, book, report) else null
            val balance = @Composable { modifier: Modifier -> Balance(scene, book, report, period, { scene.shared.period = it }, label, budget?.sum, modifier) }
            val flows = @Composable { modifier: Modifier -> Flows(scene, book, report, budget, { breakdown = it }, modifier) }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) {
                balance(Modifier.weight(1.6f))
                flows(Modifier.weight(1f))
            } else {
                balance(Modifier)
                flows(Modifier)
            }
        }
    }
    breakdown?.let { income -> BreakdownSheet(book, report, income, label) { breakdown = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Balance(scene: Scene, book: Book, report: Report, period: Period, onPeriod: (Period) -> Unit, label: String, budget: BudgetSum?, modifier: Modifier) {
    val scrub = remember(report) { Scrub() }
    val values = remember(report) { filled(report.totals) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hero(scene, report, values, scrub, label, budget)
            if (report.missing.isNotEmpty()) {
                NoticeRow(t("finance.overview.incomplete", "accounts" to report.missing.joinToString { scene.nameOf(it) }), strong = true)
            }
            scene.ledger.error?.takeIf { !it.isOffline && !scene.ledger.busy }?.let {
                NoticeRow(t("finance.ledger.stale", "error" to it.userMessage()), strong = true)
            }
        }
        PeriodPicker(period, onPeriod, scene.today, scene.earliest, label)
        if (values != null) {
            val (start, end) = edgeLabels(period.mode, report.start, report.end, scene.today)
            BalanceChart(values, report.start, start, end, scrub = scrub, rowsOn = { book.between(it, it) })
        }
        when (remember(report, scene.data) { historyNotice(report, scene.data) }) {
            HistoryNotice.None -> NoticeRow(t("finance.overview.noHistory"))
            HistoryNotice.Insufficient -> NoticeRow(t("finance.overview.insufficientHistory"))
            null -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(scene: Scene, report: Report, values: List<Long>?, scrub: Scrub, label: String, budget: BudgetSum?) {
    val isScrubbing = scrub.isActive && values != null
    val index = scrub.index.coerceIn(0, report.days - 1)
    val total = report.closing ?: values?.last()
    val shown = rememberTween(total ?: 0)
    val net = rememberTween(report.netCents ?: 0)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Eyebrow(
                when {
                    isScrubbing -> t("finance.overview.balanceOn", "date" to Days.label(report.dateAt(index)))
                    report.end >= scene.today -> t("finance.shell.totalBalance")
                    else -> t("finance.overview.balanceOn", "date" to Days.full(report.end))
                },
            )
            val latest = report.latest
            if (latest != null && !isScrubbing) Text(t("finance.overview.latestData", "date" to Days.full(latest)), style = Say.meta, color = Sb.colors.muted)
        }
        when {
            isScrubbing -> Figure(Money.exact(values!![index]), Num.hero, Modifier.fillMaxWidth())
            total == null -> Figure(Money.NONE, Num.hero, Modifier.fillMaxWidth())
            else -> CountingFigure(shown, Num.hero, Modifier.fillMaxWidth())
        }
        if (budget != null) Column(Modifier.arrive(Entrance(520, Motion.FinOut)).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val isOver = budget.left < 0
            Eyebrow(t(if (isOver) "finance.overview.budgetOver" else "finance.overview.budgetLeft"), small = true)
            CountingFigure(rememberTween(budget.left), Num.amount.copy(lineHeight = 1.em), color = if (isOver) FinColors.dangerText else Sb.colors.accent)
        }
        val change = if (isScrubbing) dayChange(report, index) else report.netCents
        if (change != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Glyph(Shapes.triangle, if (change >= 0) Sb.colors.accent else Sb.colors.muted, Modifier.size(12.dp).graphicsLayer { scaleY = if (change >= 0) 1f else -1f })
            Text(Money.signed(if (isScrubbing) change else net.value), style = Say.name.copy(fontFeatureSettings = "tnum"))
            Text(if (isScrubbing) t("finance.overview.thatDay") else label, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)
        }
    }
}

@Composable
private fun Flows(scene: Scene, book: Book, report: Report, budget: MonthSpent?, onOpen: (Boolean) -> Unit, modifier: Modifier) {
    val activity = report.activity
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowCard(t("finance.overview.incoming"), activity.incomeCents.takeIf { activity.count > 0 }, { Money.signed(it, plusZero = true) }, true, { onOpen(true) }, Modifier.weight(1f))
            FlowCard(t("finance.overview.outgoing"), activity.spendingCents.takeIf { activity.count > 0 }, Money::outgoing, false, { onOpen(false) }, Modifier.weight(1f))
        }
        val counted = activity.count - activity.transfers
        NoticeRow(
            if (activity.count == 0) t("finance.overview.noActivity")
            else t(
                if (counted == 1) "finance.overview.scopeOne" else "finance.overview.scope",
                "count" to Money.count(counted), "excluded" to Money.count(activity.transfers),
            ),
        )
        if (budget != null) BudgetCard(budget, report, scene.today)
    }
}

@Composable
private fun FlowCard(label: String, cents: Long?, format: (Long) -> String, income: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    val counted = rememberTween(cents ?: 0)
    BoxWithConstraints(
        modifier.then(
            if (cents == null) Modifier.clip(shape)
            else Modifier.tap(label = t("finance.overview.openBreakdown", "type" to label), shape = shape, onTap = onOpen),
        ).background(Sb.colors.surface),
    ) {
        val hasArrow = cents != null && maxWidth - 32.dp > 160.dp
        if (income) Ghost(Shapes.circle, Sb.colors.accent.copy(alpha = 0.16f), 150.dp, Alignment.BottomStart, (-44).dp, 64.dp)
        else Ghost(Shapes.square, Fin.out.copy(alpha = 0.13f), 128.dp, Alignment.BottomEnd, 40.dp, 56.dp)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(label, Modifier.weight(1f), FinColors.label)
                if (hasArrow) Box(Modifier.size(32.dp).background(Sb.colors.raised, CircleShape), contentAlignment = Alignment.Center) {
                    LineIcon(Lines.ARROW, Sb.colors.muted, Modifier.size(16.dp))
                }
            }
            if (cents == null) Text(t("finance.overview.unknown"), style = Num.amount.copy(fontFamily = Sb.type.text.fontFamily, fontWeight = FontWeight.SemiBold), color = Sb.colors.muted)
            else CountingFigure(counted, Num.amount.copy(letterSpacing = (-0.03).em), Modifier.fillMaxWidth(), format = format)
        }
    }
}
