package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.domainOf
import nl.sbase.lists.doneFirstNewest
import nl.sbase.lists.fold
import nl.sbase.lists.nextStage
import nl.sbase.lists.shownPage
import nl.sbase.lists.shownTitle

/** Things under headings that can be ticked off. `collection/plain-view.tsx` */
@Composable
internal fun PlainPage(list: SList) {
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
    ListFrame(list, state = scroll, subtitle = t("lists.collection.plain.count", "open" to open.size, "done" to done.size)) {
        if (items.isEmpty() && groups.isEmpty()) item("empty", "empty") { EmptyNote(t("lists.collection.plain.empty")) }
        for ((group, usual) in sections) {
            val rows = drag.order.rows(group?.id, open, usual)
            if (group == null && rows.isEmpty()) continue
            val card = "group:${group?.id}"
            gap(card, 20.dp)
            if (group != null) item("head:${group.id}", "head") {
                val anchor = rememberOriginAnchor()
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        group.name.uppercase(Dates.dutch), Modifier.weight(1f).semantics {
                            heading()
                            contentDescription = group.name
                        }, style = CapsLabel, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    SbIconButton(
                        Lucide.Plus, t("lists.collection.plain.addTo", "name" to group.name), { here.ui.add(AddRequest(list.id, group.id), anchor.take(22.dp)) },
                        Modifier.outset(top = 8.dp, bottom = 8.dp).anchor(anchor), tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
                    )
                }
            }
            if (rows.isEmpty()) emptySection(group?.id, drag, CardPart(card, "none", isFirst = true, isLast = true))
            itemsIndexed(rows, { _, item -> item.id }, { index, _ -> CardPart(card, "plain", index == 0, index == rows.lastIndex) }) { index, item ->
                DragRow(drag, item.id) { lifted -> PlainRow(item, list, CardPart(card, "plain", index == 0, index == rows.lastIndex), drag.handle(this, item.id), lifted) }
            }
        }
        if (done.isNotEmpty()) {
            gap("done", 20.dp)
            item("doneHeader", "fold") {
                FoldHeader(t("lists.collection.plain.done", "count" to done.size), showDone, { showDone = !showDone }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), small = true)
            }
            gap("doneTop", 4.dp)
            if (showDone) itemsIndexed(done, { _, item -> "done:${item.id}" }, { index, _ -> CardPart("done", "plain", index == 0, index == done.lastIndex) }) { index, item ->
                PlainRow(item, list, CardPart("done", "plain", index == 0, index == done.lastIndex), Modifier)
            }
        }
    }
}

@Composable
private fun PlainRow(item: ListItem, list: SList, part: CardPart, modifier: Modifier, lifted: Boolean = false) {
    val here = LocalHere.current
    ListRow(
        item.id, item.shownTitle, list.tone, part, { here.ui.item = item.id }, modifier,
        check = RowCheck(item.isDone, leaves = !item.isDone) { if (it) here.actions.setStatus(item.id, Status.DONE) else here.actions.reopen(item.id) },
        onDelete = { here.actions.remove(Entity.ITEMS, item.id) }, line = if (part.isFirst) null else 0.dp, lifted = lifted,
    ) {
        RowText(
            item.shownTitle, item.note.trim().lineSequence().first().ifEmpty { domainOf(item.url) }, struck = if (item.isDone) Sb.colors.muted.copy(alpha = 0.5f) else null, maxLines = 6,
        )
    }
}

