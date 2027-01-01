package nl.sbase.finance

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Lucide
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

@Composable
internal fun OverviewTab(scene: Scene, padding: PaddingValues) {
    val book = scene.book ?: return
    var period by rememberSaveable(stateSaver = Period.Saver) { mutableStateOf(Period.initial(scene.today)) }
    val made by scene.rememberReport(period)
    val report = made ?: return ListSkeleton(5, 88.dp)
    var breakdown by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val label = period.label(book.history.start)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val balance = @Composable { modifier: Modifier -> Balance(scene, book, report, period, { period = it }, label, modifier) }
            val flows = @Composable { modifier: Modifier -> Flows(scene, book, report, period, { breakdown = it }, modifier) }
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
private fun Balance(scene: Scene, book: Book, report: Report, period: Period, onPeriod: (Period) -> Unit, label: String, modifier: Modifier) {
    val scrub = remember(report) { Scrub() }
    val values = remember(report) { filled(report.totals) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hero(report, values, scrub, label, period)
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
private fun Hero(report: Report, values: List<Long>?, scrub: Scrub, label: String, period: Period) {
    val isScrubbing = scrub.isActive && values != null
    val index = scrub.index.coerceIn(0, report.days - 1)
    val isNow = report.end >= nl.sbase.core.ui.Dates.today()
    val style = Sb.type.number.copy(fontSize = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Eyebrow(
                when {
                    isScrubbing -> t("finance.overview.balanceOn", "date" to Days.label(report.dateAt(index)))
                    isNow -> t("finance.shell.totalBalance")
                    else -> t("finance.overview.balanceOn", "date" to Days.full(report.end))
                },
            )
            val latest = report.latest
            if (latest != null && !isScrubbing) {
                Text(t("finance.overview.latestData", "date" to Days.full(latest)), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        val total = report.closing ?: values?.last()
        when {
            isScrubbing -> Figure(Money.exact(values!![index]), style, Modifier.fillMaxWidth())
            total == null -> Figure(Money.NONE, style, Modifier.fillMaxWidth())
            else -> CountingFigure(total, style, Modifier.fillMaxWidth())
        }
        val change = if (isScrubbing) dayChange(report, index) else report.netCents
        Row(Modifier.heightIn(min = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (change != null) {
                Glyph(Shapes.triangle, if (change >= 0) Sb.colors.accent else Sb.colors.muted, Modifier.size(12.dp).rotate(if (change >= 0) 0f else 180f))
                Text(Money.signed(change), style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
            }
            if (change != null) Text(if (isScrubbing) t("finance.overview.thatDay") else label, style = Sb.type.label.copy(fontSize = 15.sp), color = Sb.colors.muted)
        }
    }
}

@Composable
private fun Flows(scene: Scene, book: Book, report: Report, period: Period, onOpen: (Boolean) -> Unit, modifier: Modifier) {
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
        if (period.mode == PeriodMode.Month) BudgetCard(scene, book, report)
    }
}

@Composable
private fun FlowCard(label: String, cents: Long?, format: (Long) -> String, income: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Box(
        modifier.then(
            if (cents == null) Modifier.clip(shape)
            else Modifier.tap(label = t("finance.overview.openBreakdown", "type" to label), shape = shape, onTap = onOpen),
        ).background(Sb.colors.surface),
    ) {
        if (income) Ghost(Shapes.circle, Sb.colors.accent.copy(alpha = 0.16f), 150.dp, Alignment.BottomStart, (-44).dp, 64.dp)
        else Ghost(Shapes.square, Fin.out.copy(alpha = 0.13f), 128.dp, Alignment.BottomEnd, 40.dp, 56.dp)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(label, Modifier.weight(1f), Fin.label)
                if (cents != null) Box(Modifier.size(32.dp).background(Sb.colors.raised, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Lucide.ArrowRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                }
            }
            val style = Sb.type.number.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            if (cents == null) Text(t("finance.overview.unknown"), style = Sb.type.label.copy(fontSize = 20.sp), color = Sb.colors.muted)
            else CountingFigure(cents, style, Modifier.fillMaxWidth(), format = format)
        }
    }
}
