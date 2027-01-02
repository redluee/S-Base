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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.recipes.FullRecipe
import nl.sbase.recipes.Kitchen
import nl.sbase.recipes.RECIPE_STATUSES
import nl.sbase.recipes.Recipe
import nl.sbase.recipes.RecipeSort
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.flagOf
import nl.sbase.recipes.hasTime
import nl.sbase.recipes.search
import nl.sbase.recipes.searchSuggestions
import nl.sbase.recipes.sorted
import nl.sbase.recipes.timeText

/** The ingredients of every recipe, for searching. Gets what the phone does not have yet, so each recipe also opens offline. */
@Composable
private fun rememberDetails(rows: List<Recipe>?): Map<Long, FullRecipe> {
    val core = LocalCore.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val pending by core.store.pending.collectAsStateWithLifecycle()
    var details by remember { mutableStateOf(emptyMap<Long, FullRecipe>()) }
    LaunchedEffect(rows, online, pending.size) {
        if (rows == null) return@LaunchedEffect
        details = RecipesDocs.details(core.store, rows)
        if (!online || details.size == rows.size) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            for (doc in RecipesDocs.missingDetails(core.store)) if (core.store.refresh(doc)?.isOffline == true) break
        }
        details = RecipesDocs.details(core.store, rows)
    }
    return details
}

@Composable
fun RecipesScreen(startQuery: String = "", startStatus: String? = null) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val state by rememberDoc(RecipesDocs.recipes)
    val details = rememberDetails(state.data)
    var query by rememberSaveable { mutableStateOf(startQuery) }
    var status by rememberSaveable { mutableStateOf(startStatus?.takeIf { it in RECIPE_STATUSES }) }
    var sort by rememberSaveable { mutableStateOf(RecipeSort.Name) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = state.data.orEmpty()
    val found = remember(all, details, query) { all.search(query, details) }
    val rows = remember(found, status, sort, descending) { found.filter { status == null || it.status == status }.sorted(sort, descending) }
    val suggestions = remember(all, details, query) {
        searchSuggestions(query, all, details).map { text ->
            val isKitchen = all.any { it.kitchen.equals(text, ignoreCase = true) }
            Suggestion(text, t(if (isKitchen) "Kitchen" else "Ingredient")) { query = text }
        }
    }

    fun delete(recipe: Recipe) = confirm(t("Delete this recipe?"), t("recipes.deleteText", "name" to recipe.name)) {
        opened = null
        actions.submit(RecipesChanges.deleteRecipe(recipe.recipeId))
    }

    SbScreen(
        t("Taste tracker"), maxWidth = 896.dp,
        actions = { SearchAction(query, { query = it }, t("recipes.searchHint"), suggestions) },
    ) { room ->
        PullRefresh(state.refreshing, { actions.refresh(RecipesDocs.recipes) }) {
            Loaded(state, { actions.refresh(RecipesDocs.recipes) }, skeleton = { ListSkeleton(6, 88.dp) }) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 24.dp, bottom = room.calculateBottomPadding())) {
                    item("head", "head") {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            CountText(if (rows.size == 1) t("recipes.countOne") else t("recipes.count", "count" to rows.size), Modifier.weight(1f))
                            TintButton(t("Wines"), Glyphs.Wines, Tw.rose400, { navigate("/recipes/wines") })
                            SbButton(t("New Recipe"), { navigate("/recipes/new") }, kind = ButtonKind.Primary, icon = Glyphs.Plus, compact = true)
                        }
                    }
                    item("filters", "filters") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterPill(t("All"), status == null) { status = null }
                            for (option in RECIPE_STATUSES) FilterPill(t(option), option == status, found.count { it.status == option }) { status = option }
                        }
                    }
                    item("order", "order") {
                        SortRow(RecipeSort.entries.map { it to t(it.label) }, sort, descending, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) { by, down ->
                            sort = by
                            descending = down
                        }
                    }
                    if (query.isNotBlank()) item("query", "query") { SearchedFor(query, { query = "" }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) }
                    if (rows.isEmpty()) item("empty") { NoRecipes(query, status, { query = "" }) { navigate("/recipes/new") } }
                    items(rows, { it.recipeId }, { "recipe" }) { recipe ->
                        SwipeRow(
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).animateItem(),
                            toRight = SwipeAction(Glyphs.Star, Sb.colors.accent, t("recipes.rateAction"), leaves = false) { opened = recipe.recipeId },
                            toLeft = SwipeAction(Glyphs.Trash, Sb.colors.danger, t("app.delete"), leaves = false) { delete(recipe) },
                        ) { RecipeCard(recipe, { opened = recipe.recipeId }) { navigate("/recipes/${recipe.recipeId}") } }
                    }
                }
                val recipe = all.firstOrNull { it.recipeId == opened }
                if (recipe != null) QuickSheet(recipe, { opened = null }, { delete(recipe) })
            }
        }
    }
}

