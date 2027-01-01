package nl.sbase.recipes

import kotlinx.serialization.Serializable

/** A row of the list. */
@Serializable
data class Recipe(
    val recipeId: Long,
    val name: String = "",
    val cookingTime: Double? = null,
    val kitchen: String? = null,
    val status: String = DEFAULT_RECIPE_STATUS,
    val description: String? = null,
    val rating: Double? = null,
    val createdAt: String = "",
)

@Serializable
data class FullRecipe(
    val recipeId: Long,
    val name: String = "",
    val cookingTime: Double? = null,
    val kitchen: String? = null,
    val status: String = DEFAULT_RECIPE_STATUS,
    val description: String? = null,
    val rating: Double? = null,
    val createdAt: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
) {
    fun row() = Recipe(recipeId, name, cookingTime, kitchen, status, description, rating, createdAt)
}

@Serializable
data class RecipeIngredient(
    val name: String,
    val quantity: Double = 1.0,
    val unit: String? = null,
    val isOptional: Boolean = false,
)

@Serializable
data class RecipeStep(val description: String, val stepNumber: Int = 0)

@Serializable
data class Wine(
    val wineId: Long,
    val brand: String = "",
    val type: String = "red",
    val variety: String = "",
    val vintage: Int? = null,
    val countryRegion: String? = null,
    val purchaseLocation: String? = null,
    val rating: Double? = null,
    val notes: String? = null,
    val imageUrl: String? = null,
    val createdAt: String = "",
)

/** What the server read in a pasted text. */
@Serializable
data class ImportedRecipe(
    val name: String = "",
    val description: String = "",
    val cookingTime: Double? = null,
    val kitchen: String? = null,
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
)

@Serializable
data class WineScan(
    val brand: String? = null,
    val type: String? = null,
    val variety: String? = null,
    val vintage: Int? = null,
    val countryRegion: String? = null,
)

@Serializable
data class UploadedPhoto(val filePath: String)

@Serializable
data class IngredientMatch(val name: String)
