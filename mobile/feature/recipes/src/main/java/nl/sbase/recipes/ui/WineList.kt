package nl.sbase.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import java.time.format.DateTimeFormatter
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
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

/** The colour of what is in the bottle: `wine-card.tsx`. Deep in the dark theme, pale in the light one. */
private class WineLook(val top: Color, val bottom: Color, val edge: Color, val badge: Color, val badgeInk: Color, val badgeEdge: Color)

private fun look(top: Long, bottom: Long, edge: Long, badge: Long, badgeInk: Long, badgeEdge: Long) =
    WineLook(Color(top), Color(bottom), Color(edge), Color(badge), Color(badgeInk), Color(badgeEdge))

private val DARK_LOOKS = mapOf(
    "red" to look(0xFF2D0F16, 0xFF1A080D, 0xB35E1927, 0xFF5E1927, 0xFFFFCCD3, 0xFF852338),
    "white" to look(0xFF202712, 0xFF13190A, 0xB3495723, 0xFF495723, 0xFFFEE685, 0xFF677A31),
    "rose" to look(0xFF2E1320, 0xFF1C0A13, 0xB3662548, 0xFF662548, 0xFFFCCEE8, 0xFF8A3262),
    "sparkling" to look(0xFF2B220E, 0xFF181307, 0xB35E4B1C, 0xFF5E4B1C, 0xFFFEE685, 0xFF856A27),
    "dessert" to look(0xFF24112C, 0xFF14091A, 0xB3532264, 0xFF532264, 0xFFE9D4FF, 0xFF74308C),
)

private val LIGHT_LOOKS = mapOf(
    "red" to look(0xFFFDF1F3, 0xFFF8E2E7, 0xFFE4B4BF, 0xFFF4D3DA, 0xFF7A1D33, 0xFFD99AA8),
    "white" to look(0xFFF7F8E8, 0xFFEEF1D3, 0xFFCCD39A, 0xFFE5EABC, 0xFF46541A, 0xFFBCC67C),
    "rose" to look(0xFFFDF0F6, 0xFFF9E0EC, 0xFFE8B4CD, 0xFFF5D2E3, 0xFF7D2353, 0xFFDC9BBD),
    "sparkling" to look(0xFFFCF6E4, 0xFFF7ECC9, 0xFFE0CB8A, 0xFFF1E2AF, 0xFF5F4A0D, 0xFFD3B965),
    "dessert" to look(0xFFF7F0FB, 0xFFEEE0F6, 0xFFCFAEE0, 0xFFE6D0F1, 0xFF5B2170, 0xFFC193D6),
)

private fun lookOf(type: String, light: Boolean): WineLook = (if (light) LIGHT_LOOKS else DARK_LOOKS).let { it[type] ?: it.getValue("red") }

