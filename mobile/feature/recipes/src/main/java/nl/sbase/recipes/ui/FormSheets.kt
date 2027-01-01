package nl.sbase.recipes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.ImportedRecipe
import nl.sbase.recipes.IngredientMatch
import nl.sbase.recipes.IngredientRow
import nl.sbase.recipes.KITCHENS
import nl.sbase.recipes.RECIPE_IMPORT_MAX_LENGTH
import nl.sbase.recipes.RECIPE_UNITS
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.editable
import nl.sbase.recipes.matching
import nl.sbase.recipes.mostUsed
import nl.sbase.recipes.parseIngredient
import nl.sbase.recipes.searchText

/** Names that go with what is typed: at once from the recipes on the phone, then from the server when there is a connection. */
@Composable
private fun rememberIngredientNames(typed: String, others: List<String>): List<String> {
    val core = LocalCore.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val known by produceState(emptyList<String>()) {
        val rows = core.store.peek(RecipesDocs.recipes).orEmpty()
        value = RecipesDocs.details(core.store, rows).values.flatMap { recipe -> recipe.ingredients.map { it.name } }.mostUsed()
    }
    val query = typed.trim()
    val remote by produceState(emptyList<String>(), query, online) {
        value = emptyList()
        if (query.length < 2 || !online) return@produceState
        delay(200)
        value = try {
            core.api.get<List<IngredientMatch>>("/ingredients/search?q=${android.net.Uri.encode(query)}").map { it.name }
        } catch (_: ApiException) {
            emptyList()
        }
    }
    return remember(known, remote, query, others) { matching((known + remote).distinct() - others.toSet(), query, 6) }
}

