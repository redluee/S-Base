package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Layers
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.lists.Kind
import nl.sbase.lists.ListsDocs
import nl.sbase.lists.SList
import nl.sbase.lists.Style

/** The page of one list: its name, the menu, the button to add and the rows. */
@Composable
fun ListFrame(
    list: SList,
    onBack: () -> Unit,
    add: AddRequest = AddRequest(list.id),
    state: LazyListState = rememberLazyListState(),
    menu: List<MenuItem> = emptyList(),
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val here = LocalHere.current
    val doc by rememberDoc(ListsDocs.snapshot)
    val refresh = rememberActions()
    SbScreen(
        list.name, onBack = onBack, large = true,
        actions = {
            actions()
            OverflowMenu(
                menu + listOf(
                    MenuItem(t("lists.header.edit"), Lucide.Pencil) { here.ui.sheet = list.id },
                    MenuItem(t("lists.groups.title.${list.kind}"), if (list.kind == Kind.WISHLIST) Lucide.Users else Lucide.Layers) { here.ui.groups = list.id },
                    MenuItem(t("lists.search.open"), Lucide.Search) { here.ui.searching = true },
                ),
                t("lists.header.menu"),
            )
        },
        fab = { SbFab(Lucide.Plus, t("lists.add.${list.kind}"), { here.ui.adding = add }, color = list.tone) },
    ) { padding ->
        PullRefresh(doc.refreshing, { refresh.refresh(ListsDocs.snapshot) }) {
            LazyColumn(
                Modifier.fillMaxSize(), state,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.Top,
                content = content,
            )
        }
    }
}

@Composable
fun ListPage(list: SList, onBack: () -> Unit) = when {
    list.kind == Kind.WISHLIST -> WishlistPage(list, onBack)
    list.kind == Kind.CHECKLIST -> ChecklistPage(list, onBack)
    list.style == Style.QUOTES -> QuotesPage(list, onBack)
    list.style == Style.STAGES -> StagesPage(list, onBack)
    list.style == Style.LINKS -> LinksPage(list, onBack)
    else -> PlainPage(list, onBack)
}
