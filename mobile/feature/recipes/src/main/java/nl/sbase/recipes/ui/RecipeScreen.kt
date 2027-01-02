package nl.sbase.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChefHat
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.CookingPot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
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
import nl.sbase.recipes.shareText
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
    val back = LocalBack.current
    val actions = rememberActions()
    val state = rememberRecipe(id)
    val recipe = state.data
    val refresh = { actions.refresh(RecipesDocs.recipe(core.store.currentId(id))) }
    val gone = state.error?.status == 404
    SbScreen(
        t("Taste tracker"), maxWidth = 896.dp,
        actions = {
            if (recipe != null && !gone) {
                SbIconButton(Lucide.Share2, t("app.share"), { core.files.shareText(context, recipe.shareText()) }, tint = Sb.colors.muted, iconSize = 18.dp)
            }
        },
    ) { room ->
        if (gone) return@SbScreen EmptyState(t("recipes.notFound"), icon = Lucide.ChefHat) { SbButton(t("app.back"), back) }
        PullRefresh(state.refreshing, refresh) {
            Loaded(state, refresh) { shown ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 24.dp).padding(room)) { RecipeBody(shown) }
            }
        }
    }
}

private val relaxed = 1.625.em

@Composable
private fun RecipeBody(recipe: FullRecipe) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val body = Sb.type.title.copy(fontWeight = FontWeight.Normal, lineHeight = relaxed)
    Text(recipe.name, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Sb.type.display.copy(fontSize = 30.sp, lineHeight = 1.2.em))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        StatusBadge(recipe.status)
        if (recipe.row().hasTime()) TimeLabel(recipe.cookingTime!!, Sb.type.text, 14.dp)
        if (!recipe.kitchen.isNullOrBlank()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            flagOf(recipe.kitchen)?.let { Text(it, Modifier.clearAndSetSemantics { }, style = Sb.type.heading.copy(fontSize = 18.sp)) }
            Text(recipe.kitchen, style = Sb.type.text, color = Sb.colors.muted)
        }
    }
    FlowRow(Modifier.padding(top = 16.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("Edit"), { navigate("/recipes/${recipe.recipeId}/edit") }, kind = ButtonKind.Outline, compact = true)
        DeleteButton {
            confirm(t("Delete this recipe?"), t("recipes.deleteText", "name" to recipe.name)) {
                actions.submit(RecipesChanges.deleteRecipe(recipe.recipeId))
                back()
            }
        }
        if (recipe.steps.isNotEmpty() || recipe.ingredients.isNotEmpty()) {
            TintButton(t("recipes.startCooking"), Lucide.CookingPot, Sb.colors.accent, { navigate("/recipes/${recipe.recipeId}/cook") })
        }
    }
    if (!recipe.description.isNullOrBlank()) SelectionContainer(Modifier.padding(bottom = 32.dp)) { Text(recipe.description, style = body) }
    SectionLabel(t("Rating"), Modifier.padding(bottom = 12.dp))
    RatingPicker(recipe.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rating(recipe.recipeId, it)) }, Modifier.padding(bottom = 32.dp))
    SectionLabel(t("Status"), Modifier.padding(bottom = 12.dp))
    StatusChoices(recipe.status, { actions.submit(RecipesChanges.status(recipe.recipeId, it)) }, Modifier.padding(bottom = 32.dp))
    if (recipe.ingredients.isEmpty()) Text(t("No ingredients listed."), Modifier.padding(bottom = 32.dp), style = Sb.type.text, color = Sb.colors.muted)
    else IngredientTable(recipe.ingredients, Modifier.padding(bottom = 32.dp))
    if (recipe.steps.isNotEmpty()) {
        SectionLabel(t("Steps"), Modifier.padding(bottom = 12.dp))
        Column(Modifier.padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            recipe.steps.forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepNumber(index + 1, 32.dp)
                    SelectionContainer(Modifier.weight(1f).padding(top = 4.dp)) { Text(step.description, style = body) }
                }
            }
        }
    }
}

@Composable
internal fun StepNumber(number: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).border(2.dp, Sb.colors.accent, CircleShape), contentAlignment = Alignment.Center) {
        Text("$number", style = (if (size < 30.dp) Sb.type.small else Sb.type.text).copy(fontWeight = FontWeight.Bold), color = Sb.colors.accent, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun IngredientTable(ingredients: List<RecipeIngredient>, modifier: Modifier) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Column(modifier.fillMaxWidth().clip(shape).border(1.dp, Sb.colors.line, shape)) {
        TableRow(Modifier.background(Sb.colors.accent.copy(alpha = 0.2f)), t("Ingredients"), t("Quantity"), t("Unit"), Sb.colors.text, Sb.colors.text)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.accent))
        ingredients.forEachIndexed { index, ingredient ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.line.copy(alpha = 0.05f)))
            TableRow(
                Modifier.alpha(if (ingredient.isOptional) 0.6f else 1f), ingredient.name, amount(ingredient.quantity), unitText(ingredient.unit),
                Sb.colors.text, Sb.colors.muted, ingredient.isOptional,
            )
        }
    }
}

@Composable
private fun TableRow(modifier: Modifier, name: String, amount: String, unit: String, ink: Color, unitInk: Color, isOptional: Boolean = false) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1.45f).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f, fill = false), style = Sb.type.text, color = ink)
            if (isOptional) Icon(Lucide.CircleDashed, t("Optional"), Modifier.size(14.dp), tint = Sb.colors.muted)
        }
        Text(amount, Modifier.weight(1.2f).padding(vertical = 12.dp), style = Sb.type.text, color = ink, textAlign = TextAlign.End)
        Text(unit, Modifier.weight(0.9f).padding(12.dp), style = Sb.type.text, color = unitInk, textAlign = TextAlign.End)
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
