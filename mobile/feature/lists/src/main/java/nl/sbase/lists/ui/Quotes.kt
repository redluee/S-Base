package nl.sbase.lists.ui

import nl.sbase.core.ui.SystemIcons
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Share2
import nl.sbase.core.ui.icons.Shuffle
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlin.math.abs
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.SList
import nl.sbase.lists.authorKey
import nl.sbase.lists.authorsOf
import nl.sbase.lists.quoteText
import nl.sbase.lists.quoteTier
import nl.sbase.lists.shownTitle
import nl.sbase.lists.shuffledFrom

private val serif = TextStyle(
    fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 1.625.em, lineBreak = LineBreak.Paragraph, hyphens = Hyphens.None,
)

/** Quotes as cards. A tap opens the reader, holding one drags it. `collection/quotes-view.tsx` */
@Composable
internal fun QuotesPage(list: SList) {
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
    ListFrame(list, state = scroll, subtitle = t("lists.collection.quotes.count", "count" to all.size)) {
        if (authors.isNotEmpty()) item("authors", "chips") {
            ChipLine(t("lists.collection.quotes.authors"), Modifier.padding(top = 16.dp), gap = 6.dp) {
                Chip(t("lists.collection.quotes.all"), author == null, { chosen = null }, count = all.size)
                for (entry in authors) Chip(entry.name, author == entry.key, { chosen = entry.key }, count = entry.count)
            }
        }
        if (items.isEmpty()) return@ListFrame item("empty", "empty") { EmptyNote(t("lists.collection.quotes.empty")) }
        itemsIndexed(rows, { _, item -> item.id }, { _, _ -> "quote" }) { _, item ->
            DragRow(drag, item.id) { lifted ->
                Box(Modifier.padding(top = 12.dp)) {
                    QuoteCard(item, list.tone, lifted, drag.handle(this@DragRow, item.id)) { here.ui.reading = Reading(rows.map { it.id }, item.id) }
                }
            }
        }
    }
}

@Composable
private fun QuoteCard(quote: ListItem, color: Color, lifted: Boolean, modifier: Modifier, onRead: () -> Unit) {
    val here = LocalHere.current
    val shape = RoundedCornerShape(CardRadius)
    val remove = { here.actions.remove(Entity.ITEMS, quote.id) }
    SwipeRow(
        modifier.clip(shape).background(if (lifted) Sb.colors.raised else Sb.colors.surface).ring(shape),
        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("lists.row.delete", "title" to quote.shownTitle), run = remove), radius = CardRadius,
    ) {
        Row(Modifier.fillMaxWidth()) {
            Column(
                Modifier.weight(1f).clickable(
                    remember { MutableInteractionSource() }, null, onClickLabel = t("lists.collection.quotes.read", "title" to quote.shownTitle), role = Role.Button, onClick = onRead,
                ).padding(start = 20.dp, top = 20.dp, end = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("“", style = serif.copy(fontSize = 36.sp, lineHeight = 36.sp), color = color)
                Text(quote.shownTitle, Modifier.outset(top = 16.dp), style = serif, color = Sb.colors.text)
                if (quote.author != null) Text(quote.author, style = Sb.type.small, color = Sb.colors.muted)
            }
            Column(Modifier.padding(top = 4.dp, end = 4.dp, bottom = 4.dp)) {
                SbIconButton(Lucide.Pencil, t("lists.collection.quotes.edit", "title" to quote.shownTitle), { here.ui.item = quote.id }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp)
                SbIconButton(Lucide.Trash2, t("lists.row.delete", "title" to quote.shownTitle), remove, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp)
            }
        }
    }
}

private class Size(val text: TextUnit, val line: Float)

private val sizes = listOf(Size(36.sp, 1.25f), Size(30.sp, 1.375f), Size(24.sp, 1.375f), Size(20.sp, 1.625f), Size(16.sp, 1.625f))
private val PageIn = Entrance(240, Motion.Out, y = 6.dp)
private val QuoteIn = Entrance(320, Motion.Out, y = 6.dp)

/** How far a finger has to go to the side for another quote. */
private val STEP = 48.dp

