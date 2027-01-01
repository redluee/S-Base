package nl.sbase.recipes.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Timer
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.FullRecipe
import nl.sbase.recipes.RecipeIngredient
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.StepTimer
import nl.sbase.recipes.amountText
import nl.sbase.recipes.ingredientsIn
import nl.sbase.recipes.timersIn

/** One thing at a time, readable from the other side of the counter. The screen stays on. */
@Composable
fun CookScreen(id: Long) {
    val view = LocalView.current
    val actions = rememberActions()
    val state = rememberRecipe(id)
    var asked by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    SbScreen(
        state.data?.name.orEmpty(),
        actions = {
            if (!state.data?.ingredients.isNullOrEmpty()) SbIconButton(Lucide.ListChecks, t("Ingredients"), { asked = true })
        },
        bottom = {},
    ) {
        Loaded(state, { actions.refresh(RecipesDocs.recipe(id)) }) { recipe ->
            var done by rememberSaveable { mutableStateOf(emptyList<Int>()) }
            val toggle = { index: Int -> done = if (index in done) done - index else done + index }
            CookPages(recipe, done, toggle)
            if (asked) SbSheet({ asked = false }, title = t("Ingredients")) { Checklist(recipe.ingredients, done, toggle) }
        }
    }
}

@Composable
private fun CookPages(recipe: FullRecipe, done: List<Int>, onToggle: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val back = LocalBack.current
    val calm = Sb.reducedMotion
    val first = if (recipe.ingredients.isEmpty()) 0 else 1
    val count = first + recipe.steps.size + 1
    val pager = rememberPagerState { count }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { haptics.tick() } }
    fun go(page: Int) {
        scope.launch { if (calm) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
    }
    val page = pager.currentPage
    Column(Modifier.fillMaxSize()) {
        ProgressBar((page + 1f) / count, Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(4.dp))
        HorizontalPager(pager, Modifier.weight(1f), key = { it }) { shown ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when {
                    shown < first -> {
                        Text(t("recipes.getReady"), Modifier.semantics { heading() }, style = Sb.type.display)
                        Checklist(recipe.ingredients, done, onToggle)
                    }
                    shown < count - 1 -> StepPage(recipe, shown - first)
                    else -> LastPage(recipe)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            SbIconButton(Lucide.ChevronLeft, t("recipes.previousStep"), { go(page - 1) }, enabled = page > 0, fill = Sb.colors.raised, size = 60.dp, iconSize = 28.dp)
            val last = page == count - 1
            SbButton(
                when {
                    last -> t("recipes.done")
                    page == count - 2 -> t("recipes.finish")
                    page < first -> t("recipes.start")
                    else -> t("recipes.nextStep")
                },
                { if (last) back() else go(page + 1) }, Modifier.weight(1f).heightIn(min = 60.dp), ButtonKind.Primary,
            )
        }
    }
}

@Composable
private fun StepPage(recipe: FullRecipe, index: Int) {
    val step = recipe.steps[index].description
    val used = remember(step, recipe.ingredients) { ingredientsIn(step, recipe.ingredients) }
    val timers = remember(step) { timersIn(step) }
    val context = LocalContext.current
    val notices = LocalNotices.current
    Text(t("recipes.stepOf", "step" to index + 1, "count" to recipe.steps.size), style = Sb.type.title, color = Sb.colors.accent)
    val size = if (step.length > 220) 22.sp else 27.sp
    Text(step, style = Sb.type.heading.copy(fontSize = size, lineHeight = size * 1.35f, fontWeight = Sb.type.text.fontWeight))
    if (used.isNotEmpty()) Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        used.forEachIndexed { at, ingredient ->
            if (at > 0) HairLine()
            IngredientLine(ingredient, large = true)
        }
    }
    if (timers.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (timer in timers) SbButton(
            t("recipes.startTimer", "time" to timer.text),
            {
                if (startTimer(context, timer, recipe.name)) notices.say(t("recipes.timerStarted", "time" to timer.text))
                else notices.error(t("recipes.noTimer"))
            },
            icon = Lucide.Timer,
        )
    }
}

/** The timer of the phone, so it also rings when the app is closed. */
private fun startTimer(context: Context, timer: StepTimer, name: String): Boolean = try {
    context.startActivity(
        Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, timer.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, name)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
private fun Checklist(ingredients: List<RecipeIngredient>, done: List<Int>, onToggle: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Column {
        ingredients.forEachIndexed { index, ingredient ->
            val checked = index in done
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Checkbox) {
                    haptics.tick()
                    onToggle(index)
                }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckMark(checked)
                Column(Modifier.weight(1f).alpha(if (checked) 0.5f else 1f)) {
                    Text(
                        ingredient.name + if (ingredient.isOptional) " (${t("optional")})" else "",
                        style = Sb.type.heading.copy(fontWeight = Sb.type.text.fontWeight), textDecoration = if (checked) TextDecoration.LineThrough else null,
                    )
                }
                Text(ingredient.amountText(), Modifier.alpha(if (checked) 0.5f else 1f), style = Sb.type.heading, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(if (checked) Sb.colors.accent else Sb.colors.raised),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Sb.colors.onAccent) }
}

@Composable
private fun LastPage(recipe: FullRecipe) {
    val actions = rememberActions()
    Text(t("recipes.enjoy"), Modifier.semantics { heading() }, style = Sb.type.display)
    Text(t("recipes.howWasIt"), style = Sb.type.text, color = Sb.colors.muted)
    RatingBar(recipe.rating?.let { Math.round(it).toInt() }, { actions.submit(RecipesChanges.rating(recipe.recipeId, it)) })
    StatusChips(recipe.status, { actions.submit(RecipesChanges.status(recipe.recipeId, it)) })
}
