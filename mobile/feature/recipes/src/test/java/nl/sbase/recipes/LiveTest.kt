package nl.sbase.recipes

import java.io.File
import kotlinx.coroutines.runBlocking
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Sends every kind of change to a real backend and compares what the phone showed with what the server made of it. */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    @Test fun roundTrip() = runBlocking {
        val core = liveCore()
        val store = core.store
        val outbox = Outbox(core.api, store)
        suspend fun <T : Any> fresh(doc: Doc<T>): T {
            assertNull(store.refresh(doc))
            return store.peek(doc)!!
        }
        suspend fun send(vararg changes: Change) {
            changes.forEach { store.submit(it) }
            outbox.flush()
            assertEquals(emptyList<String>(), store.pending.value.map { "${it.change.kind}: ${it.row.error}" })
        }

        fresh(RecipesDocs.wines)
        for (row in fresh(RecipesDocs.recipes)) fresh(RecipesDocs.recipe(row.recipeId))
        assertEquals(emptyList<Doc<*>>(), RecipesDocs.missingDetails(store))

        val newId = Ids.next()
        val form = RecipeForm(
            "Test crème-soep", "Kort", "20", "Frans", "to try", 8,
            listOf(IngredientRow("a", "Test prei", 2.5, "pcs"), IngredientRow("b", "Test zout", 1.0, "pinch", true)),
            listOf(StepRow("c", "Snijd de prei."), StepRow("d", "Kook 10 minuten.")),
        )
        store.submit(RecipesChanges.createRecipe(newId, form.fields()))
        store.submit(RecipesChanges.rating(newId, 9))
        store.submit(RecipesChanges.status(newId, "success"))
        val shown = store.peek(RecipesDocs.recipe(newId))!!
        send()
        val id = store.currentId(newId)
        assertTrue(id > 0)
        val kept = store.peek(RecipesDocs.recipes)!!.single { it.recipeId == id }
        val server = fresh(RecipesDocs.recipe(id))
        try {
            assertEquals(shown.copy(recipeId = id, createdAt = server.createdAt), server)
            assertEquals(kept, fresh(RecipesDocs.recipes).single { it.recipeId == id })

            val before = server.toForm()
            val after = before.copy(
                name = "Test soep", description = "", cookingTime = "", ingredients = before.ingredients.moved(0, 1), steps = before.steps.drop(1),
            )
            store.submit(RecipesChanges.updateRecipe(id, after.changesSince(before)))
            store.submit(RecipesChanges.rating(id, null))
            val optimistic = store.peek(RecipesDocs.recipe(id))
            send()
            assertEquals(optimistic, fresh(RecipesDocs.recipe(id)))
            assertEquals("Frans", optimistic?.kitchen)
            assertNull(optimistic?.rating)
            assertEquals(listOf("Test zout", "Test prei"), optimistic?.ingredients?.map { it.name })
            val names: List<IngredientMatch> = core.api.get("/ingredients/search?q=test%20pr")
            assertTrue(names.any { it.name == "Test prei" })
        } finally {
            send(RecipesChanges.deleteRecipe(id))
        }
        assertTrue(fresh(RecipesDocs.recipes).none { it.recipeId == id })

        val token = "0a1b2c3d-0000-4000-8000-00000000000a"
        File(store.uploads, token).writeBytes(byteArrayOf(1, 2, 3))
        val photo = LocalFile(token, "etiket.jpg", "image/jpeg")
        val wineId = Ids.next()
        val wine = WineForm(
            "Test wijn", "white", "Riesling", "2020", "Duitsland, Moezel", "gift", 0, "Fris", photo.url, photo,
        )
        store.submit(RecipesChanges.winePhoto(photo))
        store.submit(RecipesChanges.createWine(wineId, wine.fields()))
        assertEquals(photo.url, store.peek(RecipesDocs.wines)!!.single { it.wineId == wineId }.imageUrl)
        send()
        val realWine = store.currentId(wineId)
        val saved = fresh(RecipesDocs.wines).single { it.wineId == realWine }
        assertTrue(saved.imageUrl!!.startsWith("/api/uploads/"))
        assertEquals(0.0, saved.rating)
        assertEquals("gift", saved.purchaseLocation)
        val base = saved.toForm()
        store.submit(RecipesChanges.updateWine(realWine, base.copy(vintage = "", notes = "", purchaseLocation = null, imageUrl = null).changesSince(base)))
        store.submit(RecipesChanges.rateWine(realWine, 7))
        val guess = store.peek(RecipesDocs.wines)!!.single { it.wineId == realWine }
        send()
        assertEquals(guess, fresh(RecipesDocs.wines).single { it.wineId == realWine })
        send(RecipesChanges.deleteWine(realWine))
        assertTrue(fresh(RecipesDocs.wines).none { it.wineId == realWine })
        assertNotNull(store.peek(RecipesDocs.wines))
    }
}