/** One quote at a time on a black page. Swiping goes on for ever. `collection/quote-reader.tsx` */
@Composable
internal fun QuoteReader(reading: Reading, onClose: () -> Unit, onEdit: (String) -> Unit) = SbTheme(SignalDark) {
    SystemIcons(onLight = false)
    DarkReader(reading, onClose, onEdit)
}

@Composable
private fun DarkReader(reading: Reading, onClose: () -> Unit, onEdit: (String) -> Unit) {
    val here = LocalHere.current
    val core = LocalCore.current
    val context = LocalContext.current
    val copy = rememberCopy()
    val haptics = rememberHaptics()
    var order by rememberSaveable { mutableStateOf(reading.ids) }
    var current by rememberSaveable { mutableStateOf(reading.start) }
    var mixed by rememberSaveable { mutableStateOf(false) }
    val quotes = order.mapNotNull { here.index.item(it) }
    BackHandler(onBack = onClose)
    if (quotes.isEmpty()) return LaunchedEffect(Unit) { onClose() }
    val at = quotes.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val quote = quotes[at]
    val color = here.index.list(quote.listId)?.let { ListLook.color(it.color, light = false) } ?: Sb.colors.accent
    val step by rememberUpdatedState { by: Int ->
        haptics.tick()
        current = quotes[(at + by + quotes.size) % quotes.size].id
    }
    Column(
        Modifier.fillMaxSize().enter(PageIn).background(Color.Black).pointerInput(Unit) {
            var way = 0f
            detectHorizontalDragGestures({ way = 0f }, { if (abs(way) >= STEP.toPx()) step(if (way < 0) 1 else -1) }) { change, by ->
                change.consume()
                way += by
            }
        }.pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding().semantics { paneTitle = t("lists.collection.reader.label") },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("lists.collection.reader.position", "n" to at + 1, "total" to quotes.size), Modifier.weight(1f).padding(horizontal = 8.dp),
                style = Sb.type.text.copy(fontFeatureSettings = "tnum"), color = Color.White.copy(alpha = 0.5f),
            )
            Control(Lucide.X, t("lists.collection.reader.close"), onClick = onClose)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 816.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp).enter(QuoteIn, key = quote.id),
                verticalArrangement = Arrangement.Center,
            ) {
                val size = sizes[quoteTier(quote.title.length)]
                Text("“", style = serif.copy(fontSize = 60.sp, lineHeight = 60.sp), color = color)
                Text(quote.title, style = serif.copy(fontSize = size.text, lineHeight = size.line.em), color = Color.White)
                if (quote.author != null) Text(
                    "— ${quote.author}", Modifier.padding(top = 24.dp), style = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 24.sp), color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Control(Lucide.ChevronLeft, t("lists.collection.reader.prev"), 24.dp) { step(-1) }
            Spacer(Modifier.weight(1f))
            Control(Lucide.Shuffle, t("lists.collection.reader.shuffle"), tint = if (mixed) Sb.colors.accent else Quiet) {
                mixed = !mixed
                current = quote.id
                order = if (mixed) shuffledFrom(quotes.map { it.id }, quote.id) else reading.ids.filter { id -> here.index.item(id) != null }
                haptics.tick()
            }
            CopyButton(t("lists.collection.reader.copyHint"), t("lists.collection.reader.copy")) { copy(quoteText(quote)) }
            Control(Lucide.Share2, t("app.share")) { core.files.shareText(context, quoteText(quote)) }
            Control(Lucide.Pencil, t("lists.collection.reader.edit")) { onEdit(quote.id) }
            Spacer(Modifier.weight(1f))
            Control(Lucide.ChevronRight, t("lists.collection.reader.next"), 24.dp) { step(1) }
        }
    }
}

private val Quiet = Color.White.copy(alpha = 0.7f)

@Composable
private fun Control(icon: ImageVector, label: String, size: Dp = 20.dp, tint: Color = Quiet, onClick: () -> Unit) =
    SbIconButton(icon, label, onClick, tint = tint, size = 44.dp, iconSize = size)
