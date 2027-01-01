package nl.sbase.recipes

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.recipes.ui.CookScreen
import nl.sbase.recipes.ui.EditRecipeScreen
import nl.sbase.recipes.ui.EditWineScreen
import nl.sbase.recipes.ui.NewRecipeScreen
import nl.sbase.recipes.ui.NewWineScreen
import nl.sbase.recipes.ui.RecipeScreen
import nl.sbase.recipes.ui.TasteScreen
import nl.sbase.recipes.ui.TasteTab

class RecipesFeature : Feature {
    override val id = "recipes"

    override fun prefetch(): List<Doc<*>> = listOf(RecipesDocs.recipes, RecipesDocs.wines)

    override suspend fun prefetchDetails(store: Store): List<Doc<*>> = RecipesDocs.missingDetails(store)

    override fun NavGraphBuilder.screens(core: Core) {
        val recipeId = listOf(navArgument("id") { type = NavType.LongType })
        val text = { name: String ->
            navArgument(name) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        }
        composable("/recipes?q={q}&status={status}", listOf(text("q"), text("status"))) { entry ->
            TasteScreen(TasteTab.Recipes, entry.arguments?.getString("q").orEmpty(), entry.arguments?.getString("status"))
        }
        composable("/recipes/wines?q={q}&type={type}", listOf(text("q"), text("type"))) { entry ->
            TasteScreen(TasteTab.Wines, entry.arguments?.getString("q").orEmpty(), entry.arguments?.getString("type"))
        }
        composable("/recipes/new?text={text}", listOf(text("text"))) { entry ->
            NewRecipeScreen(entry.arguments?.getString("text").orEmpty())
        }
        composable("/recipes/{id}", recipeId) { entry -> RecipeScreen(entry.arguments!!.getLong("id")) }
        composable("/recipes/{id}/edit", recipeId) { entry -> EditRecipeScreen(entry.arguments!!.getLong("id")) }
        composable("/recipes/{id}/cook", recipeId) { entry -> CookScreen(entry.arguments!!.getLong("id")) }
        composable("/recipes/wines/new") { NewWineScreen() }
        composable("/recipes/wines/{id}/edit", recipeId) { entry -> EditWineScreen(entry.arguments!!.getLong("id")) }
    }
}