/** Adds ingredients one after the other, or changes one. "400 g penne" in the name field is understood too. */
@Composable
internal fun IngredientSheet(row: IngredientRow?, others: List<String>, onClose: () -> Unit, onRemove: (() -> Unit)?, onSave: (IngredientRow) -> Unit) {
    val haptics = rememberHaptics()
    var name by rememberSaveable { mutableStateOf(row?.name.orEmpty()) }
    var quantity by rememberSaveable { mutableStateOf(row?.let { editable(it.quantity) } ?: "1") }
    var unit by rememberSaveable { mutableStateOf(row?.unit ?: IngredientRow("").unit) }
    var isOptional by rememberSaveable { mutableStateOf(row?.isOptional ?: false) }
    var picked by rememberSaveable { mutableStateOf(row?.name) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var added by rememberSaveable { mutableStateOf(0) }
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val suggestions = if (name == picked) emptyList() else rememberIngredientNames(name, others)

    LaunchedEffect(added) {
        if (row != null) return@LaunchedEffect
        delay(if (added == 0) 250 else 30)
        runCatching { nameFocus.requestFocus() }
    }

    val value = Numbers.parse(quantity)
    val nameError = when {
        name.isBlank() -> t("Ingredient name is required.")
        name.trim() in others -> t("recipes.ingredientTwice", "name" to name.trim())
        else -> null
    }
    val amountError = if (value == null || value <= 0) t("Quantity must be greater than 0.") else null

    fun understand() {
        val parsed = parseIngredient(name) ?: return
        name = parsed.name
        picked = parsed.name
        quantity = editable(parsed.quantity)
        unit = parsed.unit ?: unit
    }

    fun save(): Boolean {
        understand()
        val amount = Numbers.parse(quantity)
        if (name.isBlank() || name.trim() in others || amount == null || amount <= 0) {
            checked = true
            haptics.reject()
            return false
        }
        // What was not touched keeps its exact value.
        val exact = row?.takeIf { editable(it.quantity) == quantity }?.quantity ?: amount
        haptics.confirm()
        onSave(IngredientRow("", name.trim(), exact, unit, isOptional))
        return true
    }

    fun next() {
        if (!save()) return
        name = ""
        picked = null
        quantity = "1"
        unit = IngredientRow("").unit
        isOptional = false
        checked = false
        added++
    }

    SbSheet(onClose, title = if (row == null) t("Add ingredient") else t("Ingredient")) { close ->
        SbField(
            name, { name = it }, t("Ingredient"), Modifier.focusRequester(nameFocus), placeholder = t("recipes.ingredientExample"),
            error = nameError.takeIf { checked },
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            actions = KeyboardActions(onNext = {
                understand()
                amountFocus.requestFocus()
            }),
        )
        Suggestions(suggestions) {
            name = it
            picked = it
            haptics.tick()
            amountFocus.requestFocus()
        }
        SbField(
            quantity, { quantity = it }, t("Quantity"), Modifier.focusRequester(amountFocus), error = amountError.takeIf { checked },
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { if (row == null) next() else if (save()) close() }),
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val units = if (unit in RECIPE_UNITS) RECIPE_UNITS else RECIPE_UNITS + unit
            for (option in units) SbChip(t(option), option == unit, {
                haptics.tick()
                unit = option
            })
        }
        SbSwitch(t("Optional"), isOptional, { isOptional = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (row == null) {
                SbButton(t("recipes.ready"), { if (name.isBlank() || save()) close() }, Modifier.weight(1f))
                SbButton(t("recipes.addNext"), ::next, Modifier.weight(1.4f), ButtonKind.Primary, Lucide.Plus)
            } else {
                if (onRemove != null) SbButton(t("app.delete"), {
                    onRemove()
                    close()
                }, Modifier.weight(1f), ButtonKind.Danger, Lucide.Trash2)
                SbButton(t("app.save"), { if (save()) close() }, Modifier.weight(1f), ButtonKind.Primary)
            }
        }
    }
}

@Composable
internal fun KitchenSheet(current: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val core = LocalCore.current
    // Kitchens of other recipes that are not in the fixed list.
    val own by produceState(emptyList<String>()) {
        value = core.store.peek(RecipesDocs.recipes).orEmpty().mapNotNull { it.kitchen }.mostUsed()
            .filter { name -> KITCHENS.none { it.name.equals(name, ignoreCase = true) } }
    }
    SbSheet(onClose, title = t("Kitchen")) { close ->
        val pick = { name: String ->
            onPick(name)
            close()
        }
        SearchField(query, { query = it }, t("Search a kitchen…"))
        val wanted = searchText(query)
        val fits = { name: String -> wanted in searchText(name) }
        val isKnown = (KITCHENS.map { it.name } + own).any { it.equals(query.trim(), ignoreCase = true) }
        Column {
            if (query.isNotBlank() && !isKnown) SbRow(t("recipes.useKitchen", "name" to query.trim()), leading = { SheetIcon(Lucide.Plus) }, onClick = { pick(query.trim()) })
            if (query.isBlank() && current.isNotBlank()) SbRow(t("recipes.noKitchen"), leading = { SheetIcon(Lucide.X) }, onClick = { pick("") })
            for (name in own.filter(fits)) KitchenRow(name, null, name == current) { pick(name) }
            for (kitchen in KITCHENS.filter { fits(it.name) }) KitchenRow(kitchen.name, kitchen.flag, kitchen.name == current) { pick(kitchen.name) }
        }
    }
}

@Composable
private fun KitchenRow(name: String, flag: String?, selected: Boolean, onClick: () -> Unit) = SbRow(
    name, onClick = onClick,
    leading = { Text(flag ?: "🍽️", style = Sb.type.heading) },
    trailing = { if (selected) Icon(Lucide.Check, null, tint = Sb.colors.accent) },
)

/** The server turns pasted text into a recipe. Needs a connection; the text stays when it fails. */
@Composable
internal fun ImportSheet(startText: String, onClose: () -> Unit, onDraft: (ImportedRecipe, close: () -> Unit) -> Unit) {
    val core = LocalCore.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(startText.take(RECIPE_IMPORT_MAX_LENGTH)) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SbSheet(onClose, title = t("Import with AI"), unsaved = busy || text != startText) { close ->
        Text(t("recipes.importText"), style = Sb.type.text, color = Sb.colors.muted)
        SbField(
            text, { text = it.take(RECIPE_IMPORT_MAX_LENGTH) }, t("recipes.importField"), placeholder = t("Paste recipe text here…"),
            singleLine = false, minLines = 5, maxLines = 10, enabled = !busy,
        )
        val problem = error ?: t("recipes.importOffline").takeIf { !online }
        if (problem != null) Text(problem, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small, color = if (error != null) Sb.colors.danger else Sb.colors.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (text.isEmpty()) SbButton(t("recipes.paste"), { clipboard.getText()?.let { text = it.text.take(RECIPE_IMPORT_MAX_LENGTH) } }, Modifier.weight(1f), icon = Lucide.ClipboardPaste)
            SbButton(
                if (busy) t("Generating recipe…") else t("Generate recipe"),
                {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val draft = core.api.call<ImportedRecipe>("POST", "/recipes/import", body("text" to text), readTimeoutSeconds = 120)
                            text = startText
                            onDraft(draft, close)
                        } catch (failure: ApiException) {
                            error = if (failure.isOffline) t("app.needsConnection") else failure.userMessage()
                        } finally {
                            busy = false
                        }
                    }
                },
                Modifier.weight(1f), ButtonKind.Primary, Lucide.Sparkles, enabled = online && text.isNotBlank(), busy = busy,
            )
        }
    }
}
