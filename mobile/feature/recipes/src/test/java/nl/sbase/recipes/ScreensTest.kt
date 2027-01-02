package nl.sbase.recipes

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.recipes.ui.CookScreen
import nl.sbase.recipes.ui.EditRecipeScreen
import nl.sbase.recipes.ui.EditWineScreen
import nl.sbase.recipes.ui.NewRecipeScreen
import nl.sbase.recipes.ui.NewWineScreen
import nl.sbase.recipes.ui.RecipeScreen
import nl.sbase.recipes.ui.RecipesScreen
import nl.sbase.recipes.ui.WinesScreen
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val server = FakeServer().apply { answer = { json("{\"error\":\"common.serverError\"}", 500) } }
    private lateinit var core: Core

    private val bolognese = FullRecipe(
        2, "Klassieke pasta bolognese", 45.0, "Italiaans", "success", "Traditionele Italiaanse pastasaus met rundergehakt, tomaat en verse kruiden.", 8.0, "2026-05-01",
        listOf(
            RecipeIngredient("Penne", 400.0, "g"), RecipeIngredient("Rundergehakt", 500.0, "g"), RecipeIngredient("Rode ui", 1.0, "pcs"),
            RecipeIngredient("Tomatenblokjes", 800.0, "ml"), RecipeIngredient("Olijfolie", 1.5, "tbsp"), RecipeIngredient("Basilicum", 1.0, "pinch", true),
        ),
        listOf(
            RecipeStep("Snijd de ui fijn en verhit de olijfolie in een ruime pan.", 1),
            RecipeStep("Bak het rundergehakt 6-7 minuten rul met de ui.", 2),
            RecipeStep("Voeg de tomatenblokjes toe en laat de saus 30 minuten zachtjes pruttelen.", 3),
        ),
    )
    private val rows = listOf(
        bolognese.row(),
        Recipe(1, "Gegrilde kip met tomatensalsa", 30.0, "Mexicaans", "to try", "Gegrilde kip met verse tomatensalsa.", null),
        Recipe(3, "Shakshuka", 20.0, "Midden-Oosters", "needs tweak", "Eieren gepocheerd in een pittige tomatensaus met paprika, ui en komijn.", 9.0),
        Recipe(4, "Vegetarische curry met kikkererwten en een lange naam die niet past", null, "Indiaas", "failure", null, 4.0),
        Recipe(5, "Zelfgemaakte pizza", 90.0, "Italiaans", "archived", "Met een bodem die een nacht rust.", 10.0),
    )
    private val wines = listOf(
        Wine(1, "Château Margaux", "red", "Cabernet Sauvignon", 2015, "Frankrijk, Bordeaux", "wine_shop", 9.0, "Heerlijke volle smaak, perfect bij rood vlees.", "/api/uploads/x.jpg", "2026-04-02 10:00:00"),
        Wine(2, "Cloudy Bay", "white", "Sauvignon Blanc", 2021, "Nieuw-Zeeland, Marlborough", "online", 8.0, "Fris, met tonen van passievrucht."),
        Wine(3, "Moët & Chandon", "sparkling", "Chardonnay", null, "Frankrijk, Champagne", null, null, null),
        Wine(4, "Whispering Angel", "rose", "Grenache", 2022, "Frankrijk, Provence", "gift", 7.0, null),
        Wine(5, "Sauternes", "dessert", "Sémillon", 2017, null, null, 10.0, null),
    )

    @Before fun fill() {
        core = testCore(server)
    }

    @After fun stop() = server.close()

    private fun open(navigate: (String) -> Unit = {}, content: @Composable () -> Unit) {
        runBlocking {
            core.store.open(core.session.owner)
            core.store.put(RecipesDocs.recipes, rows)
            core.store.put(RecipesDocs.wines, wines)
            core.store.put(RecipesDocs.recipe(2), bolognese)
        }
        rule.show(core, navigate, content)
        rule.waitUntil(8_000) { rule.onAllNodesWithText("", substring = true).fetchSemanticsNodes().size > 3 }
        rule.mainClock.advanceTimeBy(1_000)
    }

    @Test fun list() {
        val visited = mutableListOf<String>()
        open({ visited += it }) { RecipesScreen() }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Shakshuka").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("list")
        rule.onNodeWithText("Shakshuka").performClick()
        assertEquals(listOf("/recipes/3"), visited)
        rule.onNode(hasContentDescription("Zoeken")).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNode(hasContentDescription("Zoek op naam, keuken of ingrediënt")).performTextInput("penn")
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Shakshuka").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Klassieke pasta bolognese").assertExists()
        rule.shot("list-search")
    }

    @Test fun quick() {
        open { RecipesScreen() }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Shakshuka").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Shakshuka").performTouchInput { longClick() }
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("quick")
        rule.onNode(hasTextExactly("mislukt")).performClick()
        rule.waitUntil(8_000) { core.store.pending.value.any { it.change.kind == "recipe.status" } }
        rule.onNodeWithText("Verwijder").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("delete")
    }

    @Test fun kitchen() {
        open { EditRecipeScreen(2) }
        rule.onNode(hasContentDescription("Keuken")).performTextReplacement("ma")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("kitchen")
        rule.onNodeWithText("Marokkaans").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Maleisisch").assertDoesNotExist()
        rule.onNode(hasContentDescription("Keuken")).assertTextContains("Marokkaans")
    }

    @Test fun detail() {
        open { RecipeScreen(2) }
        rule.shot("detail")
    }

    @Test fun cook() {
        open { CookScreen(2) }
        rule.shot("cook-ready")
        rule.onNodeWithText("Beginnen").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Volgende stap").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Stap 2 van 3").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("cook-step")
        rule.onNodeWithText("Volgende stap").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Afronden").performClick()
        rule.waitForIdle()
        rule.shot("cook-last")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h1900dp-420dpi") fun newRecipe() {
        open { NewRecipeScreen() }
        rule.onNodeWithText("Recept Aanmaken").performClick()
        rule.onNodeWithText("Receptnaam is verplicht.").assertExists()
        rule.shot("new")
        rule.onNodeWithText("Ingrediënt toevoegen").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNode(hasContentDescription("Ingrediënt")).performTextInput("400 g penne")
        rule.onNode(hasContentDescription("Ingrediënt")).performImeAction()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Penne").assertExists()
        rule.onNode(hasContentDescription("Hoeveelheid")).assertTextContains("400")
        rule.onNode(hasContentDescription("Hoeveelheid")).performTextReplacement("0")
        rule.onNodeWithText("Hoeveelheid moet groter zijn dan 0.").assertExists()
        rule.onNode(hasContentDescription("Optioneel")).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("new-ingredient")
    }

    @Test fun edit() {
        open { EditRecipeScreen(2) }
        rule.shot("edit")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h1900dp-420dpi") fun editTall() {
        open { EditRecipeScreen(2) }
        rule.shot("edit-tall")
    }

    @Test fun import() {
        open { NewRecipeScreen("Tomatensoep\n1 kg tomaten") }
        rule.shot("import")
    }

    @Test fun wines() {
        open { WinesScreen() }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Cloudy Bay").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("wines")
        rule.onNodeWithText("Château Margaux").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("wine-sheet")
    }

    @Test fun deleteWine() {
        open { WinesScreen() }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Cloudy Bay").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasContentDescription("Château Margaux verwijderen")).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.shot("wine-delete")
        rule.onNodeWithText("Verwijder").performClick()
        rule.waitUntil(8_000) { core.store.pending.value.any { it.change.kind == "wine.delete" } }
    }

    @Test fun empty() {
        open { WinesScreen("bestaat niet") }
        rule.shot("wines-empty")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h1400dp-420dpi") fun editWine() {
        open { EditWineScreen(1) }
        rule.shot("wine-edit")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-420dpi") fun newWineSmall() {
        open { NewWineScreen() }
        rule.onNodeWithText("Wijn Opslaan").performClick()
        rule.shot("wine-new-small")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-420dpi") fun listSmallLargeText() {
        open { LargeText { RecipesScreen() } }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Shakshuka").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("list-small-large")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w900dp-h700dp-240dpi") fun winesTablet() {
        open { WinesScreen() }
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Cloudy Bay").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("wines-tablet")
    }
}

@Composable
private fun LargeText(content: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 1.6f), content = content,
    )
}
