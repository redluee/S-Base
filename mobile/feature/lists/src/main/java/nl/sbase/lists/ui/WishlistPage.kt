package nl.sbase.lists.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.ListGroup
import nl.sbase.lists.ListItem
import nl.sbase.lists.PriceRange
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.Verdict
import nl.sbase.lists.WishFilter
import nl.sbase.lists.WishTotal
import nl.sbase.lists.domainOf
import nl.sbase.lists.doneFirstNewest
import nl.sbase.lists.fold
import nl.sbase.lists.formatPrice
import nl.sbase.lists.formatRange
import nl.sbase.lists.shownTitle
import nl.sbase.lists.wishPrice
import nl.sbase.lists.wishTotal

/** Rows that unfold together; what comes after them just appears, so a long history stays light. */
private const val UNFOLDS = 24

@Composable
internal fun WishlistPage(list: SList) {
    val here = LocalHere.current
    val items = here.index.itemsOf(list.id)
    val groups = here.index.groupsOf(list.id)
    var chosen by rememberSaveable { mutableStateOf(WishFilter.ALL) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val filter = WishFilter.effective(chosen, groups)
    val shown = remember(items, filter) { items.filter { WishFilter.matches(it, filter) } }
    val open = remember(shown) { shown.filter { !it.isDone } }
    val done = remember(shown) { doneFirstNewest(shown) }
    val total = remember(open) { wishTotal(open) }
    val person = filter.takeIf { it != WishFilter.ALL && it != WishFilter.NONE }
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(open) { open.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(open) { open.associateBy { it.id } }, open)
    val nameOf = { item: ListItem -> if (filter == WishFilter.ALL) here.index.group(item.groupId)?.name else null }
    ListFrame(list, AddRequest(list.id, person), scroll) {
        item("total", "total") { Total(total, open.size) }
        item("people", "people") { People(items, groups, filter, { chosen = it }) { here.ui.groups = list.id } }
        if (shown.isEmpty()) item("empty", CardPart("open", "empty", isFirst = true, isLast = true)) {
            Text(
                t(if (items.isEmpty()) "lists.view.empty" else "lists.wishlist.emptyFilter"),
                Modifier.fillMaxWidth().padding(24.dp), style = Sb.type.text.copy(textAlign = TextAlign.Center), color = Sb.colors.muted,
            )
        }
        itemsIndexed(rows, { _, item -> item.id }, { index, _ -> CardPart("open", "wish", index == 0, index == rows.lastIndex) }) { index, item ->
            DragRow(drag, item.id) { lifted ->
                WishRow(item, list, CardPart("open", "wish", index == 0, index == rows.lastIndex), nameOf(item), drag.handle(this, item.id), lifted)
            }
        }
        if (done.isNotEmpty()) {
            gap("done", 24.dp)
            item("doneHeader", "fold") { FoldHeader(t("lists.wishlist.done"), showDone, { showDone = !showDone }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), done.size) }
            gap("doneTop", 4.dp)
            val first = done.take(UNFOLDS)
            val rest = done.drop(UNFOLDS)
            item("done", CardPart("done", "unfold", isFirst = true, isLast = rest.isEmpty() || !showDone)) {
                val calm = Sb.reducedMotion
                AnimatedVisibility(
                    showDone,
                    enter = if (calm) EnterTransition.None else expandVertically(tween(300, easing = Motion.EaseOut), Alignment.Top) + fadeIn(tween(300, easing = Motion.EaseOut)),
                    exit = if (calm) ExitTransition.None else shrinkVertically(tween(300, easing = Motion.EaseOut), Alignment.Top) + fadeOut(tween(300, easing = Motion.EaseOut)),
                ) {
                    Column {
                        first.forEachIndexed { index, item ->
                            key(item.id) { WishRow(item, list, CardPart("done", "wish", index == 0, index == done.lastIndex), nameOf(item), Modifier) }
                        }
                    }
                }
            }
            if (showDone) itemsIndexed(rest, { _, item -> "done:${item.id}" }, { index, _ -> CardPart("done", "wish", isFirst = false, isLast = index == rest.lastIndex) }) { index, item ->
                WishRow(item, list, CardPart("done", "wish", isFirst = false, isLast = index == rest.lastIndex), nameOf(item), Modifier)
            }
        }
    }
}

