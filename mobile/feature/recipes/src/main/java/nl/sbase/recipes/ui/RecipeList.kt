package nl.sbase.recipes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChefHat
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.recipes.FullRecipe
import nl.sbase.recipes.RECIPE_STATUSES
import nl.sbase.recipes.Recipe
import nl.sbase.recipes.RecipeSort
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.hasTime
import nl.sbase.recipes.ratingText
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
internal fun RecipeList(room: PaddingValues, startQuery: String, startStatus: String?) {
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

    fun delete(recipe: Recipe) = confirm(t("Delete this recipe?"), t("recipes.deleteText", "name" to recipe.name)) {
        opened = null
        actions.submit(RecipesChanges.deleteRecipe(recipe.recipeId))
    }

    PullRefresh(state.refreshing, { actions.refresh(RecipesDocs.recipes) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(state, { actions.refresh(RecipesDocs.recipes) }) { all ->
            val found = remember(all, details, query) { all.search(query, details) }
            val rows = remember(found, status, sort, descending) { found.filter { status == null || it.status == status }.sorted(sort, descending) }
            val suggestions = remember(all, details, query) { searchSuggestions(query, all, details) }
            LazyColumn(
                Modifier.fillMaxWidth().fillMaxHeight(),
                contentPadding = PaddingValues(bottom = room.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("search", "search") { SearchField(query, { query = it }, t("recipes.searchHint"), Modifier.padding(horizontal = 16.dp)) }
                if (suggestions.isNotEmpty()) item("suggestions", "chips") {
                    ChipRow(Modifier.animateItem()) { for (text in suggestions) SbChip(text, false, { query = text }) }
                }
                item("filters", "chips") {
                    ChipRow {
                        SbChip("${t("All")} ${found.size}", status == null, { status = null })
                        for (option in RECIPE_STATUSES) {
                            val count = found.count { it.status == option }
                            if (count > 0 || option == status) SbChip("${t(option)} $count", option == status, { status = option.takeIf { it != status } }, color = statusColor(option))
                        }
                    }
                }
                if (rows.isEmpty()) item("empty") {
                    NoRecipes(query, status, Modifier.animateItem(), { query = "" }) { navigate("/recipes/new") }
                } else item("order", "order") {
                    CountAndOrder(
                        if (rows.size == 1) t("recipes.countOne") else t("recipes.count", "count" to rows.size),
                        sort, descending, RecipeSort.entries.map { it to t(it.label) }, Modifier.padding(horizontal = 16.dp),
                    ) { by, down ->
                        // A rating is mostly looked at from the best down.
                        descending = if (by != sort) by == RecipeSort.Rating else down
                        sort = by
                    }
                }
                items(rows, { it.recipeId }, { "recipe" }) { recipe ->
                    SwipeRow(
                        Modifier.padding(horizontal = 16.dp).animateItem(),
                        toRight = SwipeAction(Lucide.Star, Sb.colors.accent, t("recipes.rateAction"), leaves = false) { opened = recipe.recipeId },
                        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("app.delete"), leaves = false) { delete(recipe) },
                    ) { RecipeCard(recipe, { opened = recipe.recipeId }) { navigate("/recipes/${recipe.recipeId}") } }
                }
            }
            val recipe = all.firstOrNull { it.recipeId == opened }
            if (recipe != null) QuickSheet(recipe, { opened = null }, { delete(recipe) })
        }
    }
}

@Composable
private fun NoRecipes(query: String, status: String?, modifier: Modifier, onClear: () -> Unit, onNew: () -> Unit) {
    val text = when {
        query.isNotBlank() -> t("No recipes found for \"{q}\".", "q" to query.trim())
        status != null -> t("No recipes with status \"{status}\".", "status" to t(status))
        else -> t("No recipes yet.")
    }
    EmptyState(text, modifier, icon = Lucide.ChefHat) {
        if (query.isNotBlank()) SbButton(t("Clear search"), onClear)
        else if (status == null) SbButton(t("Create your first recipe"), onNew, kind = ButtonKind.Primary, icon = Lucide.Plus)
    }
}

@Composable
private fun RecipeCard(recipe: Recipe, onLongPress: () -> Unit, onClick: () -> Unit) {
    SbCard(onClick = onClick, onLongPress = onLongPress, padding = PaddingValues(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            KitchenTile(recipe.kitchen)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(recipe.name, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!recipe.description.isNullOrBlank()) {
                    Text(recipe.description, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(recipe.status)
                    recipe.rating?.let { RatingLabel(ratingText(it)) }
                    if (recipe.hasTime()) Text(timeText(recipe.cookingTime!!), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
                }
            }
        }
    }
}

/** What is done most after a meal, without opening the recipe. */
@Composable
private fun QuickSheet(recipe: Recipe, onClose: () -> Unit, onDelete: () -> Unit) {
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    SbSheet(onClose, title = recipe.name) { close ->
        FieldTitle(t("Rating"))
        RatingBar(recipe.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rating(recipe.recipeId, it)) })
        FieldTitle(t("Status"))
        StatusChips(recipe.status, { actions.submit(RecipesChanges.status(recipe.recipeId, it)) })
        Column {
            SbRow(t("app.edit"), leading = { SheetIcon(Lucide.Pencil) }, onClick = {
                close()
                navigate("/recipes/${recipe.recipeId}/edit")
            })
            SbRow(t("app.delete"), leading = { SheetIcon(Lucide.Trash2) }, onClick = onDelete)
        }
    }
}

@Composable
internal fun SheetIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) =
    androidx.compose.material3.Icon(icon, null, Modifier, tint = Sb.colors.muted)