/** From wanting to busy to done, each on its own tab. `collection/stages-view.tsx` */
@Composable
internal fun StagesPage(list: SList) {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val all = here.index.itemsOf(list.id)
    var stage by rememberSaveable { mutableStateOf(Status.OPEN) }
    val items = remember(all, stage) { all.filter { it.status == stage } }
    val target = nextStage(stage)
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(items) { items.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(items) { items.associateBy { it.id } }, items)
    ListFrame(list, AddRequest(list.id, status = stage), scroll) {
        item("stages", "tabs") {
            Tabs(
                Status.all.map { status -> Tab(status, t("lists.status.$status"), all.count { it.status == status }) }, stage, { stage = it }, t("lists.collection.stages.label"),
                Modifier.padding(top = 20.dp, bottom = 12.dp),
            )
        }
        if (items.isEmpty()) item("empty:$stage", "empty") { EmptyNote(t(if (all.isEmpty()) "lists.collection.stages.emptyAll" else "lists.collection.stages.empty.$stage")) }
        itemsIndexed(rows, { _, item -> item.id }, { index, _ -> CardPart("stage", "stage", index == 0, index == rows.lastIndex) }) { index, item ->
            val part = CardPart("stage", "stage", index == 0, index == rows.lastIndex)
            DragRow(drag, item.id) { lifted ->
                val title = item.shownTitle
                val go = { here.actions.setStatus(item.id, target) }
                ListRow(
                    item.id, title, list.tone, part, { here.ui.item = item.id }, drag.handle(this, item.id), onComplete = go,
                    onDelete = { here.actions.remove(Entity.ITEMS, item.id) }, line = if (index == 0) null else 0.dp, lifted = lifted, leading = { Gap(20.dp) },
                    trailing = {
                        SbIconButton(
                            if (stage == Status.DONE) Lucide.RotateCcw else Lucide.ArrowRight,
                            t("lists.collection.stages.moveTo", "title" to title, "stage" to t("lists.status.$target")),
                            {
                                if (target == Status.DONE) haptics.confirm() else haptics.tick()
                                go()
                            }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
                        )
                    },
                ) {
                    RowText(
                        title, listOfNotNull(item.author, item.shownPage?.let { t("lists.collection.stages.page", "page" to it) }).joinToString(" · "),
                        stage == Status.DONE, maxLines = 6,
                    )
                }
            }
        }
    }
}

/** Pages to keep: a tap opens the link, the arrow opens the details. `collection/links-view.tsx` */
@Composable
internal fun LinksPage(list: SList) {
    val here = LocalHere.current
    val browse = rememberBrowse()
    val items = here.index.itemsOf(list.id)
    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(items) { items.map { Placed(it.id) } }) { id, _, after, before ->
        here.actions.moveItem(id, null, sectioned = false, after, before)
    }
    val rows = drag.order.rows(null, remember(items) { items.associateBy { it.id } }, items)
    ListFrame(list, state = scroll) {
        if (items.isEmpty()) return@ListFrame item("empty", "empty") { EmptyNote(t("lists.collection.links.empty")) }
        gap("top", 20.dp)
        itemsIndexed(rows, { _, item -> item.id }, { index, _ -> CardPart("links", "link", index == 0, index == rows.lastIndex) }) { index, item ->
            DragRow(drag, item.id) { lifted ->
                val title = item.shownTitle
                val url = item.url
                ListRow(
                    item.id, title, list.tone, CardPart("links", "link", index == 0, index == rows.lastIndex), { if (url != null) browse(url) else here.ui.item = item.id },
                    drag.handle(this, item.id), onDelete = { here.actions.remove(Entity.ITEMS, item.id) }, line = if (index == 0) null else 0.dp, lifted = lifted,
                    leading = { Gap(20.dp) },
                    trailing = {
                        if (url != null) CopyLink(url, title)
                        SbIconButton(
                            Lucide.ChevronRight, t("lists.collection.links.details", "title" to title), { here.ui.item = item.id }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp,
                        )
                    },
                ) { RowText(title, if (item.id in here.busy) t("lists.app.reading") else domainOf(url) ?: t("lists.collection.links.noLink")) }
            }
        }
    }
}

@Composable
private fun CopyLink(url: String, title: String) {
    val copy = rememberCopy()
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(1_400)
        copied = false
    }
    SbIconButton(
        if (copied) Lucide.Check else Lucide.Copy, t(if (copied) "common.copy.copied" else "lists.collection.links.copy", "title" to title),
        {
            copied = copy(url)
            haptics.tick()
        },
        tint = if (copied) Sb.colors.accent else Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
    )
}