@Composable
private fun People(items: List<ListItem>, groups: List<ListGroup>, filter: String, onFilter: (String) -> Unit, onManage: () -> Unit) {
    val count = { value: String -> items.count { !it.isDone && WishFilter.matches(it, value) } }
    Box(Modifier.padding(top = 10.dp, bottom = 10.dp)) {
        ChipLine(t("lists.wishlist.people"), gap = 8.dp) {
            Chip(t("lists.wishlist.all"), filter == WishFilter.ALL, { onFilter(WishFilter.ALL) }, count = count(WishFilter.ALL))
            for (group in groups) Chip(group.name, filter == group.id, { onFilter(group.id) }, count = count(group.id))
            val nobody = count(WishFilter.NONE)
            if (groups.isNotEmpty() && (nobody > 0 || filter == WishFilter.NONE)) Chip(t("lists.wishlist.nobody"), filter == WishFilter.NONE, { onFilter(WishFilter.NONE) }, count = nobody)
            Row(
                Modifier.tap(onTap = onManage).heightIn(min = 44.dp).padding(horizontal = 10.dp).then(
                    if (groups.isEmpty()) Modifier else Modifier.semantics { contentDescription = t("lists.wishlist.managePeople") },
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Users, null, Modifier.size(14.dp), tint = Sb.colors.muted)
                if (groups.isEmpty()) Text(t("lists.wishlist.addPerson"), style = Sb.type.label, color = Sb.colors.muted)
            }
        }
    }
}

private fun euros(cents: Long) = formatPrice((cents / 100.0).roundToLong() * 100).removePrefix("€").trim()

/** `text-3xl font-semibold` with the sign of the euro smaller and quiet in front of it. */
@Composable
private fun Total(total: WishTotal, count: Int) {
    val number = Sb.type.title.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val quiet = Sb.type.text.copy(fontSize = 20.sp, lineHeight = 28.sp)
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp)) {
        Text(t("lists.wishlist.total"), style = Sb.type.small, color = Sb.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val amounts = listOf(euros(total.min), euros(total.max)).distinct()
            amounts.forEachIndexed { index, amount ->
                if (index > 0) Text("–", Modifier.alignByBaseline(), style = quiet, color = Sb.colors.muted)
                Text("€", Modifier.alignByBaseline(), style = quiet, color = Sb.colors.muted)
                RollingNumber(amount, Modifier.alignByBaseline().outset(start = 4.dp), number)
            }
        }
        val facts = listOfNotNull(
            t("lists.wishlist.open", "count" to count), if (total.unpriced > 0) t("lists.wishlist.unpriced", "count" to total.unpriced) else null,
        )
        Text(facts.joinToString(" · "), Modifier.padding(top = 4.dp), style = Sb.type.text, color = Sb.colors.muted)
    }
}

@Composable
private fun WishRow(item: ListItem, list: SList, part: CardPart, person: String?, modifier: Modifier, lifted: Boolean = false) {
    val here = LocalHere.current
    val title = item.shownTitle
    val choice = item.options.firstOrNull { it.verdict == Verdict.CHOSEN }
    val price: PriceRange? = wishPrice(item)
    // With large text there is no room for the price next to the title.
    val below = LocalDensity.current.fontScale > 1.25f
    val facts = listOfNotNull(
        if (below) price?.let(::formatRange) else null,
        if (item.id in here.busy) t("lists.app.reading") else domainOf(item.url), person,
        when {
            choice != null -> t("lists.wishlist.chosenMeta", "title" to choice.shownTitle)
            item.options.isNotEmpty() -> t("lists.wishlist.options", "count" to item.options.size)
            else -> null
        },
    )
    ListRow(
        item.id, title, list.tone, part, { here.ui.item = item.id }, modifier,
        check = RowCheck(item.isDone, leaves = !item.isDone) { if (it) here.actions.setStatus(item.id, Status.DONE) else here.actions.reopen(item.id) },
        onDelete = { here.actions.remove(Entity.ITEMS, item.id) }, line = if (part.isFirst) null else 0.dp, lifted = lifted,
    ) {
        if (item.imageUrl != null) Photo(item.imageUrl, null, Modifier.size(44.dp), 10.dp)
        RowText(title, facts.joinToString(" · "))
        if (price != null && !below) Text(formatRange(price), style = Sb.type.text.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}
