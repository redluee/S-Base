package nl.sbase.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.tap
import nl.sbase.lists.Kind
import nl.sbase.lists.SList
import nl.sbase.lists.Style
import nl.sbase.lists.hasLink
import nl.sbase.lists.searchAll
import nl.sbase.lists.splitLines

/** Everything in all lists, grouped per list. */
@Composable
fun SearchPage(onClose: () -> Unit) {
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
    Box(Modifier.fillMaxSize().background(Sb.colors.background).tap(enabled = false) {}, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
            Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SbIconButton(Lucide.ArrowLeft, t("lists.search.close"), {
                    focus.clearFocus()
                    onClose()
                })
                SearchField(query, { query = it }, t("lists.search.placeholder"), Modifier.weight(1f).focusRequester(field))
            }
            if (found.isEmpty()) {
                Text(
                    t(if (query.isBlank()) "lists.search.hint" else "lists.search.none"), Modifier.padding(24.dp).fillMaxWidth(),
                    style = Sb.type.text, color = Sb.colors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                for (group in found) {
                    item("list:${group.list.id}", "head") {
                        Row(
                            Modifier.animateItem().padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ListBadge(group.list.icon, group.list.tone, size = 28.dp)
                            Text(group.list.name, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    itemsIndexed(group.hits, key = { _, hit -> hit.id }, contentType = { _, _ -> "hit" }) { at, hit ->
                        Column(Modifier.animateItem().clip(RowPlace(at, group.hits.size).shape()).background(Sb.colors.surface).padding(horizontal = 14.dp)) {
                            if (at > 0) HairLine()
                            SbRow(hit.title, detail = hit.detail, onClick = {
                                focus.clearFocus()
                                here.ui.list = hit.listId
                                here.ui.item = hit.itemId
                                onClose()
                            }, trailing = { if (hit.kind != "item") Pill(t("lists.search.kind.${hit.kind}")) })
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
    SbSheet(onClose, title = t("lists.app.share.title")) { ShareChoice(text, onNew, onPick) }
}

@Composable
fun ShareChoice(text: String, onNew: () -> Unit, onPick: (SList) -> Unit) {
    val here = LocalHere.current
    val link = remember(text) { hasLink(text) }
    val lines = remember(text) { splitLines(text) }
    val lists = remember(here.index, link) { here.index.lists.sortedBy { suits(it, link) } }
    Inset {
        Text(text.trim(), style = Sb.type.text, maxLines = 5, overflow = TextOverflow.Ellipsis)
        if (!link && lines.size > 1) Text(t("lists.app.share.lines", "count" to lines.size), Modifier.padding(top = 6.dp), style = Sb.type.small, color = Sb.colors.muted)
    }
    Column {
        for (list in lists) SbRow(
            list.name, detail = t(if (list.style != null) "lists.style.${list.style}" else "lists.kind.${list.kind}"), onClick = { onPick(list) },
            leading = { ListBadge(list.icon, list.tone) },
        )
    }
    SbButton(t("lists.new"), onNew, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Plus)
}
