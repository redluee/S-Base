package nl.sbase.recipes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.KITCHENS
import nl.sbase.recipes.Kitchen
import nl.sbase.recipes.RecipeForm
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.fields
import nl.sbase.recipes.flagOf
import nl.sbase.recipes.jsonSaver
import nl.sbase.recipes.mostUsed
import nl.sbase.recipes.searchText
import nl.sbase.recipes.toForm

@Composable
fun NewRecipeScreen(sharedText: String = "") {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var base by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(RecipeForm()) }
    var form by rememberSaveable(stateSaver = jsonSaver(RecipeForm.serializer())) { mutableStateOf(RecipeForm()) }
    var imported by rememberSaveable { mutableStateOf(false) }
    var version by rememberSaveable { mutableStateOf(0) }
    FormFrame(
        t("New Recipe"), t("Create Recipe"), form, { form = it }, isChanged = form != base || imported, version = version,
        head = {
            ImportCard(sharedText) { draft ->
                val fill: () -> Unit = {
                    base = draft.toForm()
                    form = base
                    imported = true
                    version++
                }
                if (form != base) confirm(t("recipes.importReplaceTitle"), t("recipes.importReplaceText"), t("recipes.importReplaceConfirm"), action = fill) else fill()
            }
        },
    ) {
        val id = Ids.next()
        actions.submit(RecipesChanges.createRecipe(id, form.fields()))
        back()
        navigate("/recipes/$id")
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

/** `animate-in fade-in slide-in-from-top-2 duration-300`. */
private val FormEnter = Entrance(300, Motion.EaseOut, y = (-8).dp)

@Composable
private fun FormFrame(
    title: String,
    button: String,
    form: RecipeForm,
    onChange: (RecipeForm) -> Unit,
    isChanged: Boolean,
    version: Int = 0,
    head: (@Composable () -> Unit)? = null,
    onSave: () -> Unit,
) {
    val haptics = rememberHaptics()
    val now by rememberUpdatedState(form)
    val change by rememberUpdatedState(onChange)
    var checked by rememberSaveable { mutableStateOf(false) }
    val problems = if (checked) form.problems() else emptyMap()
    val nameFocus = remember { FocusRequester() }
    /** The row that has to be looked at: a new one, or the first one with a problem. */
    var wanted by remember { mutableStateOf<String?>(null) }
    SbScreen(title, maxWidth = 896.dp, onBack = rememberLeave(isChanged)) { room ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).enter(FormEnter)
                .padding(start = 16.dp, end = 16.dp, top = 24.dp).padding(room),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            head?.invoke()
            key(version) {
                Basics(form, onChange, problems["name"], nameFocus)
                Details(form, onChange)
                IngredientsCard(form.ingredients, problems, wanted, { wanted = it }) { edit -> change(now.copy(ingredients = edit(now.ingredients))) }
                StepsCard(form.steps, wanted, { wanted = it }) { edit -> change(now.copy(steps = edit(now.steps))) }
            }
            SbButton(button, {
                val found = form.problems()
                checked = true
                if (found.isEmpty()) {
                    haptics.confirm()
                    onSave()
                } else {
                    haptics.reject()
                    if ("name" in found) nameFocus.requestFocus() else wanted = found.keys.first()
                }
            }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        }
    }
}

@Composable
private fun Basics(form: RecipeForm, onChange: (RecipeForm) -> Unit, nameError: String?, nameFocus: FocusRequester) {
    FormCard(t("Basic Info")) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SbField(
                form.name, { onChange(form.copy(name = it)) }, t("Name"), Modifier.focusRequester(nameFocus), placeholder = t("e.g. Grilled Chicken with Salsa"),
                error = nameError, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            SbField(
                form.description, { onChange(form.copy(description = it)) }, t("Description"), placeholder = t("A brief description of the dish..."),
                singleLine = false, minLines = 3, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
        }
    }
}

@Composable
private fun Details(form: RecipeForm, onChange: (RecipeForm) -> Unit) {
    FormCard(t("Details")) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SbField(
                    form.cookingTime, { text -> onChange(form.copy(cookingTime = text.filter(Char::isDigit).take(4))) }, t("Cooking time (min)"),
                    Modifier.weight(1f), placeholder = "30", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
                KitchenField(form.kitchen, { onChange(form.copy(kitchen = it)) }, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FormLabel(t("Status"))
                StatusChoices(form.status, { onChange(form.copy(status = it)) }, form = true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FormLabel(t("Rating"))
                RatingPicker(form.rating, { onChange(form.copy(rating = it)) })
            }
        }
    }
}

/** Typing filters the list under the field; a kitchen that is not in it may be typed too: `kitchen-combobox.tsx`. */
@Composable
private fun KitchenField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val core = LocalCore.current
    val keyboard = LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    // Kitchens of other recipes that are not in the fixed list.
    val own by produceState(emptyList<String>()) {
        this.value = core.store.peek(RecipesDocs.recipes).orEmpty().mapNotNull { it.kitchen }.mostUsed()
            .filter { name -> KITCHENS.none { it.name.equals(name, ignoreCase = true) } }
    }
    fun pick(name: String) {
        onChange(name)
        open = false
        keyboard.clearFocus()
    }
    BoxWithConstraints(modifier) {
        val flag = flagOf(value).takeIf { !open }
        SbField(
            value, {
                onChange(it)
                open = true
            },
            t("Kitchen"), Modifier.onFocusChanged { open = it.isFocused }, placeholder = t("Search a kitchen…"),
            leading = flag?.let { { Text(it, Modifier.clearAndSetSemantics { }, style = Sb.type.heading.copy(fontSize = 18.sp)) } },
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { keyboard.clearFocus() }),
        )
        if (open) {
            val query = searchText(value)
            val items = (KITCHENS + own.map { Kitchen(it, "🍽️") }).filter { query in searchText(it.name) }
                .map { Suggestion(it.name, flag = it.flag, selected = it.name == value) { pick(it.name) } }
            val clear = if (value.isEmpty()) emptyList() else listOf(Suggestion(t("Clear"), quiet = true) { pick("") })
            if (items.isNotEmpty()) SuggestList(clear + items, maxWidth)
        }
    }
}
