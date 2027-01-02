package nl.sbase.recipes

import androidx.compose.foundation.layout.size
import kotlinx.serialization.json.JsonNull
import nl.sbase.core.store.LocalFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormsTest {
    private val recipe = FullRecipe(
        1, "Curry", 25.0, "Indiaas", "success", "Mild", 7.0, "",
        listOf(RecipeIngredient("Ui", 2.0, "pcs"), RecipeIngredient("Zout", 1.0, null, true)), listOf(RecipeStep("Snijd", 1), RecipeStep("Kook", 2)),
    )

    @Test fun sendsOnlyWhatChanged() {
        val form = recipe.toForm()
        assertTrue(form.changesSince(form).isEmpty())
        assertEquals(setOf("name", "kitchen"), form.copy(name = "Curry!", kitchen = " ").changesSince(form).keys)
        assertEquals(JsonNull, form.copy(kitchen = " ").changesSince(form)["kitchen"])
        assertEquals(setOf("ingredients"), form.copy(ingredients = form.ingredients.moved(0, 1)).changesSince(form).keys)
        assertTrue(form.copy(steps = form.steps + StepRow("x", " ")).changesSince(form).isEmpty())
    }

    @Test fun findsProblems() {
        val form = RecipeForm(ingredients = listOf(IngredientRow("a", "Ui"), IngredientRow("b", "Ui "), IngredientRow("c", "Ei", 0.0)))
        assertEquals(listOf("name", "b", "c"), form.problems().keys.toList())
        assertEquals(setOf("brand", "variety", "vintage"), WineForm(vintage = "19").problems().keys)
        assertTrue(WineForm("A", variety = "B", vintage = "2019").problems().isEmpty())
    }

    @Test fun leavesEmptyRowsOut() {
        val form = RecipeForm(name = "Soep", ingredients = listOf(IngredientRow("a", "Ui"), IngredientRow("b", " ", 0.0), IngredientRow("c", "", 2.0)))
        assertEquals(listOf("c"), form.problems().keys.toList())
        assertEquals(2, (form.fields()["ingredients"] as kotlinx.serialization.json.JsonArray).size)
    }

    @Test fun keepsAForm() {
        val form = recipe.toForm()
        val saver = jsonSaver(RecipeForm.serializer())
        val saved = with(saver) { androidx.compose.runtime.saveable.SaverScope { true }.save(form) }
        assertEquals(form, saver.restore(saved!!))
    }

    // frontend/src/app/recipes/wines/wine-scan-fill.test.ts
    @Test fun fillsFromALabel() {
        assertEquals("Malbec", fillField(" ", "", "Malbec"))
        assertEquals("Merlot", fillField("Merlot", "", "Malbec"))
        assertEquals("Merlot", fillField("Merlot", "Syrah", "Malbec"))
        assertEquals("Malbec", fillField("Syrah", "Syrah", "Malbec"))
        assertEquals("", fillField("Syrah", "Syrah", ""))
        assertEquals(ScannedFields(brand = "Salentein", vintage = "2019"), WineScan("Salentein", vintage = 2019).fields())
    }

    @Test fun keepsAChosenType() {
        val (form, known) = WineForm(variety = "Eigen").filled(ScannedFields(type = "red"), WineScan("Cava", "sparkling", "Macabeo"))
        assertEquals(Triple("Cava", "sparkling", "Eigen"), Triple(form.brand, form.type, form.variety))
        assertEquals("sparkling", known.type)
        val (chosen, after) = WineForm(type = "rose").filled(ScannedFields(), WineScan("Cava", "sparkling"))
        assertEquals("rose", chosen.type)
        assertEquals("", after.type)
    }

    @Test fun usesThePhotoThatIsAlreadyThere() {
        val photo = LocalFile("token", "a.jpg", "image/jpeg")
        val form = WineForm("A", variety = "B", imageUrl = photo.url, photo = photo)
        assertEquals(photo, form.unsentPhoto)
        assertEquals("\"${photo.url}\"", form.fields()["imageUrl"].toString())
        val read = form.copy(uploaded = "/api/uploads/x.jpg")
        assertNull(read.unsentPhoto)
        assertEquals("\"/api/uploads/x.jpg\"", read.fields()["imageUrl"].toString())
        assertNull(form.copy(imageUrl = null).unsentPhoto)
    }
}
