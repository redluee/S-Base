package nl.sbase.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.tap

private class Shown(val activity: Activity, val isSearch: Boolean, val missingMethods: Boolean)

/** All transactions of a period, or a search through everything. */
@Composable
internal fun ActivityTab(scene: Scene, padding: PaddingValues) {
    val book = scene.book ?: return
    var period by rememberSaveable(stateSaver = Period.Saver) { mutableStateOf(Period.initial(scene.today)) }
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    var sort by rememberSaveable { mutableStateOf(Sort.Newest) }
    var grouping by rememberSaveable { mutableStateOf(Grouping.Day) }
    var search by rememberSaveable(stateSaver = searchSaver) { mutableStateOf<Search?>(null) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val list = rememberLazyListState()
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

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), list, padding) {
            item("controls") {
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (search == null) {
                        PeriodPicker(period, { period = it }, scene.today, scene.earliest, period.label(scene.earliest))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { KindPills(kind) { kind = it } }
                            ViewButton(sort, grouping, { sort = it }, { grouping = it })
                            RoundButton(Lucide.Search, t("finance.search.open"), { search = Search() })
                        }
                    } else {
                        SearchPanel(search!!, { search = it }, shown?.missingMethods == true) { ViewButton(sort, grouping, { sort = it }, { grouping = it }) }
                        KindPills(kind) { kind = it }
                    }
                    shown?.activity?.let { Stats(it, query != null) }
                }
            }
            val current = shown
            when {
                current == null -> item("loading") { ListSkeleton(6, 64.dp) }
                current.activity.count == 0 -> item("none") {
                    Hint(t(if (current.isSearch || kind != null) "finance.activityScreen.noMatch" else "finance.transactions.empty"))
                }
                else -> items(
                    current.activity.items,
                    key = { if (it is ActivityItem.Row) it.entry.id else "h" + (it as ActivityItem.Header).key },
                    contentType = { it is ActivityItem.Row },
                ) { item ->
                    when (item) {
                        is ActivityItem.Header -> GroupHeader(item, grouping, scene)
                        is ActivityItem.Row -> ActivityRow(
                            item, metaOf(item.entry, grouping, scene), scene, open == item.entry.id,
                            onToggle = { open = if (open == item.entry.id) null else item.entry.id },
                            onSameParty = {
                                open = null
                                search = Search(name = item.entry.name.trim())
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

@Composable
private fun Stats(activity: Activity, isSearch: Boolean) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val style = Sb.type.number.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
        @Composable
        fun stat(label: String, text: String, weight: Float, accent: Boolean = false) = Column(
            Modifier.weight(weight).clip(Fin.group).background(Sb.colors.surface).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            FittedText(label, Sb.type.small, Sb.colors.muted)
            Figure(text, style, Modifier.fillMaxWidth(), if (accent) Sb.colors.accent else Fin.strong)
        }
        stat(t("finance.activityScreen.count"), Money.count(activity.count), 0.7f)
        stat(t("finance.activityScreen.in"), Money.signed(activity.incomeCents), 1f, accent = activity.incomeCents > 0)
        stat(t("finance.activityScreen.out"), Money.outgoing(activity.spendingCents), 1f)
    }
}

@Composable
private fun GroupHeader(item: ActivityItem.Header, grouping: Grouping, scene: Scene) {
    val title = when (grouping) {
        Grouping.Day -> Days.label(item.key)
        Grouping.Source -> item.first.name.trim().ifEmpty { t("finance.transactions.unnamed") }
        Grouping.Account -> scene.nameOf(item.first.accountId)
        else -> t("finance.activityScreen.kind.${item.key}")
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            if (grouping == Grouping.Day) title else "$title · ${t(if (item.count == 1) "finance.activityScreen.items.one" else "finance.activityScreen.items.other", "count" to Money.count(item.count))}",
            Modifier.weight(1f), style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val onlyMoved = item.netCents == 0L && item.movedCents > 0
        Text(
            if (onlyMoved) t("finance.activityScreen.moved", "amount" to Money.plain(item.movedCents)) else Money.signed(item.netCents),
            style = Sb.type.label.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = if (!onlyMoved && item.netCents > 0) Sb.colors.accent else Fin.soft,
        )
    }
}

@Composable
private fun Amount(row: Transaction) = Text(
    if (row.internalTransfer) Money.plain(row.amountCents) else Money.signed(row.amountCents), style = amountStyle,
    color = if (row.kind == Kind.In) Sb.colors.accent else Sb.colors.text, maxLines = 1,
)

private fun metaOf(row: Transaction, grouping: Grouping, scene: Scene): String {
    val account = scene.nameOf(row.accountId)
    return when {
        row.internalTransfer && row.counterpartyAccountId != null -> {
            val other = scene.nameOf(row.counterpartyAccountId)
            val route = if (row.amountCents < 0) "$account → $other" else "$other → $account"
            if (grouping == Grouping.Day) route else "${Days.full(row.date)} · $route"
        }
        grouping == Grouping.Day -> account
        grouping == Grouping.Account -> Days.full(row.date)
        else -> "${Days.full(row.date)} · $account"
    }
}

@Composable
private fun ActivityRow(item: ActivityItem.Row, meta: String, scene: Scene, open: Boolean, onToggle: () -> Unit, onSameParty: () -> Unit) {
    val row = item.entry
    val kind = row.kind
    Column(
        Modifier.padding(bottom = if (item.isLast) 0.dp else 2.dp).fillMaxWidth()
            .tap(shape = groupShape(item.isFirst, item.isLast), onTap = onToggle).background(Sb.colors.surface).animateContentSize()
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(Modifier.heightIn(min = 38.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    row.name.trim().ifEmpty { t("finance.transactions.unnamed") }, style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = if (open) 4 else 1, overflow = TextOverflow.Ellipsis,
                )
                Text(meta, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hasLargeText) Amount(row)
            }
            if (!hasLargeText) Amount(row)
        }
        if (open) SelectionContainer {
            Column(Modifier.padding(start = 30.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    listOfNotNull(Days.label(row.date), scene.nameOf(row.accountId), row.method?.let { t("finance.method.$it") }).joinToString(" · "),
                    style = Sb.type.small, color = Sb.colors.muted,
                )
                if (row.description.isNotBlank()) Text(row.description.trim(), style = Sb.type.small, color = Sb.colors.subtle)
                if (row.name.isNotBlank()) SbButton(t("finance.search.sameParty"), onSameParty, icon = Lucide.Search, compact = true, kind = ButtonKind.Outline)
            }
        }
    }
}
