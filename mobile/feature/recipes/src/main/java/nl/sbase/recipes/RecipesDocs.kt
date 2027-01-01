package nl.sbase.recipes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Store
import nl.sbase.core.store.doc
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

object RecipesDocs {
    const val MODULE = "recipes"

    val recipes = doc<List<Recipe>>("/recipes", MODULE, reduce = ::reduceRecipes)
    val wines = doc<List<Wine>>("/wines", MODULE, reduce = ::reduceWines)

    fun recipe(id: Long) = doc<FullRecipe>("/recipes/$id", MODULE) { value, change -> reduceRecipe(id, value, change) }

    /** Details of recipes in the list that the phone does not have yet. */
    suspend fun missingDetails(store: Store): List<Doc<*>> =
        store.peek(recipes).orEmpty().map { recipe(it.recipeId) }.filter { store.peek(it) == null }

    /** Every recipe with its ingredients, as far as it is on the phone. */
    suspend fun details(store: Store, rows: List<Recipe>): Map<Long, FullRecipe> = withContext(Dispatchers.Default) {
        rows.mapNotNull { store.peek(recipe(it.recipeId)) }.associateBy { it.recipeId }
    }
}

object RecipesChanges {
    private const val MODULE = RecipesDocs.MODULE

    fun createRecipe(newId: Long, fields: JsonObject) = Change(
        MODULE, "recipe.create", "POST", "/recipes", fields,
        args = body("createdAt" to Dates.nowIso()), newId = newId, idField = "recipeId", label = t("recipes.labelAdd"),
    )

    /** [fields] only holds what changed. */
    fun updateRecipe(id: Long, fields: JsonObject) =
        Change(MODULE, "recipe.update", "PUT", "/recipes/$id", fields, label = t("recipes.labelEdit"))

    fun deleteRecipe(id: Long) = Change(MODULE, "recipe.delete", "DELETE", "/recipes/$id", label = t("recipes.labelDelete"))

    fun status(id: Long, status: String) = Change(
        MODULE, "recipe.status", "PATCH", "/recipes/$id/status", body("status" to status),
        merge = "recipe.status:$id", label = t("recipes.labelStatus"),
    )

    fun rating(id: Long, rating: Int?) = Change(
        MODULE, "recipe.rating", "PATCH", "/recipes/$id/rating", body("rating" to rating),
        merge = "recipe.rating:$id", label = t("recipes.labelRating"),
    )

    /** Goes before the change of the wine, which uses [LocalFile.url] as its `imageUrl`. */
    fun winePhoto(file: LocalFile) =
        Change(MODULE, "wine.photo", "POST", "/wines/upload", file = file, label = t("recipes.labelWinePhoto"))

    fun createWine(newId: Long, fields: JsonObject) = Change(
        MODULE, "wine.create", "POST", "/wines", fields,
        args = body("createdAt" to Dates.nowIso()), newId = newId, idField = "wineId", label = t("recipes.labelWineAdd"),
    )

    fun updateWine(id: Long, fields: JsonObject, merge: String? = null) =
        Change(MODULE, "wine.update", "PUT", "/wines/$id", fields, merge = merge, label = t("recipes.labelWineEdit"))

    fun rateWine(id: Long, rating: Int?) = updateWine(id, body("rating" to rating), merge = "wine.rating:$id")

    fun deleteWine(id: Long) = Change(MODULE, "wine.delete", "DELETE", "/wines/$id", label = t("recipes.labelWineDelete"))
}

private fun <T> KSerializer<T>.readOrNull(element: JsonElement?): T? =
    (element as? JsonObject)?.let { runCatching { AppJson.decodeFromJsonElement(this, it) }.getOrNull() }

/** [row] with the given fields over it. Fields it does not know are ignored. */
private fun <T> KSerializer<T>.patched(row: T, fields: JsonObject): T =
    AppJson.decodeFromJsonElement(this, JsonObject((AppJson.encodeToJsonElement(this, row) as JsonObject) + fields))

private fun <T> List<T>.with(row: T, isSame: (T) -> Boolean): List<T> =
    if (any(isSame)) map { if (isSame(it)) row else it } else this + row

fun reduceRecipes(value: List<Recipe>?, change: Change): List<Recipe>? {
    if (value == null) return null
    val id = change.id("recipes")
    return when (change.kind) {
        "recipe.create" -> {
            val newId = change.newId ?: return value
            value.with(created(newId, change).row()) { it.recipeId == newId }
        }
        "recipe.update", "recipe.status", "recipe.rating" -> value.map { row ->
            if (row.recipeId != id) row
            else FullRecipe.serializer().readOrNull(change.answer)?.row()
                ?: Recipe.serializer().patched(row, change.body.orEmptyObject())
        }
        "recipe.delete" -> value.filter { it.recipeId != id }
        else -> value
    }
}

fun reduceRecipe(id: Long, value: FullRecipe?, change: Change): FullRecipe? = when (change.kind) {
    "recipe.create" -> if (change.newId == id) created(id, change) else value
    "recipe.update", "recipe.status", "recipe.rating" ->
        if (change.id("recipes") != id || value == null) value
        else FullRecipe.serializer().readOrNull(change.answer)
            ?: FullRecipe.serializer().patched(value, change.body.orEmptyObject()).numbered()
    else -> value
}

private fun created(id: Long, change: Change): FullRecipe = FullRecipe.serializer().readOrNull(change.answer)
    ?: FullRecipe.serializer().patched(FullRecipe(id), JsonObject(change.args.orEmptyObject() + change.body.orEmptyObject())).numbered()

private fun FullRecipe.numbered() = copy(steps = steps.mapIndexed { index, step -> step.copy(stepNumber = index + 1) })

private fun JsonObject?.orEmptyObject() = this ?: JsonObject(emptyMap())

fun reduceWines(value: List<Wine>?, change: Change): List<Wine>? {
    if (value == null) return null
    val id = change.id("wines")
    return when (change.kind) {
        "wine.create" -> {
            val newId = change.newId ?: return value
            val wine = Wine.serializer().readOrNull(change.answer) ?: Wine.serializer()
                .patched(Wine(newId), JsonObject(change.args.orEmptyObject() + change.body.orEmptyObject()))
            value.with(wine) { it.wineId == newId }
        }
        "wine.update" -> value.map { wine ->
            if (wine.wineId != id) wine
            else Wine.serializer().readOrNull(change.answer) ?: Wine.serializer().patched(wine, change.body.orEmptyObject())
        }
        "wine.delete" -> value.filter { it.wineId != id }
        else -> value
    }
}
