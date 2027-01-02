package nl.sbase.cashflow

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import nl.sbase.core.app.Core
import nl.sbase.core.text.t
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.show
import nl.sbase.testkit.shot
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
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
    private val went = mutableListOf<String>()

    @After fun stop() = server.close()

    private fun open(awaited: String, sample: Sample = Sample(), content: @Composable () -> Unit): Core {
        sample.serve(server)
        val core = testCore(server)
        rule.show(core, { went += it }, content)
        await(awaited)
        return core
    }

    private fun settle() = rule.mainClock.advanceTimeBy(1_500)

    private fun await(text: String) {
        rule.waitUntil(20_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        settle()
    }

    private fun down() {
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 300) }
        settle()
    }

    private fun home(section: Section, vararg query: Pair<String, String>) = @Composable { CashflowHome(section, Query(query.toMap())) }

    @Test fun overview() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        rule.shot("overview")
        down()
        rule.shot("overview-below")
    }

    @Test fun overviewOfNewcomer() {
        server.answer = { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/kor") -> nl.sbase.testkit.json("{}")
                path.endsWith("/dashboard") -> nl.sbase.testkit.json("{}")
                else -> nl.sbase.testkit.json("[]")
            }
        }
        rule.show(testCore(server), { went += it }, home(Section.Overview))
        rule.waitUntil(20_000) { server.seen.size >= 5 }
        settle()
        rule.shot("overview-empty")
    }

    @Test fun invoices() {
        open("Gemeente", content = home(Section.Invoices))
        rule.shot("invoices")
        rule.onAllNodesWithText("Gemeente Teststad").onFirst().performTouchInput { longClick() }
        settle()
        rule.shot("invoices-menu")
    }

    @Test fun invoicesFiltered() {
        open("Bakkerij", content = home(Section.Invoices, "q" to "bakkerij", "status" to Status.PAID))
        rule.shot("invoices-filtered")
    }

    @Test fun invoice() {
        open("Gemeente", content = { InvoiceScreen(99) })
        rule.shot("invoice")
        down()
        rule.shot("invoice-below")
        rule.onAllNodesWithText(t("Markeer als betaald")).onFirst().performScrollTo().performClick()
        settle()
        rule.shot("invoice-paid-sheet")
    }

    @Test fun invoiceWithGaps() {
        open("Stichting", content = { InvoiceScreen(97) })
        rule.shot("invoice-gaps")
    }

    @Test fun form() {
        open("Bakkerij", content = { InvoiceFormScreen(Query(mapOf("edit" to "100"))) })
        rule.shot("form")
        down()
        rule.shot("form-below")
        down()
        rule.shot("form-settings")
    }

    @Test fun newForm() {
        open(t("Zoek of selecteer klant"), content = { InvoiceFormScreen(Query()) })
        rule.shot("form-new")
    }

    @Test fun expenses() {
        open("Hosting", content = home(Section.Expenses))
        rule.shot("expenses")
        rule.onAllNodesWithText("Treinkaartje Teststad").onFirst().performClick()
        settle()
        rule.shot("expense")
    }

    @Test fun expensesPerCategory() {
        open("Hosting", content = home(Section.Expenses))
        rule.onAllNodesWithText("Per categorie").onFirst().performClick()
        settle()
        rule.shot("expenses-categories")
    }

    @Test fun mail() {
        open("Gemeente", content = { nl.sbase.core.ui.SbTheme(nl.sbase.core.ui.FinPalette) { MailSheet(Sample().invoices[1], true, null, {}, {}) } })
        rule.shot("mail")
    }

    @Test fun clientForm() {
        open("Klant bewerken", content = { nl.sbase.core.ui.SbTheme(nl.sbase.core.ui.FinPalette) { ClientSheet(Sample().clients[1], {}) {} } })
        rule.shot("client-form")
    }

    @Test fun sharedReceipt() {
        val file = java.io.File(androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>().cacheDir, "bon.pdf").apply { writeText("%PDF-1.4") }
        open("bon.pdf", content = home(Section.Expenses, "share" to android.net.Uri.fromFile(file).toString()))
        rule.shot("expense-shared")
    }

    @Test fun deletedExpenseComesBack() {
        val core = open("Hosting", content = home(Section.Expenses))
        fun count() = kotlinx.coroutines.runBlocking { core.store.peek(CashflowDocs.expenses)!!.size }
        rule.onAllNodesWithText("Laptopstandaard").onFirst().performTouchInput { swipeLeft(startX = right - 5f, endX = left - 200f, durationMillis = 300) }
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(t("app.undo"), substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(13, count())
        settle()
        rule.shot("expense-swiped")
        rule.onAllNodesWithContentDescription(t("app.undo"), substring = true).onFirst().performClick()
        rule.waitUntil(5_000) { count() == 14 }
        settle()
        assertEquals("the row is back", true, rule.onAllNodesWithText("Laptopstandaard").fetchSemanticsNodes().isNotEmpty())
        rule.shot("expense-back")
    }

    @Test fun filters() {
        open("Gemeente", content = home(Section.Invoices))
        rule.onAllNodesWithContentDescription(t("cashflow.filterAndSort"), substring = true).onFirst().performClick()
        settle()
        rule.shot("invoices-filters")
    }

    @Test fun monthTable() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        assertEquals(1, rule.onAllNodesWithContentDescription("Per maand").fetchSemanticsNodes().size)
        rule.onAllNodesWithText(t("cashflow.showTable")).onFirst().performClick()
        settle()
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performTouchInput { swipeUp(bottom, bottom - 900f, 600) }
        settle()
        rule.shot("month-table")
    }

    @Test fun invoiceMadeOffline() {
        sampleOffline()
        rule.onAllNodesWithText("Bakkerij De Korenbloem").onFirst().performClick()
        settle()
        rule.onAllNodesWithContentDescription("Omschrijving").onFirst().performTextInput("Advies")
        rule.onAllNodesWithContentDescription("Aantal").onFirst().performTextInput("2,5")
        settle()
        rule.shot("form-typed")
        rule.onAllNodesWithText("Als concept").onFirst().performClick()
        settle()
        rule.shot("form-saved")
        rule.waitUntil(5_000) { rule.waitForIdle(); offline.store.pending.value.isNotEmpty() }
        val made = kotlinx.coroutines.runBlocking { offline.store.peek(CashflowDocs.invoices)!!.first { it.id < 0 } }
        assertEquals(nextNumber(Sample().invoices.map { it.invoiceNumber }), made.invoiceNumber)
        assertEquals(206.25, made.total, 0.0)
    }

    private lateinit var offline: Core
    private fun sampleOffline() {
        offline = open(t("Zoek of selecteer klant"), content = { InvoiceFormScreen(Query()) })
        rule.onAllNodesWithContentDescription("Klant").onFirst().performClick()
        settle()
    }

    @Test fun formLineOpen() {
        open("Bakkerij", content = { InvoiceFormScreen(Query(mapOf("edit" to "100"))) })
        rule.onAllNodesWithText("Korting 10%").onFirst().performClick()
        settle()
        rule.shot("form-line")
        rule.onAllNodesWithText("Nummer en datum").onFirst().performScrollTo().performClick()
        settle()
        down()
        rule.shot("form-number")
    }

    @Test fun newExpense() {
        open("Hosting", content = home(Section.Expenses, "new" to "1"))
        rule.shot("expense-new")
    }

    @Test fun clients() {
        open("Gemeente", content = home(Section.Clients))
        rule.shot("clients")
        rule.onAllNodesWithText("Gemeente Teststad").onFirst().performClick()
        settle()
        rule.shot("client")
    }

    @Test fun projects() {
        open("Nieuwe website", content = home(Section.Projects))
        rule.shot("projects")
        rule.onAllNodesWithText("Nieuwe website").onFirst().performClick()
        settle()
        rule.shot("project")
    }

    @Test fun business() {
        open("Studio Voorbeeld", Sample(nearLimit = true), home(Section.Business))
        rule.shot("business")
        rule.onAllNodesWithText("Studio Voorbeeld").onFirst().performClick()
        settle()
        rule.shot("trade-name")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f)
    fun smallWithLargeText() {
        open("Gemeente", content = home(Section.Invoices))
        rule.shot("small-invoices")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f)
    fun smallOverview() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        rule.shot("small-overview")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f)
    fun smallForm() {
        open("Bakkerij", content = { InvoiceFormScreen(Query(mapOf("edit" to "100"))) })
        rule.shot("small-form")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f)
    fun smallInvoice() {
        open("Gemeente", content = { InvoiceScreen(99) })
        rule.shot("small-invoice")
    }

    private fun press(text: String) {
        rule.onAllNodesWithText(text).onFirst().performClick()
        settle()
    }

    /** What is on the screen this many milliseconds after [start]. */
    private fun frames(name: String, vararg millis: Long, start: () -> Unit) {
        rule.mainClock.autoAdvance = false
        start()
        var at = 0L
        for (moment in millis) {
            rule.mainClock.advanceTimeBy(moment - at)
            at = moment
            rule.shot("$name-$moment")
        }
        rule.mainClock.autoAdvance = true
    }

    @Test fun overviewComesIn() {
        open("Gemeente", content = home(Section.Invoices))
        frames("motion-overview", 100, 250, 500) { rule.onAllNodesWithText(t(Section.Overview.label)).onFirst().performClick() }
    }

    @Test fun otherYears() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        frames("motion-year", 100, 300) { rule.onAllNodesWithContentDescription(t("cashflow.app.previousYear")).onFirst().performClick() }
        settle()
        rule.shot("overview-last-year")
        rule.onAllNodesWithText((java.time.LocalDate.now().year - 1).toString()).onFirst().performClick()
        settle()
        rule.shot("overview-years")
    }

    @Test fun moreSections() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        press(t("cashflow.nav.more"))
        rule.shot("more")
    }

    @Test fun clientOrder() {
        open("Gemeente", content = home(Section.Clients))
        press(ClientSort.entries.first().label)
        rule.shot("clients-sort")
        press(ClientSort.entries.last().label)
        rule.shot("clients-sorted")
    }

    @Test fun projectIsRemoved() {
        open("Nieuwe website", content = { nl.sbase.core.ui.SbTheme(nl.sbase.core.ui.FinPalette) { DeleteProject(Sample().projects.first(), {}) {} } })
        rule.shot("project-delete")
        press(t("cashflow.deleteInvoicesToo"))
        assertEquals(1, rule.onAllNodesWithText(t("cashflow.deleteProjectAndInvoices")).fetchSemanticsNodes().size)
    }

    @Test fun overTheLimit() {
        open("Studio Voorbeeld", Sample(overLimit = true), home(Section.Business))
        rule.shot("business-over")
        rule.onAllNodesWithText(t("cashflow.kor.howItWorks")).onFirst().performScrollTo().performClick()
        settle()
        rule.shot("business-kor-open")
    }

    @Test fun nothingFound() {
        open("Niets gevonden", content = home(Section.Invoices, "q" to "bestaat niet"))
        rule.shot("invoices-nothing")
    }

    @Test @Config(qualifiers = "nl-rNL-w1000dp-h700dp-240dpi")
    fun tablet() {
        open("Omzet minus uitgaven", content = home(Section.Overview))
        rule.shot("tablet-overview")
    }
}
