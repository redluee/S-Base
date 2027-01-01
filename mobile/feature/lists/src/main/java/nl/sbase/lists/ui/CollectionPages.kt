package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.authorKey
import nl.sbase.lists.authorsOf
import nl.sbase.lists.domainOf
import nl.sbase.lists.doneFirstNewest
import nl.sbase.lists.nextStage
import nl.sbase.lists.shownPage
import nl.sbase.lists.shownTitle
import sh.calvin.reorderable.ReorderableItem

@Composable
private fun Counter(text: String) = Text(text, Modifier.padding(horizontal = 4.dp, vertical = 4.dp), style = Sb.type.small, color = Sb.colors.muted)

/** Things under headings that can be ticked off. */
@Composable
fun PlainPage(list: SList, onBack: () -> Unit) {
    val here = LocalHere.current
    val items = here.index.itemsOf(list.id)
    val groups = here.index.groupsOf(list.id)
    var showDone by rememberSaveable { mutableStateOf(false) }
    val done = remember(items) { doneFirstNewest(items) }
    val sections = remember(items, groups) { (listOf(null) + groups).map { group -> group to here.index.itemsIn(list.id, group?.id).filter { !it.isDone } } }
    val open = remember(items) { items.filter { !it.isDone }.associateBy { it.id } }
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(sections) { sections.flatMap { (group, rows) -> rows.map { Placed(it.id, group?.id) } } }, crossing = true) { id, section, after, before ->
        here.actions.moveItem(id, section, sectioned = true, after, before)
    }
    ListFrame(list, onBack, state = scroll) {
        item("count") { Counter(t("lists.collection.plain.count", "open" to open.size, "done" to done.size)) }
        if (items.isEmpty() && groups.isEmpty()) item("empty") { EmptyCard(t("lists.collection.plain.empty"), Modifier.padding(top = 8.dp)) }
        for ((group, usual) in sections) {
            val rows = drag.order.rows(group?.id, open, usual)
            if (group == null && rows.isEmpty()) continue
            if (group != null) item("head:${group.id}", "head") {
                Row(Modifier.fillMaxWidth().animateItem().padding(top = 10.dp).heightIn(min = 48.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.name, Modifier.weight(1f).semantics { heading() }, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SbIconButton(Lucide.Plus, t("lists.collection.plain.addTo", "name" to group.name), { here.ui.adding = AddRequest(list.id, group.id) }, tint = Sb.colors.muted, iconSize = 20.dp)
                }
            }
            emptySection(group?.id, drag, rows.isEmpty())
            itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "item" }) { index, item ->
                ReorderableItem(drag.state, item.id) { lifted -> PlainRow(item, list, RowPlace(index, rows.size), drag.handle(this, item.id), lifted) }
            }
        }
        if (done.isNotEmpty()) {
            item("doneHeader", "fold") { FoldHeader(t("lists.status.done"), done.size, showDone, { showDone = !showDone }, Modifier.padding(top = 14.dp).animateItem()) }
            if (showDone) itemsIndexed(done, key = { _, item -> "done:${item.id}" }, contentType = { _, _ -> "item" }) { index, item ->
                PlainRow(item, list, RowPlace(index, done.size), Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun PlainRow(item: ListItem, list: SList, place: RowPlace, modifier: Modifier, lifted: Boolean = false) {
    val here = LocalHere.current
    ListRow(
        item.shownTitle, place, list.tone, { here.ui.item = item.id }, modifier,
        check = RowCheck(item.isDone, leaves = true) {
            if (it) here.actions.setStatus(item.id, Status.DONE, CELEBRATE_MS) else here.actions.reopen(item.id)
        },
        onDelete = { here.actions.remove(Entity.ITEMS, item.id) },
        detail = item.note.trim().lineSequence().first().ifEmpty { domainOf(item.url) }, lifted = lifted,
    )
}

/** From wanting to busy to done, each on its own tab. */
@Composable
fun StagesPage(list: SList, onBack: () -> Unit) {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val all = here.index.itemsOf(list.id)
    var stage by rememberSaveable { mutableStateOf(if (all.any { it.status == Status.BUSY }) Status.BUSY else Status.OPEN) }
    val items = remember(all, stage) { all.filter { it.status == stage } }
    val target = nextStage(stage)
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(items) { items.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(items) { items.associateBy { it.id } }, items)
    ListFrame(list, onBack, AddRequest(list.id, status = stage), scroll) {
        item("stages") {
            Segmented(
                Status.all.map { status -> status to "${t("lists.status.$status")} ${all.count { it.status == status }}" }, stage, { stage = it },
                Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
        }
        if (items.isEmpty()) item("empty:$stage") {
            EmptyCard(t(if (all.isEmpty()) "lists.collection.stages.emptyAll" else "lists.collection.stages.empty.$stage"), Modifier.animateItem())
        }
        itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "item" }) { index, item ->
            ReorderableItem(drag.state, item.id) { lifted ->
                val title = item.shownTitle
                val label = t("lists.collection.stages.moveTo", "title" to title, "stage" to t("lists.status.$target"))
                val icon = if (stage == Status.DONE) Lucide.RotateCcw else Lucide.ArrowRight
                val go = {
                    if (target == Status.DONE) haptics.confirm() else haptics.tick()
                    here.actions.setStatus(item.id, target)
                }
                ListRow(
                    title, RowPlace(index, rows.size), list.tone, { here.ui.item = item.id }, drag.handle(this, item.id),
                    toRight = SwipeAction(icon, list.tone, label, run = go), onDelete = { here.actions.remove(Entity.ITEMS, item.id) },
                    detail = listOfNotNull(item.author, item.shownPage?.let { t("lists.collection.stages.page", "page" to it) }).joinToString(" · "),
                    lifted = lifted, muted = stage == Status.DONE,
                    trailing = { SbIconButton(icon, label, go, tint = Sb.colors.muted, iconSize = 20.dp) },
                )
            }
        }
    }
}

/** Pages to keep: a tap opens the link, the arrow opens the details. */
@Composable
fun LinksPage(list: SList, onBack: () -> Unit) {
    val here = LocalHere.current
    val browse = rememberBrowse()
    val copy = rememberCopy()
    val items = here.index.itemsOf(list.id)
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(items) { items.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(items) { items.associateBy { it.id } }, items)
    ListFrame(list, onBack, state = scroll) {
        if (items.isEmpty()) item("empty") { EmptyCard(t("lists.collection.links.empty"), Modifier.padding(top = 8.dp)) }
        itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "link" }) { index, item ->
            ReorderableItem(drag.state, item.id) { lifted ->
                val title = item.shownTitle
                val url = item.url
                ListRow(
                    title, RowPlace(index, rows.size), list.tone, { if (url != null) browse(url) else here.ui.item = item.id }, drag.handle(this, item.id),
                    onDelete = { here.actions.remove(Entity.ITEMS, item.id) },
                    detail = if (item.id in here.busy) t("lists.app.reading") else domainOf(url) ?: t("lists.collection.links.noLink"), lifted = lifted,
                    trailing = {
                        if (url != null) SbIconButton(Lucide.Copy, t("lists.collection.links.copy", "title" to title), { copy(url) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 18.dp)
                        SbIconButton(Lucide.ChevronRight, t("lists.collection.links.details", "title" to title), { here.ui.item = item.id }, tint = Sb.colors.muted)
                    },
                )
            }
        }
    }
}

/** Quotes as cards. A tap opens the reader, holding one drags it. */
@Composable
fun QuotesPage(list: SList, onBack: () -> Unit) {
    val here = LocalHere.current
    val all = here.index.itemsOf(list.id)
    val authors = remember(all) { authorsOf(all) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val author = chosen?.takeIf { key -> authors.any { it.key == key } }
    val items = remember(all, author) { if (author == null) all else all.filter { authorKey(it.author) == author } }
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(items) { items.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(items) { items.associateBy { it.id } }, items)
    ListFrame(list, onBack, state = scroll) {
        if (all.isNotEmpty()) item("count") { Counter(t("lists.collection.quotes.count", "count" to all.size)) }
        if (authors.size > 1) item("authors") {
            ChipRow(Modifier.padding(bottom = 4.dp), PaddingValues(0.dp)) {
                SbChip("${t("lists.collection.quotes.all")} ${all.size}", author == null, { chosen = null }, color = list.tone)
                for (entry in authors) SbChip("${entry.name} ${entry.count}", author == entry.key, { chosen = entry.key }, color = list.tone)
            }
        }
        if (items.isEmpty()) item("empty") { EmptyCard(t("lists.collection.quotes.empty"), Modifier.padding(top = 8.dp)) }
        itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "quote" }) { _, item ->
            ReorderableItem(drag.state, item.id) { lifted ->
                Box(Modifier.padding(vertical = 5.dp)) {
                    QuoteCard(item, list.tone, lifted, drag.handle(this@ReorderableItem, item.id)) { here.ui.reading = Reading(rows.map { it.id }, item.id) }
                }
            }
        }
    }
}