/** The colour of the rating. */
private fun accentOf(type: String): Color = when (type) {
    "white" -> Tw.yellow400
    "rose" -> Tw.pink400
    "sparkling" -> Tw.amber300
    "dessert" -> Tw.purple300
    else -> Tw.rose400
}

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
fun WinesScreen(startQuery: String = "", startType: String? = null) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val state by rememberDoc(RecipesDocs.wines)
    var query by rememberSaveable { mutableStateOf(startQuery) }
    var type by rememberSaveable { mutableStateOf(startType?.takeIf { it in WINE_TYPES }) }
    var sort by rememberSaveable { mutableStateOf(WineSort.Brand) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    SbScreen(t("Wines"), maxWidth = 1024.dp, actions = { SearchAction(query, { query = it }, t("recipes.searchWines")) }) { room ->
        PullRefresh(state.refreshing, { actions.refresh(RecipesDocs.wines) }) {
            Loaded(state, { actions.refresh(RecipesDocs.wines) }, skeleton = { ListSkeleton(4, 220.dp) }) { all ->
                val found = remember(all, query) { all.search(query) }
                val rows = remember(found, type, sort, descending) { found.filter { type == null || it.type == type }.sorted(sort, descending) }
                LazyVerticalStaggeredGrid(
                    StaggeredGridCells.Adaptive(280.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = room.calculateBottomPadding()),
                    verticalItemSpacing = 16.dp, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item("head", "head", StaggeredGridItemSpan.FullLine) {
                        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SbButton(t("New Wine"), { navigate("/recipes/wines/new") }, kind = ButtonKind.Primary, icon = Glyphs.Plus, compact = true)
                            CountText(if (rows.size == 1) t("recipes.wineCountOne") else t("recipes.wineCount", "count" to rows.size))
                        }
                    }
                    item("filters", "filters", StaggeredGridItemSpan.FullLine) {
                        // To the edges of the screen, as on the web.
                        Row(
                            Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterPill(t("All"), type == null) { type = null }
                            for (option in WINE_TYPES) FilterPill(t(option), option == type, found.count { it.type == option }) { type = option }
                        }
                    }
                    item("order", "order", StaggeredGridItemSpan.FullLine) {
                        SortRow(WineSort.entries.map { it to t(it.label) }, sort, descending, Modifier.padding(bottom = 8.dp)) { by, down ->
                            sort = by
                            descending = down
                        }
                    }
                    if (query.isNotBlank()) item("query", "query", StaggeredGridItemSpan.FullLine) { SearchedFor(query, { query = "" }) }
                    if (rows.isEmpty()) item("empty", "empty", StaggeredGridItemSpan.FullLine) { NoWines(query, type) { navigate("/recipes/wines/new") } }
                    items(rows, { it.wineId }, { "wine" }) { wine ->
                        WineCard(
                            wine, Modifier.animateItem(), onEdit = { navigate("/recipes/wines/${wine.wineId}/edit") },
                            onDelete = { actions.submit(RecipesChanges.deleteWine(wine.wineId)) },
                        ) { opened = wine.wineId }
                    }
                }
                all.firstOrNull { it.wineId == opened }?.let { WineSheet(it) { opened = null } }
            }
        }
    }
}

