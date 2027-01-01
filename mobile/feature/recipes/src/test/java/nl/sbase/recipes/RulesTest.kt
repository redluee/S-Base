package nl.sbase.recipes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {
    private val rows = listOf(
        Recipe(1, "Éclairs", 90.0, "Frans", "to try", rating = null),
        Recipe(2, "Curry", 25.0, "Indiaas", "success", rating = 7.0),
        Recipe(3, "aardappelsoep", null, null, "success", rating = 9.0),
    )
    private val details = mapOf(2L to FullRecipe(2, "Curry", ingredients = listOf(RecipeIngredient("Crème fraîche"), RecipeIngredient("Kikker-erwten"))))

    @Test fun sortsLikeTheServer() {
        assertEquals(listOf(3L, 2L, 1L), rows.sorted(RecipeSort.Name, false).map { it.recipeId })
        assertEquals(listOf(3L, 2L, 1L), rows.sorted(RecipeSort.Rating, true).map { it.recipeId })
        assertEquals(listOf(2L, 3L, 1L), rows.sorted(RecipeSort.Rating, false).map { it.recipeId })
        assertEquals(listOf(1L, 2L, 3L), rows.sorted(RecipeSort.Time, true).map { it.recipeId })
    }

    @Test fun searchesNameKitchenAndIngredients() {
        assertEquals(listOf(1L), rows.search("eclair", details).map { it.recipeId })
        assertEquals(listOf(2L), rows.search("INDIA", details).map { it.recipeId })
        assertEquals(listOf(2L), rows.search("creme fraiche", details).map { it.recipeId })
        assertEquals(listOf(2L), rows.search("kikkererwten", details).map { it.recipeId })
        assertEquals(3, rows.search("  ", details).size)
        assertEquals(listOf("Crème fraîche"), searchSuggestions("creme", rows, details))
    }

    @Test fun sortsAndSearchesWines() {
        val wines = listOf(Wine(1, "Zonin", variety = "Glera"), Wine(2, "Álamos", variety = "Malbec", vintage = 2019, countryRegion = "Argentinië, Mendoza"))
        assertEquals(listOf(2L, 1L), wines.sorted(WineSort.Brand, false).map { it.wineId })
        assertEquals(listOf(2L, 1L), wines.sorted(WineSort.Vintage, true).map { it.wineId })
        assertEquals(listOf(2L), wines.search("argentinie").map { it.wineId })
    }

    @Test fun readsAnIngredientInOneGo() {
        assertEquals(RecipeIngredient("Penne", 400.0, "g"), parseIngredient("400 g penne"))
        assertEquals(RecipeIngredient("Penne", 400.0, "g"), parseIngredient("400g penne"))
        assertEquals(RecipeIngredient("Eieren", 2.0, "pcs"), parseIngredient("2 eieren"))
        assertEquals(RecipeIngredient("Melk", 1.5, "l"), parseIngredient("1,5 l melk"))
        assertEquals(RecipeIngredient("Citroen", 0.5, "pcs"), parseIngredient("1/2 citroen"))
        assertEquals(RecipeIngredient("Olijfolie", 2.0, "tbsp"), parseIngredient("2 el olijfolie"))
        assertNull(parseIngredient("Rode ui"))
        assertNull(parseIngredient("0 uien"))
        assertNull(parseIngredient("1/0 ui"))
        assertEquals("1500", editable(1500.0))
        assertEquals("0,5", editable(0.5))
    }

    @Test fun findsTheIngredientsOfAStep() {
        val ingredients = listOf("Rode ui", "Tomaten", "Kipfilet", "Zwarte peper (gemalen)", "Zout", "Knoflook").map { RecipeIngredient(it) }
        fun names(step: String) = ingredientsIn(step, ingredients).map { it.name }
        assertEquals(listOf("Rode ui", "Tomaten"), names("Snijd de tomaat en de uien fijn."))
        assertEquals(listOf("Kipfilet", "Zwarte peper (gemalen)", "Zout"), names("Bestrooi de kipfilets met zout en zwarte peper."))
        assertEquals(emptyList<String>(), names("Verwarm de oven voor."))
    }

    @Test fun findsTimes() {
        fun seconds(step: String) = timersIn(step).map { it.seconds }
        assertEquals(listOf(360), seconds("Grill de kip 6-7 minuten per kant."))
        assertEquals(listOf(600), seconds("Bak 10 min op 200 °C met 250 g bloem."))
        assertEquals(listOf(7200, 30), seconds("Laat 2 uur rusten en klop 30 seconden."))
        assertEquals(listOf(5400, 900), seconds("Stoof anderhalf uur en rust een kwartier."))
        assertEquals(emptyList<Int>(), seconds("Snijd in 3 minuscule stukjes."))
    }

    @Test fun knowsTheKitchens() {
        assertEquals("🇮🇹", flagOf(" italiaans"))
        assertNull(flagOf("Marsiaans"))
    }

    @Test fun movesRows() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(0, 5))
    }
}