@Composable
internal fun CountText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun NoRecipes(query: String, status: String?, onClear: () -> Unit, onNew: () -> Unit) {
    val text = when {
        query.isNotBlank() -> t("No recipes found for \"{q}\".", "q" to query.trim())
        status != null -> t("No recipes with status \"{status}\".", "status" to t(status))
        else -> t("No recipes yet.")
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(48.dp).tap(label = t("New Recipe"), shape = RoundedCornerShape(14.dp), scale = 0.95f, onTap = onNew)
                .background(Tw.zinc800).semantics { contentDescription = t("New Recipe") },
            contentAlignment = Alignment.Center,
        ) { Icon(Glyphs.Plus, null, Modifier.size(24.dp), tint = Tw.zinc500) }
        Text(text, style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        if (query.isNotBlank()) LinkText(t("Clear search"), onClear) else SbButton(t("Create your first recipe"), onNew, kind = ButtonKind.Primary, compact = true)
    }
}

@Composable
private fun RecipeCard(recipe: Recipe, onLongPress: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Column(
        Modifier.fillMaxWidth().tap(shape = shape, onLongPress = onLongPress, scale = 0.99f, onTap = onClick).background(Sb.colors.surface)
            .border(1.dp, Sb.colors.cardEdge.compositeOver(Sb.colors.background), shape).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(recipe.name, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!recipe.description.isNullOrBlank()) {
                    Text(recipe.description, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            StatusBadge(recipe.status, small = true)
        }
        Row(Modifier.heightIn(min = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            recipe.rating?.let { RatingLabel(it) }
            if (recipe.hasTime()) TimeLabel(recipe.cookingTime!!, Sb.type.small, 12.dp)
            flagOf(recipe.kitchen)?.let { Text(it, Modifier.clearAndSetSemantics { contentDescription = recipe.kitchen.orEmpty() }, style = Sb.type.title.copy(lineHeight = 1.em)) }
        }
    }
}

@Composable
internal fun TimeLabel(minutes: Double, style: TextStyle, size: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Glyphs.Clock, null, Modifier.size(size), tint = Sb.colors.muted)
        Text(timeText(minutes), style = style, color = Sb.colors.muted, maxLines = 1)
    }
}

/** What is done most after a meal, without opening the recipe. */
@Composable
private fun QuickSheet(recipe: Recipe, onClose: () -> Unit, onDelete: () -> Unit) {
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    SbSheet(onClose, title = recipe.name) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(t("Rating"))
            RatingPicker(recipe.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rating(recipe.recipeId, it)) })
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(t("Status"))
            StatusChoices(recipe.status, { actions.submit(RecipesChanges.status(recipe.recipeId, it)) })
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("Edit"), {
                close()
                navigate("/recipes/${recipe.recipeId}/edit")
            }, kind = ButtonKind.Outline, compact = true)
            DeleteButton {
                close()
                onDelete()
            }
        }
    }
}

/** Outline, with the text in red. */
@Composable
internal fun DeleteButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    Box(
        Modifier.tap(shape = shape, scale = 1f, onTap = onClick).background(Sb.colors.inset).border(1.dp, Sb.colors.field, shape)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(t("Delete"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em), color = Sb.colors.danger) }
}
