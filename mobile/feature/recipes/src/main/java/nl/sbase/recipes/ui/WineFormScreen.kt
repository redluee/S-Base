package nl.sbase.recipes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wine as WineGlass
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.PURCHASE_LOCATIONS
import nl.sbase.recipes.RecipesChanges
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.ScannedFields
import nl.sbase.recipes.WINE_TYPES
import nl.sbase.recipes.WineForm
import nl.sbase.recipes.jsonSaver
import nl.sbase.recipes.matching
import nl.sbase.recipes.mostUsed
import nl.sbase.recipes.toForm

@Composable
fun NewWineScreen() {
    val actions = rememberActions()
    val back = LocalBack.current
    var form by rememberSaveable(stateSaver = jsonSaver(WineForm.serializer())) { mutableStateOf(WineForm()) }
    WineFrame(t("Add Wine"), t("Save Wine"), form, { form = it }, WineForm(), isNew = true) {
        val photo = form.unsentPhoto?.let { listOf(RecipesChanges.winePhoto(it)) }.orEmpty()
        actions.submit(*photo.toTypedArray(), RecipesChanges.createWine(Ids.next(), form.fields()))
        back()
    }
}

@Composable
fun EditWineScreen(id: Long) {
    val core = LocalCore.current
    val actions = rememberActions()
    val back = LocalBack.current
    val state by rememberDoc(RecipesDocs.wines)
    val realId by remember(id) { core.store.realId(id) }.let { flow -> androidx.compose.runtime.produceState(core.store.currentId(id), flow) { flow.collect { value = it } } }
    val wine = state.data?.firstOrNull { it.wineId == realId }
    if (wine == null) return SbScreen(t("Edit Wine")) {
        Loaded(state, { actions.refresh(RecipesDocs.wines) }) {
            EmptyState(t("recipes.wineNotFound"), icon = Lucide.WineGlass) { SbButton(t("app.back"), back) }
        }
    }
    var base by rememberSaveable(stateSaver = jsonSaver(WineForm.serializer())) { mutableStateOf(wine.toForm()) }
    var form by rememberSaveable(stateSaver = jsonSaver(WineForm.serializer())) { mutableStateOf(base) }
    LaunchedEffect(wine) {
        val fresh = wine.toForm()
        if (form == base && fresh != base) {
            base = fresh
            form = fresh
        }
    }
    WineFrame(t("Edit Wine"), t("Save Changes"), form, { form = it }, base, isNew = false) {
        val fields = form.changesSince(base)
        if (fields.isNotEmpty()) {
            val photo = form.unsentPhoto?.let { listOf(RecipesChanges.winePhoto(it)) }.orEmpty()
            actions.submit(*photo.toTypedArray(), RecipesChanges.updateWine(wine.wineId, fields))
        }
        back()
    }
}

@Composable
private fun WineFrame(title: String, button: String, form: WineForm, onChange: (WineForm) -> Unit, base: WineForm, isNew: Boolean, onSave: () -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var checked by rememberSaveable { mutableStateOf(false) }
    val problems = if (checked) form.problems() else emptyMap()
    SbScreen(
        title, onBack = rememberLeave(form != base),
        bottom = {
            SaveBar(button) {
                checked = true
                if (form.problems().isEmpty()) {
                    haptics.confirm()
                    onSave()
                } else {
                    haptics.reject()
                    scope.launch { scroll.animateScrollTo(0) }
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { WineFields(form, onChange, problems, isNew) }
    }
}

@Composable
private fun WineFields(form: WineForm, onChange: (WineForm) -> Unit, problems: Map<String, String>, isNew: Boolean) {
    val haptics = rememberHaptics()
    val wines by rememberDoc(RecipesDocs.wines)
    val brands = remember(wines.data) { wines.data.orEmpty().map { it.brand }.mostUsed() }
    val grapes = remember(wines.data) {
        val all = wines.data.orEmpty().map { it.variety }
        (all + all.filter { ',' in it }.flatMap { it.split(',') }).mostUsed()
    }
    val regions = remember(wines.data) { wines.data.orEmpty().mapNotNull { it.countryRegion }.mostUsed() }
    // The type that the form starts with may be replaced by the label; one that was chosen may not.
    var scanned by rememberSaveable(stateSaver = jsonSaver(ScannedFields.serializer())) {
        mutableStateOf(ScannedFields(type = if (isNew) form.type else ""))
    }
    WinePhoto(form, onChange, isNew, scanned) { scanned = it }
    HelpedField(form.brand, { onChange(form.copy(brand = it)) }, t("Brand / Winery"), t("recipes.wineBrandExample"), brands, problems["brand"])
    Column {
        FieldTitle(t("Wine type"))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (type in WINE_TYPES) SbChip(t(type), type == form.type, {
                haptics.tick()
                scanned = scanned.copy(type = "")
                onChange(form.copy(type = type))
            }, color = lookOf(type).accent)
        }
    }
    HelpedField(form.variety, { onChange(form.copy(variety = it)) }, t("Variety / Grape"), t("recipes.wineVarietyExample"), grapes, problems["variety"])
    SbField(
        form.vintage, { text -> onChange(form.copy(vintage = text.filter(Char::isDigit).take(4))) }, t("Vintage / Year"),
        placeholder = t("recipes.wineVintageExample"), error = problems["vintage"],
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
    HelpedField(form.countryRegion, { onChange(form.copy(countryRegion = it)) }, t("Country / Region"), t("recipes.wineRegionExample"), regions, null)
    Column {
        FieldTitle(t("Where bought"))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (place in PURCHASE_LOCATIONS) SbChip("${placeIcon(place)} ${t(place)}", place == form.purchaseLocation, {
                haptics.tick()
                onChange(form.copy(purchaseLocation = place.takeIf { it != form.purchaseLocation }))
            })
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldTitle(t("Rating"), detail = form.rating?.let { "$it/10" })
        RatingBar(form.rating, { onChange(form.copy(rating = it)) }, from = 0)
    }
    SbField(
        form.notes, { onChange(form.copy(notes = it)) }, t("Notes / Why you liked it"), placeholder = t("recipes.wineNotesExample"),
        singleLine = false, minLines = 3, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}

/** A field that offers what was typed for other wines. */
@Composable
private fun HelpedField(value: String, onChange: (String) -> Unit, label: String, example: String, known: List<String>, error: String?) {
    var focused by remember { mutableStateOf(false) }
    Column {
        SbField(
            value, onChange, label, Modifier.onFocusChanged { focused = it.isFocused }, placeholder = example, error = error,
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        if (focused) {
            val found = remember(known, value) { matching(known, value, 4) }
            Box { Suggestions(found, onPick = onChange) }
        }
    }
}
