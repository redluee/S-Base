package nl.sbase.recipes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import java.util.UUID
import kotlinx.coroutines.launch
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.recipes.IngredientRow
import nl.sbase.recipes.RecipeForm
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.StepRow
import nl.sbase.recipes.flagOf
import nl.sbase.recipes.jsonSaver
import nl.sbase.recipes.moved
import nl.sbase.recipes.toForm
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun NewRecipeScreen(sharedText: String = "") {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var base by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(RecipeForm()) }
    var form by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(RecipeForm()) }
    var importing by rememberSaveable { mutableStateOf(sharedText.isNotBlank()) }
    var imported by rememberSaveable { mutableStateOf(false) }
    FormFrame(
        t("New Recipe"), t("Create Recipe"), form, { form = it }, isChanged = form != base || imported,
        head = {
            ImportCard(imported) { importing = true }
        },
    ) {
        val id = Ids.next()
        actions.submit(RecipesChanges.createRecipe(id, form.fields()))
        back()
        navigate("/recipes/$id")
    }
    if (importing) ImportSheet(sharedText, { importing = false }) { draft, close ->
        val fill = {
            base = draft.toForm()
            form = base
            imported = true
            close()
        }
        if (form != base) confirm(t("recipes.importReplaceTitle"), t("recipes.importReplaceText"), t("recipes.importReplaceConfirm"), action = fill) else fill()
    }
}

@Composable
private fun ImportCard(imported: Boolean, onOpen: () -> Unit) {
    SbCard(onClick = onOpen) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Sparkles, null, Modifier.size(20.dp), tint = Sb.colors.accent)
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(if (imported) t("Recipe filled in. Check it and save.") else t("Import with AI"), style = Sb.type.title)
                Text(if (imported) t("Import another") else t("recipes.importHint"), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}

@Composable
fun EditRecipeScreen(id: Long) {
    val back = LocalBack.current
    val actions = rememberActions()
    val state = rememberRecipe(id)
    val recipe = state.data
    if (recipe == null) return SbScreen(t("Edit Recipe")) {
        Loaded(state, { actions.refresh(RecipesDocs.recipe(id)) }) {}
    }
    var base by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(recipe.toForm()) }
    var form by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(base) }
    LaunchedEffect(recipe) {
        // A newer version only replaces the form while nothing was typed.
        val fresh = recipe.toForm()
        if (form == base && fresh != base) {
            base = fresh
            form = fresh
        }
    }
    FormFrame(t("Edit Recipe"), t("Save Changes"), form, { form = it }, isChanged = form != base) {
        val fields = form.changesSince(base)
        if (fields.isNotEmpty()) actions.submit(RecipesChanges.updateRecipe(recipe.recipeId, fields))
        back()
    }
}

/** Asks before a form with something in it is left. Gives the action for the back button. */
@Composable
internal fun rememberLeave(isChanged: Boolean): () -> Unit {
    val back = LocalBack.current
    val confirm = rememberConfirm()
    val leave = { confirm(t("app.discardTitle"), t("app.discardText"), t("app.discard"), action = back) }
    BackHandler(isChanged, leave)
    return if (isChanged) leave else back
}

@Composable
private fun FormFrame(
    title: String,
    button: String,
    form: RecipeForm,
    onChange: (RecipeForm) -> Unit,
    isChanged: Boolean,
    head: (@Composable () -> Unit)? = null,
    onSave: () -> Unit,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var checked by rememberSaveable { mutableStateOf(false) }
    val problems = if (checked) form.problems() else emptyMap()
    // The card of the import sits above the first section.
    val before = if (head == null) 0 else 1
    SbScreen(
        title, onBack = rememberLeave(isChanged),
        bottom = {
            SaveBar(button) {
                val found = form.problems()
                checked = true
                if (found.isEmpty()) {
                    haptics.confirm()
                    onSave()
                } else {
                    haptics.reject()
                    val row = form.ingredients.indexOfFirst { it.id == found.keys.first() }
                    scope.launch { list.animateScrollToItem(if (row < 0) 0 else before + INGREDIENTS_AT + row) }
                }
            }
        },
    ) { RecipeFields(form, onChange, problems, list, head) }
}

/** Items before the first ingredient: the basics, the details and the title of the ingredients. */
private const val INGREDIENTS_AT = 3

