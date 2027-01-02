package nl.sbase.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap
import nl.sbase.lists.Kind
import nl.sbase.lists.SList
import nl.sbase.lists.SearchHit
import nl.sbase.lists.Style
import nl.sbase.lists.hasLink
import nl.sbase.lists.searchAll
import nl.sbase.lists.splitLines

private val PageIn = Entrance(200, Motion.Out, y = 6.dp)

/** Everything in all lists, grouped per list. `shared/search-overlay.tsx` */
@Composable
internal fun SearchPage(onClose: () -> Unit) {
    val here = LocalHere.current
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(here.index, query) { searchAll(here.index, query) }
    val field = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { field.requestFocus() }
    }
    fun open(hit: SearchHit) {
        focus.clearFocus()
        here.ui.list = hit.listId
        here.ui.item = hit.itemId
        onClose()
    }
    Box(
        Modifier.fillMaxSize().enter(PageIn).background(Sb.colors.background).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = t("lists.search.title") },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().systemBarsPadding().imePadding()) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Search, null, Modifier.size(20.dp), tint = Sb.colors.muted)
                PlainField(
                    query, { query = it }, t("lists.search.title"), Modifier.weight(1f).focusRequester(field), t("lists.search.placeholder"),
                    FieldText.copy(fontSize = 18.sp, lineHeight = 28.sp), 48.dp, fill = 0f, inset = 0.dp,
                    keyboard = KeyboardOptions(imeAction = ImeAction.Search), onDone = { found.firstOrNull()?.hits?.firstOrNull()?.let(::open) },
                )
                SbIconButton(Lucide.X, t("lists.search.close"), {
                    focus.clearFocus()
                    onClose()
                }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp)) {
                if (found.isEmpty()) item("none", "text") {
                    Text(
                        t(if (query.isBlank()) "lists.search.hint" else "lists.search.none"), Modifier.fillMaxWidth().padding(top = 32.dp), style = Sb.type.text,
                        color = Sb.colors.muted, textAlign = TextAlign.Center,
                    )
                }
                val first = found.firstOrNull()?.hits?.firstOrNull()
                for (group in found) {
                    item("list:${group.list.id}", "head") {
                        Row(
                            Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(ListLook.icon(group.list.icon), null, Modifier.size(14.dp), tint = group.list.tone)
                            Text(
                                group.list.name, Modifier.semantics { heading() }, style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    items(group.hits, { it.id }, { "hit" }) { hit ->
                        val shape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().tap(shape = shape, scale = 1f) { open(hit) }.then(if (hit == first) Modifier.background(Sb.colors.text.copy(alpha = 0.08f), shape) else Modifier)
                                .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(hit.title, Modifier.weight(1f), style = RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val detail = hit.detail?.takeIf { it.isNotBlank() } ?: t("lists.search.kind.${hit.kind}")
                            Text(detail, Modifier.widthIn(max = 140.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private fun suits(list: SList, link: Boolean): Int = when {
    link && list.style == Style.LINKS -> 0
    link && list.kind == Kind.WISHLIST -> 1
    !link && list.style == Style.QUOTES -> 0
    list.kind == Kind.CHECKLIST -> 3
    else -> 2
}

/** Asks in which list something from another app belongs. */
@Composable
fun ShareSheet(text: String, onClose: () -> Unit, onNew: () -> Unit, onPick: (SList) -> Unit) {
    SbSheet(onClose) {
        SheetBody {
            SheetHeading(t("lists.app.share.title"))
            ShareChoice(text, onNew, onPick)
        }
    }
}

@Composable
internal fun ColumnScope.ShareChoice(text: String, onNew: () -> Unit, onPick: (SList) -> Unit) {
    val here = LocalHere.current
    val link = remember(text) { hasLink(text) }
    val lines = remember(text) { splitLines(text) }
    val lists = remember(here.index, link) { here.index.lists.sortedBy { suits(it, link) } }
    Column(
        Modifier.fillMaxWidth().background(Sb.colors.text.copy(alpha = 0.06f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text.trim(), style = Sb.type.text, maxLines = 5, overflow = TextOverflow.Ellipsis)
        if (!link && lines.size > 1) Text(t("lists.app.share.lines", "count" to lines.size), style = Sb.type.small, color = Sb.colors.muted)
    }
    Column(Modifier.listCard()) {
        lists.forEachIndexed { index, list ->
            Row(
                Modifier.then(if (index > 0) Modifier.lineAbove(12.dp) else Modifier).fillMaxWidth().tap(scale = 0.98f) { onPick(list) }.heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryTile(list.icon, list.tone)
                Column {
                    Text(list.name, style = RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t(if (list.style != null) "lists.style.${list.style}" else "lists.kind.${list.kind}"), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
        }
    }
    Pill(t("lists.new"), onNew, icon = Lucide.Plus)
}
