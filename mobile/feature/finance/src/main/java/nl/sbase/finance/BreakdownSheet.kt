package nl.sbase.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberDoc

/** Who the money came from or went to, largest first. */
@Composable
internal fun BreakdownSheet(book: Book, report: Report, income: Boolean, period: String, onClose: () -> Unit) {
    val server by rememberDoc(FinanceDocs.breakdown(income, report.start, report.end))
    val counted = report.activity.let { if (income) it.incomeCents else it.spendingCents }
    val items by produceState<Pair<Breakdown, List<BreakdownItem>>?>(null, server.data, book, report) {
        value = withContext(Dispatchers.Default) {
            // An answer from before the last import does not add up with what the page shows.
            val answer = server.data?.takeIf { it.totalCents == counted } ?: localBreakdown(book.between(report.start, report.end), income)
            answer to breakdownItems(answer)
        }
    }
    var query by remember { mutableStateOf("") }
    SbSheet(onClose, title = t(if (income) "finance.overview.incoming" else "finance.overview.outgoing"), scrolls = false) {
        val (breakdown, all) = items ?: return@SbSheet ListSkeleton(5, 64.dp)
        val shown = remember(all, query) { filterBreakdown(all, query) }
        LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t(if (income) "finance.overview.incomingCaption" else "finance.overview.outgoingCaption", "period" to period), style = Sb.type.small, color = Sb.colors.muted)
                    Figure(
                        if (income) Money.signed(breakdown.totalCents, plusZero = true) else Money.outgoing(breakdown.totalCents),
                        Sb.type.number.copy(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp), Modifier.fillMaxWidth(),
                    )
                    Text(
                        t("finance.overview.breakdownSummary", "count" to Money.count(breakdown.transactionCount), "groups" to Money.count(all.size)),
                        style = Sb.type.small, color = Sb.colors.muted,
                    )
                }
            }
            if (all.size > BREAKDOWN_SEARCH_MIN) item { SearchField(query, { query = it }, t("finance.overview.breakdownSearch"), Modifier.padding(bottom = 12.dp)) }
            if (shown.isEmpty()) item {
                Hint(t(if (all.isNotEmpty()) "finance.overview.breakdownNoMatch" else if (income) "finance.breakdown.incomeEmpty" else "finance.breakdown.spendingEmpty"))
            }
            items(shown, { it.key }) { BreakdownRow(it, income, groupShape(it === shown.first(), it === shown.last())) }
        }
    }
}

@Composable
private fun BreakdownRow(item: BreakdownItem, income: Boolean, shape: androidx.compose.ui.graphics.Shape) {
    val color = if (income) Sb.colors.accent else Fin.out
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(item.rank, Modifier.width(24.dp).padding(top = 2.dp), style = Sb.type.small.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = Sb.colors.subtle)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.name.ifEmpty { t("finance.breakdown.unnamed") }, style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(t("finance.overview.breakdownPayments", "count" to Money.count(item.count)), item.iban).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (income) Money.signed(item.totalCents) else Money.outgoing(item.totalCents), style = amountStyle, color = if (income) Sb.colors.accent else Sb.colors.text)
                Text(item.share, style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
            }
        }
        Box(Modifier.padding(start = 36.dp).fillMaxWidth().height(4.dp).background(Sb.colors.raised, CircleShape)) {
            Box(Modifier.fillMaxWidth(item.width).height(4.dp).background(color, CircleShape))
        }
    }
}