@Composable
private fun RecipeFields(
    form: RecipeForm,
    onChange: (RecipeForm) -> Unit,
    problems: Map<String, String>,
    list: androidx.compose.foundation.lazy.LazyListState,
    head: (@Composable () -> Unit)?,
) {
    val haptics = rememberHaptics()
    val now by rememberUpdatedState(form)
    val change by rememberUpdatedState(onChange)
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var newStep by remember { mutableStateOf<String?>(null) }
    val drag = rememberReorderableLazyListState(list) { from, to ->
        val ingredients = now.ingredients.map { it.id }
        val steps = now.steps.map { it.id }
        when {
            from.key in ingredients && to.key in ingredients ->
                change(now.copy(ingredients = now.ingredients.moved(ingredients.indexOf(from.key), ingredients.indexOf(to.key))))
            from.key in steps && to.key in steps -> change(now.copy(steps = now.steps.moved(steps.indexOf(from.key), steps.indexOf(to.key))))
            else -> return@rememberReorderableLazyListState
        }
        haptics.tick()
    }
    fun addStep(after: Int) {
        val step = StepRow(UUID.randomUUID().toString())
        newStep = step.id
        change(now.copy(steps = now.steps.toMutableList().apply { add((after + 1).coerceAtMost(size), step) }))
    }
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (head != null) item("head") { head() }
        item("basics") { Basics(form, onChange, problems["name"], problems["cookingTime"]) }
        item("details") { Judgement(form, onChange) }
        item("ingredientsTitle") { SectionHead(t("Ingredients"), form.ingredients.size) }
        itemsIndexed(form.ingredients, { _, row -> row.id }, { _, _ -> "ingredient" }) { index, row ->
            ReorderableItem(drag, row.id) { dragging ->
                IngredientItem(
                    row, problems[row.id], dragging,
                    handle = Modifier.draggableHandle(onDragStarted = { haptics.lift() }),
                    onMove = { by -> change(now.copy(ingredients = now.ingredients.moved(index, index + by))) },
                    onRemove = { change(now.copy(ingredients = now.ingredients - row)) },
                ) { editing = row.id }
            }
        }
        item("addIngredient") { AddButton(t("Add ingredient")) { editing = NEW } }
        item("stepsTitle") { SectionHead(t("Steps"), form.steps.size) }
        itemsIndexed(form.steps, { _, row -> row.id }, { _, _ -> "step" }) { index, row ->
            ReorderableItem(drag, row.id) { dragging ->
                StepItem(
                    index, row, dragging, takesFocus = newStep == row.id, onFocused = { newStep = null },
                    handle = Modifier.draggableHandle(onDragStarted = { haptics.lift() }),
                    onMove = { by -> change(now.copy(steps = now.steps.moved(index, index + by))) },
                    onRemove = { change(now.copy(steps = now.steps.filter { it.id != row.id })) },
                    onNext = { addStep(index) },
                ) { text -> change(now.copy(steps = now.steps.map { if (it.id == row.id) it.copy(description = text) else it })) }
            }
        }
        item("addStep") { AddButton(t("Add step")) { addStep(form.steps.lastIndex) } }
    }
    when (val id = editing) {
        null -> Unit
        else -> {
            val row = form.ingredients.firstOrNull { it.id == id }
            IngredientSheet(
                row, form.ingredients.filter { it.id != id }.map { it.name.trim() }, { editing = null },
                onRemove = row?.let { { change(now.copy(ingredients = now.ingredients.filter { it.id != id })) } },
            ) { saved ->
                change(
                    now.copy(
                        ingredients = if (row == null) now.ingredients + saved.copy(id = UUID.randomUUID().toString())
                        else now.ingredients.map { if (it.id == id) saved.copy(id = id) else it },
                    ),
                )
            }
        }
    }
}

private const val NEW = "new"

@Composable
private fun SectionHead(text: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Sb.type.heading)
        if (count > 0) Text("$count", style = Sb.type.small, color = Sb.colors.muted)
    }
}

@Composable
private fun AddButton(text: String, onClick: () -> Unit) =
    SbButton(text, onClick, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Plus)

@Composable
private fun Basics(form: RecipeForm, onChange: (RecipeForm) -> Unit, nameError: String?, timeError: String?) {
    val details = remember { FocusRequester() }
    var picking by rememberSaveable { mutableStateOf(false) }
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SbField(
            form.name, { onChange(form.copy(name = it)) }, t("Name"), placeholder = t("e.g. Grilled Chicken with Salsa"), error = nameError,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )
        SbField(
            form.description, { onChange(form.copy(description = it)) }, t("Description"), Modifier.focusRequester(details),
            placeholder = t("A brief description of the dish..."), singleLine = false, minLines = 2,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbField(
                form.cookingTime, { text -> onChange(form.copy(cookingTime = text.filter(Char::isDigit).take(4))) }, t("recipes.time"),
                Modifier.weight(1f), placeholder = "30", suffix = "min", error = timeError,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
            Box(Modifier.weight(1.3f)) {
                SbField(
                    form.kitchen, {}, t("Kitchen"), readOnly = true,
                    leading = flagOf(form.kitchen)?.let { { Text(it, style = Sb.type.heading) } },
                    trailing = { Icon(Lucide.ChevronDown, null, Modifier.size(18.dp), tint = Sb.colors.muted) },
                )
                Box(Modifier.matchParentSize().tap(label = t("Kitchen")) { picking = true })
            }
        }
    }
    if (picking) KitchenSheet(form.kitchen, { picking = false }) { onChange(form.copy(kitchen = it)) }
}

@Composable
private fun Judgement(form: RecipeForm, onChange: (RecipeForm) -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldTitle(t("Status"))
        StatusChips(form.status, { onChange(form.copy(status = it)) })
        FieldTitle(t("Rating"), Modifier.padding(top = 8.dp))
        RatingBar(form.rating, { onChange(form.copy(rating = it)) })
    }
}
