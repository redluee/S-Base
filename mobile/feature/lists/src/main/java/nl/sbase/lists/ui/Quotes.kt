package nl.sbase.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Shuffle
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.quoteText
import nl.sbase.lists.quoteTier
import nl.sbase.lists.shownTitle
import nl.sbase.lists.shuffledFrom

private val serif = TextStyle(
    fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 1.5.em, lineBreak = LineBreak.Paragraph, hyphens = Hyphens.None,
)

@Composable
fun QuoteCard(quote: ListItem, color: Color, lifted: Boolean, modifier: Modifier, onRead: () -> Unit) {
    val here = LocalHere.current
    val shape = RowPlace(true, true).shape()
    SwipeRow(
        modifier.clip(shape),
        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("lists.row.delete", "title" to quote.shownTitle)) { here.actions.remove(Entity.ITEMS, quote.id) },
    ) {
        Row(
            Modifier.fillMaxWidth().background(if (lifted) Sb.colors.raised else Sb.colors.surface)
                .tap(shape = shape, label = t("lists.collection.quotes.read", "title" to quote.shownTitle), onTap = onRead)
                .padding(start = 18.dp, top = 12.dp, bottom = 18.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("“", style = serif.copy(fontSize = 44.sp, lineHeight = 44.sp), color = color)
                Text(quote.shownTitle, Modifier.graphicsLayer { translationY = -8.dp.toPx() }, style = serif)
                if (quote.author != null) Text(quote.author, style = Sb.type.small, color = Sb.colors.muted)
            }
            SbIconButton(Lucide.Pencil, t("lists.collection.quotes.edit", "title" to quote.shownTitle), { here.ui.item = quote.id }, tint = Sb.colors.muted, iconSize = 18.dp)
        }
    }
}

private val sizes = listOf(38.sp, 31.sp, 25.sp, 20.sp, 17.sp)

/** One quote at a time on a black page. Swiping goes on for ever. */
@Composable
fun QuoteReader(reading: Reading, onClose: () -> Unit, onEdit: (String) -> Unit) {
    val here = LocalHere.current
    val core = LocalCore.current
    val context = LocalContext.current
    val copy = rememberCopy()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    var order by rememberSaveable { mutableStateOf(reading.ids) }
    var mixed by rememberSaveable { mutableStateOf(false) }
    val quotes = order.mapNotNull { here.index.item(it) }
    BackHandler(onBack = onClose)
    if (quotes.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val count = quotes.size
    val middle = remember(count) { if (count == 1) 0 else PAGES / 2 - (PAGES / 2) % count }
    val pager = rememberPagerState(middle + order.indexOf(reading.start).coerceAtLeast(0)) { if (count == 1) 1 else PAGES }
    val at = pager.currentPage % count
    val quote = quotes[at]
    val color = here.index.list(quote.listId)?.tone ?: Sb.colors.accent
    val step = { by: Int ->
        haptics.tick()
        scope.launch { if (calm) pager.scrollToPage(pager.currentPage + by) else pager.animateScrollToPage(pager.currentPage + by) }
        Unit
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black).tap(enabled = false) {}.systemBarsPadding().semantics { paneTitle = t("lists.collection.reader.label") },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("lists.collection.reader.position", "n" to at + 1, "total" to count), Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted)
            SbIconButton(Lucide.X, t("lists.collection.reader.close"), onClose)
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = count > 1) { page ->
            val shown = quotes[page % count]
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val away = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                    alpha = 1f - away * 0.7f
                },
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
                    Text("“", style = serif.copy(fontSize = 72.sp, lineHeight = 64.sp), color = color)
                    Text(shown.title, style = serif.copy(fontSize = sizes[quoteTier(shown.title.length)], lineHeight = 1.32.em), color = Color.White)
                    if (shown.author != null) Text("— ${shown.author}", Modifier.padding(top = 24.dp), style = Sb.type.title, color = Sb.colors.muted)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            SbIconButton(Lucide.ChevronLeft, t("lists.collection.reader.prev"), { step(-1) }, enabled = count > 1, iconSize = 26.dp)
            Row {
                SbIconButton(
                    Lucide.Shuffle, t("lists.collection.reader.shuffle"), {
                        val current = quote.id
                        mixed = !mixed
                        val next = if (mixed) shuffledFrom(quotes.map { it.id }, current) else reading.ids.filter { id -> here.index.item(id) != null }
                        order = next
                        haptics.tick()
                        scope.launch { pager.scrollToPage(middle + next.indexOf(current).coerceAtLeast(0)) }
                    },
                    tint = if (mixed) color else Sb.colors.text, enabled = count > 1,
                )
                SbIconButton(Lucide.Copy, t("lists.collection.reader.copyHint"), { copy(quoteText(quote)) })
                SbIconButton(Lucide.Share2, t("app.share"), { core.files.shareText(context, quoteText(quote)) })
                SbIconButton(Lucide.Pencil, t("lists.collection.reader.edit"), { onEdit(quote.id) })
            }
            SbIconButton(Lucide.ChevronRight, t("lists.collection.reader.next"), { step(1) }, enabled = count > 1, iconSize = 26.dp)
        }
    }
}

private const val PAGES = 20_000