private fun Modifier.bleed(edge: Dp) = layout { measurable, constraints ->
    val extra = edge.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * extra, maxWidth = constraints.maxWidth + 2 * extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun NoWines(query: String, type: String?, onNew: () -> Unit) {
    val edge = Sb.colors.line.copy(alpha = 0.06f)
    val dash = with(LocalDensity.current) { PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) }
    Column(
        Modifier.fillMaxWidth().background(Sb.colors.surface.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .drawBehind { drawRoundRect(edge, cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dash)) }
            .padding(horizontal = 16.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier.size(56.dp).tap(shape = shape, scale = 0.95f, onTap = onNew).background(Tw.zinc800.copy(alpha = 0.8f)).border(1.dp, Sb.colors.line, shape)
                .clearAndSetSemantics { contentDescription = t("New Wine") },
            contentAlignment = Alignment.Center,
        ) { Text("🍷", style = Sb.type.heading.copy(fontSize = 24.sp)) }
        val text = when {
            query.isNotBlank() -> t("recipes.noWinesFound", "q" to query.trim())
            type != null -> t("recipes.noWinesOfType", "type" to t(type).lowercase())
            else -> t("No wines yet.")
        }
        Text(text, style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        SbButton(t("Add your first wine"), onNew, kind = ButtonKind.Primary)
    }
}

private val onCard: Color get() = Tw.white
private val cardDate = DateTimeFormatter.ofPattern("d-M-yyyy")

@Composable
private fun WineCard(wine: Wine, modifier: Modifier, onEdit: () -> Unit, onDelete: () -> Unit, onOpen: () -> Unit) {
    val light = Sb.colors.isLight
    val look = lookOf(wine.type, light)
    val accent = accentOf(wine.type)
    val shape = RoundedCornerShape(18.dp)
    val line = onCard.copy(alpha = 0.1f)
    Column(
        modifier.fillMaxWidth().tap(shape = shape, scale = 1f, label = t("recipes.rateAction"), onTap = onOpen)
            .background(Brush.linearGradient(listOf(look.top, look.bottom)), shape).border(1.dp, look.edge, shape).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
            Badge(t(wine.type), look.badge, look.badgeInk, edge = look.badgeEdge)
            Box(Modifier.weight(1f))
            WineActions(wine, onEdit, onDelete)
        }
        if (wine.imageUrl != null) SbImage(
            wine.imageUrl, wine.brand,
            Modifier.padding(bottom = 12.dp).fillMaxWidth().height(176.dp).background(if (light) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .border(1.dp, line, RoundedCornerShape(14.dp)).padding(6.dp),
            ContentScale.Fit,
        )
        Text(wine.brand, Modifier.padding(bottom = 4.dp), style = Sb.type.title.copy(fontFamily = Fonts.display, fontWeight = FontWeight.SemiBold, lineHeight = 1.25.em), color = onCard)
        Text(wine.variety, Modifier.padding(bottom = 8.dp), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = onCard.copy(alpha = 0.8f))
        FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            wine.vintage?.let { Fact { Text("📅 $it", style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = onCard.copy(alpha = 0.7f)) } }
            wine.countryRegion?.let { Fact { Text("📍 $it", style = Sb.type.small, color = onCard.copy(alpha = 0.7f)) } }
            wine.purchaseLocation?.let { Fact { Text("${placeIcon(it)} ${t(it)}", style = Sb.type.small, color = onCard.copy(alpha = 0.7f)) } }
            wine.rating?.let {
                Fact(0.3f, 0.8f) {
                    Icon(Glyphs.Star, null, Modifier.size(14.dp), tint = accent)
                    Text(ratingText(it), style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = accent)
                }
            }
        }
        if (!wine.notes.isNullOrBlank()) Text(
            "“${wine.notes}”",
            Modifier.padding(top = 8.dp).fillMaxWidth().background(if (light) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.25f), RoundedCornerShape(14.dp)).border(1.dp, line, RoundedCornerShape(14.dp)).padding(10.dp),
            style = Sb.type.small.copy(fontStyle = FontStyle.Italic, lineHeight = 1.625.em), color = onCard.copy(alpha = 0.8f),
        )
        Dates.day(wine.createdAt)?.let {
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(line))
            Text(cardDate.format(it), Modifier.padding(top = 8.dp), style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal, lineHeight = 1.5.em), color = onCard.copy(alpha = if (light) 0.7f else 0.5f))
        }
    }
}

@Composable
private fun Fact(shade: Float = 0.2f, paper: Float = 0.6f, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.background(if (Sb.colors.isLight) Color.White.copy(alpha = paper) else Color.Black.copy(alpha = shade), shape).border(1.dp, onCard.copy(alpha = 0.1f), shape).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** The bin first asks in its own place. */
@Composable
private fun WineActions(wine: Wine, onEdit: () -> Unit, onDelete: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SbIconButton(Glyphs.Edit, t("recipes.editWine", "name" to wine.brand), onEdit, tint = Tw.zinc300, size = 44.dp, iconSize = 16.dp)
        if (asking) {
            Box(
                Modifier.tap(scale = 1f, onTap = onDelete).background(Color(0xFFC10007)).height(44.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(t("Delete"), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Color.White) }
            SbIconButton(Lucide.X, t("Cancel"), { asking = false }, tint = Tw.zinc300, size = 44.dp, iconSize = 14.dp)
        } else SbIconButton(Glyphs.Trash, t("recipes.deleteWine", "name" to wine.brand), { asking = true }, tint = Tw.zinc300, size = 44.dp, iconSize = 16.dp)
    }
}

/** The label up close, and the rating to change at once. */
@Composable
private fun WineSheet(wine: Wine, onClose: () -> Unit) {
    val actions = rememberActions()
    SbSheet(onClose, title = wine.brand, caption = listOfNotNull(wine.variety, wine.vintage?.toString()).joinToString(" · ")) {
        if (wine.imageUrl != null) SbImage(
            wine.imageUrl, t("Label photo"),
            Modifier.fillMaxWidth().height(320.dp).background(Tw.black.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(8.dp), ContentScale.Fit,
        )
        RatingSliderField(wine.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rateWine(wine.wineId, it)) })
    }
}
