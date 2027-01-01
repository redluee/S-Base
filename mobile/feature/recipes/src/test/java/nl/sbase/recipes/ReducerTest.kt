package nl.sbase.recipes

import nl.sbase.core.net.body
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ReducerTest {
    private val form = RecipeForm(
        "Soep", "Warm", "20", "Frans", "to try", 8, listOf(IngredientRow("a", "Prei", 2.0)), listOf(StepRow("b", "Snijd"), StepRow("c", "Kook")),
    )

    @Test fun showsANewRecipeInTheListAndOnItsOwnPage() {
        val change = RecipesChanges.createRecipe(-5, form.fields())
        val row = reduceRecipes(emptyList(), change)!!.single()
        assertEquals("Soep", row.name)
        assertEquals(20.0, row.cookingTime)
        val full = reduceRecipe(-5, null, change)!!
        assertEquals(listOf("Prei"), full.ingredients.map { it.name })
        assertEquals(listOf(1, 2), full.steps.map { it.stepNumber })
        assertNull(reduceRecipe(-6, null, change))
        assertNull(reduceRecipes(null, change))
    }

    @Test fun appliesEditsAndKeepsTheRest() {
        val full = reduceRecipe(-5, null, RecipesChanges.createRecipe(-5, form.fields()))!!
        val edited = reduceRecipe(-5, full, RecipesChanges.updateRecipe(-5, body("name" to "Preisoep", "kitchen" to null)))!!
        assertEquals("Preisoep", edited.name)
        assertNull(edited.kitchen)
        assertEquals(full.ingredients, edited.ingredients)
        assertNull(reduceRecipe(-5, full, RecipesChanges.rating(-5, null))!!.rating)
        assertEquals("success", reduceRecipes(listOf(full.row()), RecipesChanges.status(-5, "success"))!!.single().status)
        assertEquals(emptyList<Recipe>(), reduceRecipes(listOf(full.row()), RecipesChanges.deleteRecipe(-5)))
        assertSame(full, reduceRecipe(-5, full, RecipesChanges.rating(7, 1)))
    }

    @Test fun usesTheAnswerOfTheServer() {
        val answer = body("recipeId" to 12, "name" to "Van de server", "status" to "success", "steps" to listOf(body("stepNumber" to 1, "description" to "X")))
        val change = RecipesChanges.createRecipe(12, form.fields()).copy(answer = answer)
        assertEquals("Van de server", reduceRecipes(emptyList(), change)!!.single().name)
        assertEquals("X", reduceRecipe(12, null, change)!!.steps.single().description)
    }

    @Test fun changesWines() {
        val wines = reduceWines(emptyList(), RecipesChanges.createWine(-9, WineForm("Cava", "sparkling", "Macabeo", "2020").fields()))!!
        assertEquals(2020, wines.single().vintage)
        assertEquals(0.0, reduceWines(wines, RecipesChanges.rateWine(-9, 0))!!.single().rating)
        assertEquals("Cava", reduceWines(wines, RecipesChanges.rateWine(-9, null))!!.single().brand)
        assertEquals(emptyList<Wine>(), reduceWines(wines, RecipesChanges.deleteWine(-9)))
        assertSame(wines, reduceWines(wines, RecipesChanges.deleteRecipe(-9)))
    }
}
