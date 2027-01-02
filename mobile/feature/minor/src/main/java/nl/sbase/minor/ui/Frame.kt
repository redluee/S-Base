package nl.sbase.minor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Users
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.SignalPalette
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap

/** The pages of the module, as in `frontend/src/app/minor/subnav.tsx`. */
internal enum class Place(val href: String, val text: String, val icon: ImageVector) {
    Dashboard("/minor", "Dashboard", Lucide.LayoutDashboard),
    Sprints("/minor/sprints", "Sprints", Lucide.Layers),
    Stories("/minor/stories", "User Stories", Lucide.ListChecks),
    Help("/minor/peer-help", "Kennisdeling", Lucide.Users),
    Settings("/minor/settings", "Instellingen", Lucide.Settings),
    Export("/minor/export", "Exporteren", Lucide.Upload),
}

/** Stays where it is when another page opens, because the web keeps the same bar on every page. */
private val place = ScrollState(0)

@Composable
private fun Subnav(current: Place) {
    val navigate = LocalNavigate.current
    val context = LocalContext.current
    val ink = LocalInk.current
    Column(Modifier.background(ink.background.copy(alpha = 0.6f))) {
        Row(Modifier.horizontalScroll(place).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            for (item in Place.entries) Choice(t(item.text), item == current, { navigate(item.href) }, item.icon, ink.emerald400, Tw.emerald500)
            Box(
                Modifier.size(44.dp).tap(shape = Control) { MinorTheme.set(context, !ink.isLight) }.border(1.dp, ink.edge, Control)
                    .semantics { contentDescription = t(if (ink.isLight) "Dark theme" else "Light theme") },
                Alignment.Center,
            ) { Icon(if (ink.isLight) Lucide.Moon else Lucide.Sun, null, Modifier.size(16.dp), tint = ink.zinc400) }
        }
        Line(color = ink.edge)
    }
}

/** A text button of which one in the row is on, with a tint and an edge. */
@Composable
internal fun Choice(
    text: String,
    isOn: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    color: Color = LocalInk.current.brand,
    tint: Color = color,
    shape: androidx.compose.foundation.shape.RoundedCornerShape = Control,
    padding: Dp = 12.dp,
    off: Color = LocalInk.current.zinc400,
    iconSize: Dp = 16.dp,
) {
    val ink = (if (isOn) color else off).eased()
    Row(
        Modifier.heightIn(min = 44.dp).tap(shape = shape, role = Role.Tab, onTap = onClick).semantics { selected = isOn }
            .background(tint.copy(alpha = if (isOn) 0.15f else 0f).eased(), shape).border(1.dp, tint.copy(alpha = if (isOn) 0.3f else 0f).eased(), shape)
            .heightIn(min = 44.dp).padding(horizontal = padding),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(iconSize), tint = ink)
        Text(text, style = type(12, 600), color = ink, maxLines = 1)
    }
}

/** What a page puts below the subnav. Every [block] keeps the margin of the page and says how far it is from the one above. */
internal class Page(private val list: LazyListScope) {
    fun block(key: Any, top: Dp = 24.dp, wide: Boolean = false, content: @Composable LazyItemScope.() -> Unit) =
        list.item(key) { Box(Modifier.padding(start = if (wide) 0.dp else 16.dp, end = if (wide) 0.dp else 16.dp, top = top)) { content() } }

    fun <T> blocks(items: List<T>, key: (T) -> Any, gap: Dp, first: Dp = gap, type: String = "row", content: @Composable LazyItemScope.(Int, T) -> Unit) =
        list.items(items.size, { key(items[it]) }, { type }) { index ->
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = if (index == 0) first else gap)) { content(index, items[index]) }
        }

    /** The raw list, for rows that place themselves. */
    val raw get() = list
}

/** The frame of every page: the bar of the app, the subnav that scrolls away with the page, and the blocks. */
@Composable
internal fun MinorPage(
    title: String,
    current: Place,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: Page.() -> Unit,
) {
    val ink = LocalInk.current
    // The bar of the app is dark in both themes, so its text keeps the dark palette.
    SbTheme(SignalPalette) {
        SbScreen(title, modifier, actions = actions) { padding ->
            Themed(ink.isLight) {
                PullRefresh(refreshing, onRefresh, Modifier.background(ink.background)) {
                    LazyColumn(Modifier.fillMaxSize().imePadding(), state, PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp)) {
                        item("subnav") { Subnav(current) }
                        Page(this).content()
                    }
                }
            }
        }
    }
}
