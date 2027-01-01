package nl.sbase.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Wine as WineGlass
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.WINE_TYPES
import nl.sbase.recipes.Wine
import nl.sbase.recipes.WineSort
import nl.sbase.recipes.ratingText
import nl.sbase.recipes.search
import nl.sbase.recipes.sorted

/** The colour of what is in the bottle, the same as on the web. */
internal class WineLook(val top: Color, val bottom: Color, val edge: Color, val accent: Color)

private val LOOKS = mapOf(
    "red" to WineLook(Color(0xFF2D0F16), Color(0xFF1A080D), Color(0xFF5E1927), Color(0xFFFB7185)),
    "white" to WineLook(Color(0xFF202712), Color(0xFF13190A), Color(0xFF495723), Color(0xFFFACC15)),
    "rose" to WineLook(Color(0xFF2E1320), Color(0xFF1C0A13), Color(0xFF662548), Color(0xFFF472B6)),
    "sparkling" to WineLook(Color(0xFF2B220E), Color(0xFF181307), Color(0xFF5E4B1C), Color(0xFFFCD34D)),
    "dessert" to WineLook(Color(0xFF24112C), Color(0xFF14091A), Color(0xFF532264), Color(0xFFD8B4FE)),
)

internal fun lookOf(type: String): WineLook = LOOKS[type] ?: LOOKS.getValue("red")

internal fun placeIcon(place: String): String = when (place) {
    "supermarket" -> "🛒"
    "wine_shop" -> "🍷"
    "winery" -> "🏰"
    "online" -> "🌐"
    "restaurant" -> "🍽️"
    "gift" -> "🎁"
    else -> "🛍️"
}

@Composable
internal fun WineList(room: PaddingValues, startQuery: String, startType: String?) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val state by rememberDoc(RecipesDocs.wines)
    var query by rememberSaveable { mutableStateOf(startQuery) }
    var type by rememberSaveable { mutableStateOf(startType?.takeIf { it in WINE_TYPES }) }
    var sort by rememberSaveable { mutableStateOf(WineSort.Brand) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }

    PullRefresh(state.refreshing, { actions.refresh(RecipesDocs.wines) }) {
        Loaded(state, { actions.refresh(RecipesDocs.wines) }) { all ->
            val found = remember(all, query) { all.search(query) }
            val rows = remember(found, type, sort, descending) { found.filter { type == null || it.type == type }.sorted(sort, descending) }
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Adaptive(300.dp), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = room.calculateBottomPadding()),
                verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("search", "search", StaggeredGridItemSpan.FullLine) { SearchField(query, { query = it }, t("recipes.searchWines")) }
                item("filters", "chips", StaggeredGridItemSpan.FullLine) {
                    ChipRow(padding = PaddingValues(0.dp)) {
                        SbChip("${t("All")} ${found.size}", type == null, { type = null })
                        for (option in WINE_TYPES) {
                            val count = found.count { it.type == option }
                            if (count > 0 || option == type) SbChip("${t(option)} $count", option == type, { type = option.takeIf { it != type } }, color = lookOf(option).accent)
                        }
                    }
                }
                if (rows.isEmpty()) item("empty", "empty", StaggeredGridItemSpan.FullLine) {
                    val text = when {
                        query.isNotBlank() -> t("recipes.noWinesFound", "q" to query.trim())
                        type != null -> t("recipes.noWinesOfType", "type" to t(type!!).lowercase())
                        else -> t("No wines yet.")
                    }
                    EmptyState(text, icon = Lucide.WineGlass) {
                        if (query.isNotBlank()) SbButton(t("Clear search"), { query = "" })
                        else SbButton(t("Add your first wine").takeIf { all.isEmpty() } ?: t("New Wine"), { navigate("/recipes/wines/new") }, kind = ButtonKind.Primary, icon = Lucide.Plus)
                    }
                } else item("order", "order", StaggeredGridItemSpan.FullLine) {
                    CountAndOrder(
                        if (rows.size == 1) t("recipes.wineCountOne") else t("recipes.wineCount", "count" to rows.size),
                        sort, descending, WineSort.entries.map { it to t(it.label) },
                    ) { by, down ->
                        descending = if (by != sort) by == WineSort.Rating else down
                        sort = by
                    }
                }
                items(rows, { it.wineId }, { "wine" }) { wine -> WineCard(wine, Modifier.animateItem()) { opened = wine.wineId } }
            }
            val wine = all.firstOrNull { it.wineId == opened }
            if (wine != null) WineSheet(wine, { opened = null }) {
                confirm(t("recipes.deleteWineTitle"), t("recipes.deleteText", "name" to wine.brand)) {
                    opened = null
                    actions.submit(RecipesChanges.deleteWine(wine.wineId))
                }
            }
        }
    }
}

@Composable
private fun WineCard(wine: Wine, modifier: Modifier, onClick: () -> Unit) {
    val look = lookOf(wine.type)
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().tap(shape = shape, onTap = onClick)
            .background(Brush.linearGradient(listOf(look.top, look.bottom)), shape)
            .border(1.dp, look.edge.copy(alpha = 0.7f), shape).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (wine.imageUrl != null) SbImage(
            wine.imageUrl, null, Modifier.width(76.dp).height(112.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Pill(t(wine.type), color = look.accent)
                Box(Modifier.weight(1f))
                wine.rating?.let { RatingLabel(ratingText(it), look.accent) }
            }
            Text(wine.brand, Modifier.padding(top = 2.dp), style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(wine.variety, wine.vintage?.toString()).joinToString(" · "),
                style = Sb.type.small, color = Color(0xCCFFFFFF), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            wine.countryRegion?.let { Text(it, style = Sb.type.small, color = Color(0xA6FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            wine.notes?.let {
                Text(
                    "“$it”", Modifier.padding(top = 2.dp), style = Sb.type.small.copy(fontStyle = FontStyle.Italic),
                    color = Color(0xA6FFFFFF), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Everything about one bottle, and its rating to change at once. */
@Composable
private fun WineSheet(wine: Wine, onClose: () -> Unit, onDelete: () -> Unit) {
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    val look = lookOf(wine.type)
    SbSheet(onClose, title = wine.brand) { close ->
        if (wine.imageUrl != null) SbImage(
            wine.imageUrl, t("Label photo"),
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x66000000)), ContentScale.Fit,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(t(wine.type), color = look.accent)
            Pill(wine.variety, color = Sb.colors.text)
            wine.vintage?.let { Pill("$it", color = Sb.colors.text) }
        }
        wine.countryRegion?.let { WineFact(t("Country / Region"), it) }
        wine.purchaseLocation?.let { WineFact(t("Where bought"), "${placeIcon(it)} ${t(it)}") }
        Dates.day(wine.createdAt)?.let { WineFact(t("recipes.addedOn"), Dates.medium(it)) }
        wine.notes?.let { WineFact(t("recipes.notes"), it) }
        FieldTitle(t("Rating"))
        RatingBar(wine.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rateWine(wine.wineId, it)) }, from = 0, color = look.accent)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbButton(t("app.delete"), onDelete, Modifier.weight(1f), ButtonKind.Danger, Lucide.Trash2)
            SbButton(t("app.edit"), {
                close()
                navigate("/recipes/wines/${wine.wineId}/edit")
            }, Modifier.weight(1f), icon = Lucide.Pencil)
        }
    }
}

@Composable
private fun WineFact(name: String, value: String) {
    Column {
        Text(name, style = Sb.type.small, color = Sb.colors.muted)
        Text(value, style = Sb.type.text)
    }
}
