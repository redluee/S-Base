package nl.sbase.recipes

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t

/** Keeps a form when Android takes the app out of memory. */
fun <T : Any> jsonSaver(serializer: KSerializer<T>): Saver<T, String> = Saver(
    save = { AppJson.encodeToString(serializer, it) },
    restore = { AppJson.decodeFromString(serializer, it) },
)

@Serializable
data class IngredientRow(
    val id: String,
    val name: String = "",
    val quantity: Double = 1.0,
    val unit: String = DEFAULT_RECIPE_UNIT,
    val isOptional: Boolean = false,
) {
    /** A row without a name and without an amount is left out: `recipe-form-check.ts`. */
    val isFilled get() = name.isNotBlank() || quantity != 0.0
}

@Serializable
data class StepRow(val id: String, val description: String = "")

@Serializable
data class RecipeForm(
    val name: String = "",
    val description: String = "",
    val cookingTime: String = "",
    val kitchen: String = "",
    val status: String = DEFAULT_RECIPE_STATUS,
    val rating: Int? = null,
    val ingredients: List<IngredientRow> = emptyList(),
    val steps: List<StepRow> = emptyList(),
) {
    /** As the web form sends it. */
    fun fields(): JsonObject = body(
        "name" to name.trim(),
        "description" to description.trim().ifEmpty { null },
        "cookingTime" to cookingTime.toIntOrNull(),
        "kitchen" to kitchen.trim().ifEmpty { null },
        "status" to status,
        "rating" to rating,
        "ingredients" to ingredients.filter { it.isFilled }.mapIndexed { index, row ->
            body(
                "name" to row.name.trim(), "quantity" to row.quantity, "unit" to row.unit,
                "sortOrder" to index, "isOptional" to row.isOptional,
            )
        },
        "steps" to steps.filter { it.description.isNotBlank() }.map { body("description" to it.description.trim()) },
    )

    fun changesSince(before: RecipeForm): JsonObject {
        val old = before.fields()
        return JsonObject(fields().filter { (name, value) -> old[name] != value })
    }

    /** Problems per field: "name", "cookingTime" and the id of an ingredient row, in the order of the form. */
    fun problems(): Map<String, String> = buildMap {
        if (name.isBlank()) put("name", t("Recipe name is required."))
        val names = HashSet<String>()
        for (row in ingredients.filter { it.isFilled }) {
            val ingredient = row.name.trim()
            when {
                ingredient.isEmpty() -> put(row.id, t("Ingredient name is required."))
                row.quantity <= 0 -> put(row.id, t("Quantity must be greater than 0."))
                !names.add(ingredient) -> put(row.id, t("recipes.ingredientTwice", "name" to ingredient))
            }
        }
    }
}

private fun ingredientRows(list: List<RecipeIngredient>) = list.mapIndexed { index, ingredient ->
    IngredientRow("ing-$index", ingredient.name, ingredient.quantity, ingredient.unit ?: DEFAULT_RECIPE_UNIT, ingredient.isOptional)
}

private fun stepRows(list: List<RecipeStep>) = list.mapIndexed { index, step -> StepRow("step-$index", step.description) }

private fun minutes(time: Double?) = time?.let { Math.round(it).toString() }.orEmpty()

fun FullRecipe.toForm() = RecipeForm(
    name, description.orEmpty(), minutes(cookingTime), kitchen.orEmpty(), status, rating?.let { Math.round(it).toInt() },
    ingredientRows(ingredients), stepRows(steps),
)

/** The import replaces the whole form. */
fun ImportedRecipe.toForm() =
    RecipeForm(name, description, minutes(cookingTime), kitchen.orEmpty(), ingredients = ingredientRows(ingredients), steps = stepRows(steps))

fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from == to || from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

@Serializable
data class WineForm(
    val brand: String = "",
    val type: String = "red",
    val variety: String = "",
    val vintage: String = "",
    val countryRegion: String = "",
    val purchaseLocation: String? = null,
    val rating: Int? = null,
    val notes: String = "",
    /** What is shown: an address of the server, or of [photo]. */
    val imageUrl: String? = null,
    val photo: LocalFile? = null,
    /** Where the server already has [photo], because the label was read. */
    val uploaded: String? = null,
) {
    /** A picture that still has to go to the server. */
    val unsentPhoto get() = photo?.takeIf { it.url == imageUrl && uploaded == null }

    fun fields(): JsonObject = body(
        "brand" to brand.trim(),
        "type" to type,
        "variety" to variety.trim(),
        "vintage" to vintage.toIntOrNull(),
        "countryRegion" to countryRegion.trim().ifEmpty { null },
        "purchaseLocation" to purchaseLocation,
        "rating" to rating,
        "notes" to notes.trim().ifEmpty { null },
        "imageUrl" to if (photo != null && photo.url == imageUrl) uploaded ?: photo.url else imageUrl,
    )

    fun changesSince(before: WineForm): JsonObject {
        val old = before.fields()
        return JsonObject(fields().filter { (name, value) -> old[name] != value })
    }

    fun problems(): Map<String, String> = buildMap {
        if (brand.isBlank()) put("brand", t("Brand is required."))
        if (variety.isBlank()) put("variety", t("Variety is required."))
        if (vintage.isNotEmpty() && vintage.toIntOrNull() !in WINE_VINTAGES) {
            put("vintage", t("recipes.invalidVintage", "min" to WINE_VINTAGES.first, "max" to WINE_VINTAGES.last))
        }
    }
}

fun Wine.toForm() = WineForm(
    brand, type, variety, vintage?.toString().orEmpty(), countryRegion.orEmpty(), purchaseLocation,
    rating?.let { Math.round(it).toInt() }, notes.orEmpty(), imageUrl,
)

/** What an earlier scan filled in. frontend/src/app/recipes/wines/wine-scan-fill.ts */
@Serializable
data class ScannedFields(
    val brand: String = "",
    val type: String = "",
    val variety: String = "",
    val vintage: String = "",
    val countryRegion: String = "",
)

fun WineScan.fields() = ScannedFields(brand.orEmpty(), type.orEmpty(), variety.orEmpty(), vintage?.toString().orEmpty(), countryRegion.orEmpty())

/** Only replaces a value that is empty or was filled in by the previous scan, never what the user typed. */
fun fillField(current: String, previous: String, scanned: String): String =
    if (current.isBlank() || current == previous) scanned else current

/** The form with the label filled in, and what to remember for the next scan. */
fun WineForm.filled(previous: ScannedFields, scan: WineScan): Pair<WineForm, ScannedFields> {
    val next = scan.fields()
    val form = copy(
        brand = fillField(brand, previous.brand, next.brand),
        type = fillField(type, previous.type, next.type.ifEmpty { type }),
        variety = fillField(variety, previous.variety, next.variety),
        vintage = fillField(vintage, previous.vintage, next.vintage),
        countryRegion = fillField(countryRegion, previous.countryRegion, next.countryRegion),
    )
    return form to next.copy(type = if (previous.type.isEmpty()) "" else next.type.ifEmpty { previous.type })
}
