package nl.sbase.recipes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChefHat
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CookingPot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDocById
import nl.sbase.recipes.FullRecipe
import nl.sbase.recipes.RecipeIngredient
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.amount
import nl.sbase.recipes.flagOf
import nl.sbase.recipes.hasTime
import nl.sbase.recipes.ratingText
import nl.sbase.recipes.shareText
import nl.sbase.recipes.timeText
import nl.sbase.recipes.unitText

/** A recipe that stays on screen while a new one gets its real id from the server. */
@Composable
internal fun rememberRecipe(id: Long): DocState<FullRecipe> {
    val state by rememberDocById(id, RecipesDocs::recipe)
    var last by remember(id) { mutableStateOf<FullRecipe?>(null) }
    state.data?.let { last = it }
    return if (state.data == null && last != null && state.error == null) state.copy(data = last, loaded = true) else state
}

@Composable
fun RecipeScreen(id: Long) {
    val core = LocalCore.current
    val context = LocalContext.current
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val state = rememberRecipe(id)
    val recipe = state.data
    val refresh = { actions.refresh(RecipesDocs.recipe(core.store.currentId(id))) }
    val gone = state.error?.status == 404
    SbScreen(
        "",
        actions = {
            if (recipe != null && !gone) {
                SbIconButton(Lucide.Pencil, t("app.edit"), { navigate("/recipes/${recipe.recipeId}/edit") })
                OverflowMenu(
                    listOf(
                        MenuItem(t("app.share"), Lucide.Share2) { core.files.shareText(context, recipe.shareText()) },
                        MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                            confirm(t("Delete this recipe?"), t("recipes.deleteText", "name" to recipe.name)) {
                                actions.submit(RecipesChanges.deleteRecipe(recipe.recipeId))
                                back()
                            }
                        },
                    ),
                )
            }
        },
        fab = if (gone || recipe == null || (recipe.steps.isEmpty() && recipe.ingredients.isEmpty())) null else ({
            SbButton(t("recipes.startCooking"), { navigate("/recipes/${recipe.recipeId}/cook") }, Modifier.heightIn(min = 56.dp), ButtonKind.Primary, Lucide.CookingPot)
        }),
    ) { room ->
        if (gone) return@SbScreen EmptyState(t("recipes.notFound"), icon = Lucide.ChefHat) { SbButton(t("app.back"), back) }
        PullRefresh(state.refreshing, refresh) {
            Loaded(state, refresh) { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(room),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) { RecipeBody(shown) }
            }
        }
    }
}

@Composable
private fun RecipeBody(recipe: FullRecipe) {
    val actions = rememberActions()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(recipe.name, Modifier.semantics { heading() }, style = Sb.type.display)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            StatusPill(recipe.status)
            recipe.rating?.let { RatingLabel(ratingText(it)) }
            if (recipe.row().hasTime()) Fact(timeText(recipe.cookingTime!!)) { Icon(Lucide.Clock, null, Modifier.size(16.dp), tint = Sb.colors.muted) }
            if (!recipe.kitchen.isNullOrBlank()) Fact(recipe.kitchen) { flagOf(recipe.kitchen)?.let { Text(it, style = Sb.type.title) } }
        }
        if (!recipe.description.isNullOrBlank()) SelectionContainer { Text(recipe.description, style = Sb.type.text, color = Sb.colors.text) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockTitle(t("Ingredients"))
        if (recipe.ingredients.isEmpty()) Text(t("No ingredients listed."), style = Sb.type.text, color = Sb.colors.muted)
        else SbCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            recipe.ingredients.forEachIndexed { index, ingredient ->
                if (index > 0) HairLine()
                IngredientLine(ingredient)
            }
        }
    }
    if (recipe.steps.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BlockTitle(t("Steps"))
        recipe.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("${index + 1}", Modifier.widthIn(min = 20.dp), style = Sb.type.number.copy(fontSize = Sb.type.heading.fontSize), color = Sb.colors.accent, textAlign = TextAlign.Center)
                SelectionContainer(Modifier.weight(1f)) { Text(step.description, style = Sb.type.text) }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldTitle(t("Rating"))
        RatingBar(recipe.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rating(recipe.recipeId, it)) })
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FieldTitle(t("Status"))
        StatusChips(recipe.status, { actions.submit(RecipesChanges.status(recipe.recipeId, it)) })
    }
}

@Composable
private fun BlockTitle(text: String) = Text(text, Modifier.semantics { heading() }, style = Sb.type.heading)

@Composable
private fun Fact(text: String, leading: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        leading()
        Text(text, style = Sb.type.text, color = Sb.colors.muted)
    }
}

/** "400 gr  Penne": the amounts line up, so they can be read while weighing. */
@Composable
internal fun IngredientLine(ingredient: RecipeIngredient, modifier: Modifier = Modifier, large: Boolean = false) {
    val style = if (large) Sb.type.heading.copy(fontWeight = Sb.type.text.fontWeight) else Sb.type.text
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp).alpha(if (ingredient.isOptional) 0.7f else 1f),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.widthIn(min = if (large) 104.dp else 84.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(amount(ingredient.quantity), style = style.copy(fontFeatureSettings = "tnum", fontWeight = Sb.type.title.fontWeight))
            Text(unitText(ingredient.unit), style = style, color = Sb.colors.muted)
        }
        Text(ingredient.name, Modifier.weight(1f), style = style)
        if (ingredient.isOptional) {
            Icon(Lucide.CircleDashed, null, Modifier.size(16.dp), tint = Sb.colors.muted)
            Text(t("optional"), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}
