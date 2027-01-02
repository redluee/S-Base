package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Users
import nl.sbase.core.store.doc
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.lists.Kind
import nl.sbase.lists.ListsDocs
import nl.sbase.lists.SList
import nl.sbase.lists.Style

/** The page of one list: its name, the menu, the rows and the button to add. */
@Composable
internal fun ListFrame(
    list: SList,
    add: AddRequest = AddRequest(list.id),
    state: LazyListState = rememberLazyListState(),
    subtitle: String? = null,
    waves: CardWaves? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val here = LocalHere.current
    val doc by rememberDoc(ListsDocs.snapshot)
    val refresh = rememberActions()
    PullRefresh(doc.refreshing, { refresh.refresh(ListsDocs.snapshot) }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = pageWidth()).fillMaxSize().onGloballyPositioned { here.ui.page = it.boundsInWindow() }.cards(state, list.tone, waves), state,
                PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = PageEnd + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            ) {
                item("header", "header") { PageHeader(list, subtitle, actions) }
                content()
            }
        }
    }
    val anchor = rememberOriginAnchor()
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(end = 16.dp, bottom = 20.dp), contentAlignment = Alignment.BottomEnd) {
        val color = list.tone
        AddFab(t("lists.add.${list.kind}"), color, here.ui.adding != null, anchor) { here.ui.add(add, anchor.take(28.dp, color)) }
    }
}

/** What stays free at the end of a page, so the last row comes above the button. */
internal val PageEnd = 128.dp

@Composable
private fun pageWidth() = if (LocalConfiguration.current.screenWidthDp >= 1024) 880.dp else 640.dp

/** `shared/page-header.tsx`; going back is the gesture of the phone. */
@Composable
private fun PageHeader(list: SList, subtitle: String?, actions: @Composable RowScope.() -> Unit) {
    val ui = LocalHere.current.ui
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).outset(end = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(list.icon, list.tone)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                list.name, Modifier.semantics { heading() }, style = DisplayText.copy(letterSpacing = (-0.025).em),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) Text(subtitle, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
        Box(Modifier.outset(top = 2.dp, bottom = 2.dp)) { OverflowMenu(
            listOf(
                MenuItem(t("lists.header.edit"), Lucide.Pencil) { ui.sheet = list.id },
                MenuItem(t("lists.groups.title.${list.kind}"), Lucide.Users) { ui.groups = list.id },
                MenuItem(t("lists.search.open"), Lucide.Search) { ui.searching = true },
            ),
            t("lists.header.menu"), Lucide.Ellipsis,
        ) }
    }
}

@Composable
fun ListPage(list: SList) = when {
    list.kind == Kind.WISHLIST -> WishlistPage(list)
    list.kind == Kind.CHECKLIST -> ChecklistPage(list)
    list.style == Style.QUOTES -> QuotesPage(list)
    list.style == Style.STAGES -> StagesPage(list)
    list.style == Style.LINKS -> LinksPage(list)
    else -> PlainPage(list)
}
