package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import kotlin.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.tap

private class Shown(val activity: Activity, val isSearch: Boolean, val missingMethods: Boolean)

/** All transactions of a period, or a search through everything. */
@Composable
internal fun ActivityTab(scene: Scene, padding: PaddingValues) {
    val book = scene.book ?: return
    val shared = scene.shared
    val period = shared.period
    val search = shared.search
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    var sort by rememberSaveable { mutableStateOf(Sort.Newest) }
    var grouping by rememberSaveable { mutableStateOf(Grouping.Day) }
    var open by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val list = remember { LazyListState() }
    val scope = rememberCoroutineScope()
    val query = search?.takeIf { it.isActive }

    val shown by produceState<Shown?>(null, book, period, kind, sort, grouping, query, scene.earliest) {
        // Typing waits a moment, so that not every letter looks through everything.
        if (query != null && value?.isSearch == true) delay(120)
        value = withContext(Dispatchers.Default) {
            val rows = if (query != null) query.matching(book) else book.between(period.start(scene.earliest), period.end(scene.today))
            Shown(buildActivity(rows, kind, sort, grouping), query != null, book.rows.any { it.method == null })
        }
    }
    LaunchedEffect(period, kind, sort, grouping, query) { list.scrollToItem(0) }
    val away by remember { derivedStateOf { list.firstVisibleItemIndex > 12 } }

    // The rows come in once they are there, and again when other ones take their place.
    val stagger = rememberStagger(period, kind, sort, grouping, query != null, shown == null)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), list, padding) {
            item("controls") {
                Column(Modifier.padding(bottom = if (grouping == Grouping.None) 20.dp else 2.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    val chooser = @Composable { PeriodPicker(period, { shared.period = it }, scene.today, scene.earliest, period.label(scene.earliest)) }
                    val kinds = @Composable { KindPills(kind) { kind = it } }
                    val view = @Composable { ViewChoices(sort, grouping, { sort = it }, { grouping = it }) }
                    if (search != null) {
                        val chosen = if (kind == null) "" else t("finance.activityScreen.type.${kind!!.key}")
                        SearchPanel(search, { shared.search = it }, shown?.missingMethods == true, chosen, kinds, view)
                        if (query == null) chooser()
                        Text(shown?.activity?.let(::summaryOf) ?: Money.NONE, Modifier.padding(horizontal = 4.dp), style = Say.meta.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = Sb.colors.muted)
                    } else {
                        chooser()
                        Stats(shown?.activity)
                        kinds()
                        view()
                    }
                }
            }
            val current = shown
            when {
                current == null -> item("loading") {
                    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Skeleton(Modifier.size(160.dp, 16.dp), 8.dp)
                        RowsSkeleton(6, 68.dp)
                    }
                }
                current.activity.count == 0 -> item("none") {
                    EmptyNote(t(if (current.isSearch || kind != null) "finance.activityScreen.noMatch" else "finance.transactions.empty"))
                }
                else -> itemsIndexed(
                    current.activity.items,
                    key = { _, it -> if (it is ActivityItem.Row) it.entry.id else "h" + (it as ActivityItem.Header).key },
                    contentType = { _, it -> it is ActivityItem.Row },
                ) { index, item ->
                    when (item) {
                        is ActivityItem.Header -> GroupHeader(item, grouping, scene, Modifier.staggered(stagger, index))
                        is ActivityItem.Row -> ActivityRow(
                            item, metaOf(item.entry, grouping, scene, query == null && period.mode == PeriodMode.Month), scene, item.entry.id in open, Modifier.staggered(stagger, index),
                            onToggle = { open = if (item.entry.id in open) open - item.entry.id else open + item.entry.id },
                            onSameParty = {
                                open = emptyList()
                                shared.search = Search(name = item.entry.name.trim())
                            },
                        )
                    }
                }
            }
        }
        AnimatedVisibility(away, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = padding.calculateBottomPadding()), enter = fadeIn(), exit = fadeOut()) {
            RoundButton(Lucide.ArrowUp, t("finance.activity.top"), { scope.launch { list.animateScrollToItem(0) } }, fill = Sb.colors.raised)
        }
    }
}

@Composable
private fun KindPills(kind: Kind?, onKind: (Kind?) -> Unit) = Pills(
    listOf(
        null to t("finance.activityScreen.type.all"), Kind.In to t("finance.activityScreen.type.in"),
        Kind.Out to t("finance.activityScreen.type.out"), Kind.Transfer to t("finance.activityScreen.type.transfer"),
    ),
    kind, onKind,
)

private fun summaryOf(activity: Activity) = t(
    "finance.search.summary", "count" to Money.count(activity.count), "income" to Money.signed(activity.incomeCents), "spending" to Money.outgoing(activity.spendingCents),
)

