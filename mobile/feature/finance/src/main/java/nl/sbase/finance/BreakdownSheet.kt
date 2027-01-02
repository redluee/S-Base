package nl.sbase.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.enter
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
    val title = t(if (income) "finance.overview.incoming" else "finance.overview.outgoing")
    val caption = t(if (income) "finance.overview.incomingCaption" else "finance.overview.outgoingCaption", "period" to period)
    val color = if (income) FinColors.income else Fin.out
    SbSheet(
        onClose, title = title, caption = caption, scrolls = false,
        icon = { Glyph(if (income) Shapes.circle else Shapes.square, color, Modifier.size(28.dp)) },
    ) {
        val (breakdown, all) = items ?: return@SbSheet BreakdownSkeleton()
        val shown = remember(all, query) { filterBreakdown(all, query) }
        val stagger = rememberStagger()
        LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item("total") {
                Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Figure(Money.plain(breakdown.totalCents), Num.total, Modifier.fillMaxWidth())
                    val range = Days.range(report.start, report.end)
                    val summary = t("finance.overview.breakdownSummary", "count" to Money.count(breakdown.transactionCount), "groups" to Money.count(all.size))
                    Text(if (all.isEmpty()) range else "$range · $summary", style = Say.meta, color = Sb.colors.muted)
                }
            }
            if (all.size > BREAKDOWN_SEARCH_MIN) item("search") {
                SearchBox(query, { query = it }, t("finance.overview.breakdownSearch"), Modifier.padding(bottom = 4.dp))
            }
            if (shown.isEmpty()) item("none") {
                EmptyNote(t(if (all.isNotEmpty()) "finance.overview.breakdownNoMatch" else if (income) "finance.breakdown.incomeEmpty" else "finance.breakdown.spendingEmpty"))
            }
            itemsIndexed(shown, { _, item -> item.key }) { index, item -> BreakdownRow(item, color, index, stagger) }
        }
    }
}

@Composable
private fun BreakdownSkeleton() = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
    Skeleton(Modifier.size(192.dp, 52.dp), 16.dp)
    repeat(4) { Skeleton(Modifier.fillMaxWidth().height(36.dp), 16.dp) }
}

private val RowIn = Entrance(560, Motion.Slide, y = 18.dp, fadeMillis = 360, fadeEasing = Motion.Slide)

@Composable
private fun BreakdownRow(item: BreakdownItem, color: Color, index: Int, stagger: Stagger) {
    val plays = remember { stagger.isFresh } && !Sb.reducedMotion
    val wait = 140 + index.coerceAtMost(14) * 45
    val grown = remember { Animatable(if (plays) 0f else 1f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(760, wait, Motion.Bounce)) }
    Column((if (plays) Modifier.enter(RowIn, wait) else Modifier).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(item.rank, Modifier.width(24.dp).alignByBaseline(), style = Sb.type.number.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Sb.colors.muted)
            Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name.ifEmpty { t("finance.breakdown.unnamed") }, style = Say.name.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row {
                    val times = t("finance.overview.breakdownPayments", "count" to Money.count(item.count))
                    val style = Say.meta.copy(fontFeatureSettings = "tnum")
                    if (item.iban.isNotEmpty()) Text(item.iban, Modifier.weight(1f, fill = false), style = style, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (item.iban.isNotEmpty()) " · $times" else times, style = style, color = Sb.colors.muted, maxLines = 1)
                }
            }
            Column(Modifier.alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                Text(Money.plain(item.totalCents), style = amountStyle.copy(fontSize = 17.sp), maxLines = 1)
                Text(item.share, style = Say.meta, color = Sb.colors.muted)
            }
        }
        val track = Sb.colors.raised
        Canvas(Modifier.padding(start = 36.dp).fillMaxWidth().height(8.dp).clip(CircleShape)) {
            drawRect(track)
            drawRoundRect(color, size = Size(size.width * item.width * grown.value.coerceAtLeast(0f), size.height), cornerRadius = CornerRadius(size.height / 2))
        }
    }
}
