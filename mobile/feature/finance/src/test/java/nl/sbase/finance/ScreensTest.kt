package nl.sbase.finance

import android.app.Application
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import java.time.LocalDate
import nl.sbase.core.app.Core
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.SbTheme
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi", application = Application::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val server = FakeServer()
    private val sample = Sample(LocalDate.now())

    @After fun stop() = server.close()

    private fun open(tab: FinanceTab, awaited: String): Core {
        sample.serve(server)
        val core = testCore(server)
        rule.show(core) { SbTheme(FinPalette) { FinanceScreen(tab) } }
        rule.waitUntil(20_000) { rule.onAllNodesWithText(awaited, substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_500)
        return core
    }

    @Test fun overview() {
        open(FinanceTab.Overview, "UITGAVEN")
        rule.shot("finance-overview")
        rule.onNodeWithContentDescription(nl.sbase.core.text.t("finance.period.previousMonth")).performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithContentDescription(nl.sbase.core.text.t("finance.chart.label")).performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(120f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(40f, 0f))
        }
        rule.mainClock.advanceTimeBy(800)
        rule.shot("finance-scrub")
        rule.onNodeWithContentDescription(nl.sbase.core.text.t("finance.chart.label")).performTouchInput { up() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("uitgegeven van", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("uitgegeven van", substring = true).performScrollTo()
        rule.mainClock.advanceTimeBy(800)
        rule.shot("finance-overview-below")
        rule.onNodeWithText("UITGAVEN").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-breakdown")
    }

    @Test fun overviewAllTime() {
        open(FinanceTab.Overview, "UITGAVEN")
        rule.onNodeWithText("Alles").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-overview-all")
        rule.onNodeWithText("Eigen").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-overview-custom")
    }

    @Test fun activity() {
        open(FinanceTab.Activity, "AANTAL")
        rule.onNodeWithContentDescription(nl.sbase.core.text.t("finance.period.previousMonth")).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Filmdienst").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("Supermarkt", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("finance-activity")
        rule.onNodeWithContentDescription("Zoeken").performClick()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("film")
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Filmdienst").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Filmdienst").onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("finance-search")
        rule.onNodeWithContentDescription("Datum").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("finance-search-date")
    }

    @Test fun subscriptions() {
        open(FinanceTab.Subscriptions, "Filmdienst")
        rule.shot("finance-subscriptions")
        rule.onNodeWithText("Filmdienst").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-subscription-open")
        rule.onNodeWithText("Abonnement verwijderen").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithText("Behouden").performScrollTo()
        rule.shot("finance-subscription-delete")
        rule.onNodeWithText("Behouden").performClick()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        rule.onNodeWithText("Abonnement toevoegen").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithContentDescription("Zoek op ontvanger of omschrijving").performTextInput("boekhandel")
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Bestelling", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Bestelling", substring = true).onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-subscription-add")
    }

    @Test fun accounts() {
        open(FinanceTab.Accounts, "Betaalrekening")
        rule.shot("finance-accounts")
        rule.onAllNodesWithText("Saldoverloop").onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-accounts-history")
        rule.onAllNodesWithText("Betaalrekening").onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-account-editor")
    }

    @Test fun empty() {
        sample.serve(server, sample.data.copy(accounts = emptyList(), observations = emptyList()))
        rule.show(testCore(server)) { SbTheme(FinPalette) { FinanceScreen() } }
        rule.waitUntil(20_000) { rule.onAllNodesWithText("Nog geen gegevens").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-empty")
    }

    @Test fun settings() {
        val core = open(FinanceTab.Settings, "Maandbudget")
        rule.shot("finance-settings")
        kotlinx.coroutines.runBlocking { Hub.of(core).importer.load(Statement("voorbeeld.csv", sample.csv())) }
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithText("voorbeeld.csv").performScrollTo()
        rule.shot("finance-import")
        rule.onNodeWithText("Gevarenzone").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-danger")
        rule.onNodeWithText("Alle gegevens verwijderen…").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-wipe")
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-320dpi", application = Application::class)
    fun small() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        open(FinanceTab.Overview, "UITGAVEN")
        rule.shot("finance-small-overview")
        rule.onNodeWithText("Abo's").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-small-subscriptions")
        rule.onNodeWithText("Activiteit").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-small-activity")
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w1100dp-h760dp-land-240dpi", application = Application::class)
    fun tablet() {
        open(FinanceTab.Overview, "UITGAVEN")
        rule.shot("finance-tablet-overview")
        rule.onNodeWithText("Rekeningen").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        rule.shot("finance-tablet-accounts")
    }
}