@Composable
private fun Stats(activity: Activity?) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (income in listOf(true, false)) Column(
            Modifier.weight(1f).clip(Fin.group).background(Sb.colors.surface).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Eyebrow(t(if (income) "finance.activityScreen.in" else "finance.activityScreen.out"), small = true)
            val text = activity?.let { if (income) Money.signed(it.incomeCents) else Money.outgoing(it.spendingCents) } ?: Money.NONE
            Figure(text, Num.stat, Modifier.fillMaxWidth(), if (income) Sb.colors.accent else FinColors.strong)
        }
    }
    Row(Modifier.fillMaxWidth().clip(Fin.group).background(Sb.colors.surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(t("finance.activityScreen.count"), Modifier.weight(1f), small = true)
        Figure(activity?.let { Money.count(it.count) } ?: Money.NONE, Num.stat)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupHeader(item: ActivityItem.Header, grouping: Grouping, scene: Scene, modifier: Modifier) {
    val title = when (grouping) {
        Grouping.Day -> Days.label(item.key)
        Grouping.Source -> item.first.name.trim().ifEmpty { t("finance.transactions.unnamed") }
        Grouping.Account -> scene.nameOf(item.first.accountId)
        else -> t("finance.activityScreen.kind.${item.key}")
    }
    FlowRow(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title.uppercase(), Modifier.padding(end = 12.dp), style = Say.meta.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.06.em), color = Sb.colors.subtle)
        val total = if (item.netCents == 0L && item.movedCents > 0) t("finance.activityScreen.moved", "amount" to Money.plain(item.movedCents)) else Money.signed(item.netCents)
        val items = t(if (item.count == 1) "finance.activityScreen.items.one" else "finance.activityScreen.items.other", "count" to Money.count(item.count))
        Text("$items · $total", style = Say.meta.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = Sb.colors.muted)
    }
}

@Composable
private fun Amount(row: Transaction) = Text(
    if (row.internalTransfer) Money.plain(row.amountCents) else Money.signed(row.amountCents), style = amountStyle,
    color = if (row.kind == Kind.In) Sb.colors.accent else Sb.colors.text, maxLines = 1,
)

private fun metaOf(row: Transaction, grouping: Grouping, scene: Scene, short: Boolean): String {
    val account = scene.nameOf(row.accountId)
    val meta = when {
        !row.internalTransfer -> account
        row.counterpartyAccountId == null -> "$account · ${t("finance.transactions.transfer")}"
        else -> {
            val other = scene.nameOf(row.counterpartyAccountId)
            if (row.amountCents < 0) "$account → $other" else "$other → $account"
        }
    }
    if (grouping == Grouping.Day) return meta
    return "$meta · ${if (short) Days.parse(row.date)?.let(Days::dayMonth) else Days.full(row.date)}"
}

@Composable
private fun ActivityRow(item: ActivityItem.Row, meta: String, scene: Scene, open: Boolean, modifier: Modifier, onToggle: () -> Unit, onSameParty: () -> Unit) {
    val row = item.entry
    val kind = row.kind
    Column(
        modifier.padding(bottom = if (item.isLast) 0.dp else 2.dp).fillMaxWidth()
            .tap(shape = groupShape(item.isFirst, item.isLast), scale = 1f, onTap = onToggle).background(Sb.colors.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(
                when (kind) {
                    Kind.In -> Shapes.circle
                    Kind.Out -> Shapes.square
                    Kind.Transfer -> Shapes.diamond
                },
                when (kind) {
                    Kind.In -> Sb.colors.accent
                    Kind.Out -> Fin.out
                    Kind.Transfer -> Fin.transfer
                },
                Modifier.size(16.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.name.trim().ifEmpty { t("finance.transactions.unnamed") }, style = Say.name,
                    maxLines = if (open) 4 else 1, overflow = TextOverflow.Ellipsis,
                )
                Text(meta, style = Say.meta, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hasLargeText) Amount(row)
            }
            if (!hasLargeText) Amount(row)
        }
        if (open) SelectionContainer {
            Column(Modifier.padding(start = 30.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    listOfNotNull(Days.label(row.date), scene.nameOf(row.accountId), row.method?.let { t("finance.method.$it") }).joinToString(" · "),
                    style = Sb.type.small, color = Sb.colors.muted,
                )
                if (row.description.isNotBlank()) Text(row.description.trim(), style = Sb.type.small, color = Sb.colors.subtle)
                if (row.name.isNotBlank()) SbButton(t("finance.search.sameParty"), onSameParty, Modifier.padding(top = 6.dp), icon = Lucide.Search, compact = true)
            }
        }
    }
}
