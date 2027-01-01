package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import kotlin.math.roundToLong
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.PriceRange
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.Verdict
import nl.sbase.lists.WishFilter
import nl.sbase.lists.WishTotal
import nl.sbase.lists.domainOf
import nl.sbase.lists.doneFirstNewest
import nl.sbase.lists.formatPrice
import nl.sbase.lists.formatRange
import nl.sbase.lists.shownTitle
import nl.sbase.lists.wishPrice
import nl.sbase.lists.wishTotal
import sh.calvin.reorderable.ReorderableItem

@Composable
fun WishlistPage(list: SList, onBack: () -> Unit) {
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

    ListFrame(list, onBack, AddRequest(list.id, person), scroll) {
        item("total", "total") { Total(total, open.size) }
        item("people", "people") {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ChipRow(Modifier.weight(1f).semantics { contentDescription = t("lists.wishlist.people") }, PaddingValues(0.dp)) {
                    val count = { value: String -> items.count { !it.isDone && WishFilter.matches(it, value) } }
                    SbChip("${t("lists.wishlist.all")} ${count(WishFilter.ALL)}", filter == WishFilter.ALL, { chosen = WishFilter.ALL }, color = list.tone)
                    for (group in groups) SbChip("${group.name} ${count(group.id)}", filter == group.id, { chosen = group.id }, color = list.tone)
                    val nobody = count(WishFilter.NONE)
                    if (groups.isNotEmpty() && (nobody > 0 || filter == WishFilter.NONE)) {
                        SbChip("${t("lists.wishlist.nobody")} $nobody", filter == WishFilter.NONE, { chosen = WishFilter.NONE }, color = list.tone)
                    }
                    if (groups.isEmpty()) SbChip(t("lists.wishlist.addPerson"), false, { here.ui.groups = list.id }, icon = Lucide.Users)
                }
                if (groups.isNotEmpty()) SbIconButton(Lucide.Users, t("lists.wishlist.managePeople"), { here.ui.groups = list.id }, tint = Sb.colors.muted, iconSize = 20.dp)
            }
        }
        if (shown.isEmpty()) item("empty") { EmptyCard(t(if (items.isEmpty()) "lists.view.empty" else "lists.wishlist.emptyFilter"), Modifier.animateItem()) }
        itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "wish" }) { index, item ->
            ReorderableItem(drag.state, item.id) { lifted ->
                WishRow(item, list, RowPlace(index, rows.size), nameOf(item), drag.handle(this, item.id), lifted)
            }
        }
        if (done.isNotEmpty()) {
            item("doneHeader", "fold") { FoldHeader(t("lists.wishlist.done"), done.size, showDone, { showDone = !showDone }, Modifier.padding(top = 14.dp).animateItem()) }
            if (showDone) itemsIndexed(done, key = { _, item -> "done:${item.id}" }, contentType = { _, _ -> "wish" }) { index, item ->
                WishRow(item, list, RowPlace(index, done.size), nameOf(item), Modifier.animateItem())
            }
        }
    }
}

private fun euros(cents: Long) = formatPrice((cents / 100.0).roundToLong() * 100)

@Composable
private fun Total(total: WishTotal, count: Int) {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
        Text(t("lists.wishlist.total"), style = Sb.type.small, color = Sb.colors.muted)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RollingNumber(euros(total.min), style = Sb.type.figure)
            if (euros(total.max) != euros(total.min)) {
                Text("–", style = Sb.type.figure, color = Sb.colors.muted)
                RollingNumber(euros(total.max), style = Sb.type.figure)
            }
        }
        val facts = listOfNotNull(
            t("lists.wishlist.open", "count" to count), if (total.unpriced > 0) t("lists.wishlist.unpriced", "count" to total.unpriced) else null,
        )
        Text(facts.joinToString(" · "), Modifier.padding(top = 4.dp), style = Sb.type.text, color = Sb.colors.muted)
    }
}

@Composable
private fun WishRow(item: ListItem, list: SList, place: RowPlace, person: String?, modifier: Modifier, lifted: Boolean = false) {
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
        title, place, list.tone, { here.ui.item = item.id }, modifier,
        check = RowCheck(item.isDone, leaves = true) {
            if (it) here.actions.setStatus(item.id, Status.DONE, CELEBRATE_MS) else here.actions.reopen(item.id)
        },
        onDelete = { here.actions.remove(Entity.ITEMS, item.id) },
        detail = facts.joinToString(" · "), lifted = lifted,
        leading = if (item.imageUrl == null) null else ({
            SbImage(item.imageUrl, null, Modifier.padding(end = 12.dp).size(46.dp).clip(RoundedCornerShape(10.dp)).background(Sb.colors.raised))
        }),
        trailing = {
            Box(Modifier.padding(start = 10.dp, end = 12.dp)) {
                if (price != null && !below) Text(formatRange(price), style = Sb.type.text, color = if (item.isDone) Sb.colors.muted else Sb.colors.text, maxLines = 1)
            }
        },
    )
}
