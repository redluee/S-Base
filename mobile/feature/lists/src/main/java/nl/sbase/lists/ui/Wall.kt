package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import nl.sbase.core.text.t
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.ListItem
import nl.sbase.lists.ListsDocs
import nl.sbase.lists.SList
import nl.sbase.lists.Style
import nl.sbase.lists.TilePreview
import nl.sbase.lists.shownTitle
import nl.sbase.lists.tilePreview
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyStaggeredGridState

/** Every list as a tile that shows what is going on in it. Holding a tile moves it. */
@Composable
fun ListsWall(grid: LazyStaggeredGridState, grows: @Composable (String) -> Modifier) {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val refresh = rememberActions()
    val doc by rememberDoc(ListsDocs.snapshot)
    val lists = here.index.lists
    var order by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(lists.map { it.id }) { order = null }
    val shown = order?.mapNotNull { here.index.list(it) } ?: lists
    val reorder = rememberReorderableLazyStaggeredGridState(grid) { from, to ->
        val now = order ?: lists.map { it.id }
        val start = now.indexOf(from.key)
        val end = now.indexOf(to.key)
        if (start >= 0 && end >= 0) {
            order = now.toMutableList().apply { add(end, removeAt(start)) }
            haptics.tick()
        }
    }
    SbScreen(
        t("lists.title"), large = true, maxWidth = 1100.dp,
        actions = { if (lists.isNotEmpty()) SbIconButton(Lucide.Search, t("lists.search.title"), { here.ui.searching = true }) },
        fab = if (lists.isEmpty()) null else ({ SbFab(Lucide.Plus, t("lists.new"), { here.ui.create() }) }),
    ) { padding ->
        PullRefresh(doc.refreshing, { refresh.refresh(ListsDocs.snapshot) }) {
            if (lists.isEmpty()) return@PullRefresh FirstList(padding)
            BoxWithConstraints {
                LazyVerticalStaggeredGrid(
                    if (maxWidth < 600.dp) StaggeredGridCells.Fixed(2) else StaggeredGridCells.Adaptive(200.dp), Modifier.fillMaxSize(), grid,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = padding.calculateBottomPadding()),
                    verticalItemSpacing = 12.dp, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(shown, key = { it.id }, contentType = { "tile" }) { list ->
                        ReorderableItem(reorder, list.id) { lifted ->
                            Tile(
                                list, lifted, { here.ui.list = list.id },
                                grows(list.id).longPressDraggableHandle(
                                    onDragStarted = { haptics.lift() },
                                    onDragStopped = {
                                        val now = order
                                        val at = now?.indexOf(list.id) ?: -1
                                        if (now != null && at >= 0 && now != lists.map { it.id }) {
                                            here.actions.move(Entity.LISTS, list.id, now.getOrNull(at - 1), now.getOrNull(at + 1))
                                        }
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(list: SList, lifted: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val here = LocalHere.current
    val preview = remember(here.index, list, here.day) { tilePreview(here.index, list, here.day) }
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Column(
        modifier.tap(shape = shape, onTap = onOpen).clip(shape).background(if (lifted) Sb.colors.raised else Sb.colors.surface)
            .border(1.dp, if (lifted) list.tone else Color.Transparent, shape).fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            ListBadge(list.icon, list.tone, size = 38.dp)
            if (preview is TilePreview.Checks && preview.progress.total > 0) Box(contentAlignment = Alignment.Center) {
                ProgressRing(preview.progress.share, Modifier.size(38.dp), list.tone, 4.dp)
                if (preview.progress.isComplete) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = list.tone)
                else Text(preview.progress.done.toString(), style = Sb.type.label)
            }
        }
        Text(list.name, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        when (preview) {
            is TilePreview.Wishes ->
                if (preview.open == 0) Quiet(t("lists.tile.wishes.empty"))
                else Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                    val words = t("lists.tile.wishes.open", "count" to "\u0000").split('\u0000')
                    RollingNumber(preview.open.toString(), style = Sb.type.figure)
                    Text(words.last().trim(), Modifier.padding(bottom = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
                }
            is TilePreview.Checks -> when {
                preview.progress.total == 0 -> Quiet(t("lists.tile.check.empty"))
                preview.progress.isComplete -> Quiet(t("lists.tile.check.done"))
                else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Quiet(t("lists.tile.progress", "done" to preview.progress.done, "total" to preview.progress.total))
                    preview.next?.let { Text("${t("lists.tile.check.next")}: ${it.title}", style = Sb.type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
            is TilePreview.Items -> ItemsPreview(preview, list.tone)
        }
    }
}

@Composable
private fun Quiet(text: String) = Text(text, style = Sb.type.small, color = Sb.colors.muted)

@Composable
private fun ItemsPreview(preview: TilePreview.Items, color: Color) {
    val quote = preview.quote
    when {
        preview.style == Style.QUOTES && quote == null -> Quiet(t("lists.tile.quotes.empty"))
        quote != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "“${quote.title}”", style = Sb.type.text.copy(fontFamily = FontFamily.Serif), maxLines = 6, overflow = TextOverflow.Ellipsis,
            )
            quote.author?.let { Quiet(it) }
        }
        preview.style == Style.STAGES && preview.busy.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Quiet(t("lists.tile.stages.busy", "count" to preview.busy.size))
            Lines(preview.busy, color)
        }
        preview.count == 0 -> Quiet(t("lists.tile.collection.empty"))
        else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Lines(preview.first, color)
            Quiet(t("lists.tile.collection.count", "count" to preview.count))
        }
    }
}

@Composable
private fun Lines(items: List<ListItem>, color: Color) {
    for (item in items.take(3)) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Text(item.shownTitle, style = Sb.type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FirstList(padding: PaddingValues) {
    val ui = LocalHere.current.ui
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 32.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(t("lists.empty.title"), Modifier.fillMaxWidth(), style = Sb.type.heading, textAlign = TextAlign.Center)
        Text(t("lists.empty.hint"), Modifier.fillMaxWidth().padding(bottom = 12.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        KindCards { ui.create(it) }
    }
}

private val kindTones = mapOf(Kind.WISHLIST to "coral", Kind.CHECKLIST to "teal", Kind.COLLECTION to "violet")

@Composable
fun KindCards(raised: Boolean = false, onPick: (String) -> Unit) {
    for (kind in Kind.all) {
        val shape = RoundedCornerShape(Sb.colors.cardRadius)
        Row(
            Modifier.fillMaxWidth().tap(shape = shape) { onPick(kind) }.background(if (raised) Sb.colors.raised else Sb.colors.surface, shape)
                .heightIn(min = 96.dp).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(KindArt.of(kind), null, Modifier.width(84.dp).height(63.dp), tint = ListLook.color(kindTones.getValue(kind)))
            Column(Modifier.weight(1f)) {
                Text(t("lists.kind.$kind"), style = Sb.type.title)
                Text(t("lists.kind.$kind.hint"), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}
