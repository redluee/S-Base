package nl.sbase.finance

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import nl.sbase.core.app.Core
import nl.sbase.core.store.Change
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@Serializable private data class Side(val totalCents: Long? = null)
@Serializable private data class Comparison(val changeCents: Long? = null)
@Serializable private data class Amounts(val incomeCents: Long, val spendingCents: Long, val transactionCount: Int, val excludedCount: Int)
@Serializable private data class Answer(val startDate: String, val endDate: String, val start: Side, val end: Side, val comparison: Comparison, val activity: Amounts? = null, val budget: MonthBudget? = null)

/** Imports made-up statements in an empty account, compares everything the phone calculates, and removes it all again. */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    @Test fun everythingAgreesWithTheServer(): Unit = runBlocking {
        val core = liveCore()
        assertNull(core.store.refresh(FinanceDocs.data))
        assumeTrue("The test account has finance data of its own", core.store.peek(FinanceDocs.data)!!.accounts.isEmpty())
        val hub = Hub.of(core)
        try {
            val sample = Sample(LocalDate.parse(core.store.peek(FinanceDocs.data)!!.today))
            import(hub, Statement("voorbeeld.csv", sample.csv()))
            assertEquals(sample.rows.size, hub.ledger.state.value.book!!.rows.size)
            import(hub, Statement("voorbeeld.xml", Sample.camt(LocalDate.parse(core.store.peek(FinanceDocs.data)!!.today))), newAccounts = true)
            val book = hub.ledger.state.value.book!!
            assertEquals(sample.rows.size + 1, book.rows.size)
            assertEquals(4, core.store.peek(FinanceDocs.data)!!.accounts.size + 1)
            assertTrue(core.store.peek(FinanceDocs.subscriptions)!!.entries.size >= 3)
            changes(core, hub)
            compareReports(core, hub)
        } finally {
            wipe(core, hub.ledger)
        }
        assertTrue(core.store.peek(FinanceDocs.data)!!.accounts.isEmpty())
        assertTrue(hub.ledger.state.value.book!!.rows.isEmpty())
    }

    private suspend fun import(hub: Hub, file: Statement, newAccounts: Boolean = false) {
        hub.importer.load(file)
        val ready = hub.importer.stage.value
        assertTrue("$ready", ready is ImportStage.Ready)
        if (newAccounts) for ((key, choice) in (ready as ImportStage.Ready).choices) {
            val source = ready.preview.sources.first { it.sourceKey == key }
            hub.importer.choose(key, defaultChoice(source, FinanceData(), Target.New, choice.name.ifEmpty { "Derde" }))
        }
        hub.importer.save()
        val done = withTimeout(60_000) { hub.importer.stage.first { it is ImportStage.Done || it is ImportStage.Failed || (it as? ImportStage.Ready)?.message != null } }
        assertTrue("$done", done is ImportStage.Done)
        withTimeout(60_000) { hub.ledger.sync(force = true) }
        assertNull(hub.ledger.state.value.error)
    }

    private suspend fun changes(core: Core, hub: Hub) {
        val book = hub.ledger.state.value.book!!
        suspend fun entry(name: String) = core.store.peek(FinanceDocs.subscriptions)!!.entries.first { it.name == name }

        /** The phone must show at once what the server makes of it. */
        suspend fun send(change: Change) {
            core.store.submit(change)
            val data = core.store.peek(FinanceDocs.data)
            val subscriptions = core.store.peek(FinanceDocs.subscriptions)
            Outbox(core.api, core.store).flush()
            assertTrue("${change.kind}: ${core.store.pending.value}", core.store.pending.value.isEmpty())
            assertNull(core.store.refresh(FinanceDocs.data))
            assertNull(core.store.refresh(FinanceDocs.subscriptions))
            assertEquals(change.kind, core.store.peek(FinanceDocs.data), data)
            // The order of merged payees has no meaning.
            fun Subscriptions?.sorted() = this?.run { copy(entries = entries.map { it.copy(sourceKeys = it.sourceKeys.sorted()) }) }
            assertEquals(change.kind, core.store.peek(FinanceDocs.subscriptions).sorted(), subscriptions.sorted())
        }

        val account = core.store.peek(FinanceDocs.data)!!.accounts.first()
        send(FinanceChanges.budget(85_050))
        send(FinanceChanges.appearance(account.id, "Dagelijks", "coin", "pink"))
        send(FinanceChanges.appearance(account.id, account.originalName ?: account.name, null, null))
        send(FinanceChanges.rename(entry("Filmdienst"), "Films"))
        send(FinanceChanges.setInactive(entry("Films"), true))
        send(FinanceChanges.setInactive(entry("Films"), false))
        send(FinanceChanges.remove(entry("Sportclub Noord")))
        val asOf = core.store.peek(FinanceDocs.subscriptions)!!.asOf
        suspend fun add(name: String, cadence: Cadence) {
            val row = book.rows.first { it.name == name }
            val rows = book.rows.filter { book.keyOf(it) == book.keyOf(row) }
            send(FinanceChanges.add(row, cadence, subscriptionFrom(rows, cadence, book.lastImported.getValue(row.accountId), asOf)))
        }
        add("Sportclub Noord", Cadence.Quarterly)
        add("Café Het Plein", Cadence.Irregular)
        send(FinanceChanges.merge(listOf(entry("Films").id, entry("Café Het Plein").id), "Uitjes", book.lastImported))
        send(FinanceChanges.merge(listOf(entry("Uitjes").id, entry("Energie Voorbeeld BV").id), "Samen", book.lastImported))
        val merged = entry("Samen")
        val page = core.api.get<TransactionPage>("/finance/subscriptions/${merged.id}/transactions?page=1")
        assertEquals(page.total, book.payments(merged).size)
        assertEquals(page.entries.map { it.id }, book.payments(merged).take(page.entries.size).map { it.id })
    }

    private suspend fun compareReports(core: Core, hub: Hub) {
        val data = core.store.peek(FinanceDocs.data)!!
        val subscriptions = core.store.peek(FinanceDocs.subscriptions)!!
        val book = hub.ledger.state.value.book!!
        val today = LocalDate.parse(data.today)
        val earliest = earliestDate(data, today)
        val month = Period.initial(today)
        val queries = listOf(
            month to "period=month&date=$today", month.step(-1) to "period=month&date=${month.step(-1).end(today)}",
            month.copy(mode = PeriodMode.Year).step(-1) to "period=year&date=${today.year - 1}-12-31",
            month.copy(mode = PeriodMode.All) to "period=all",
            month.copy(mode = PeriodMode.Custom, from = today.minusDays(40), to = today.minusDays(3)) to "period=custom&start=${today.minusDays(40)}&date=${today.minusDays(3)}",
        )
        for ((period, query) in queries) {
            val server = core.api.get<Answer>("/finance/dashboard?$query")
            val own = buildReport(book, period, earliest, today)
            assertEquals(query, server.startDate to server.endDate, own.start.toString() to own.end.toString())
            assertEquals(query, listOf(server.start.totalCents, server.end.totalCents, server.comparison.changeCents), listOf(own.opening, own.closing, own.changeCents))
            assertEquals(
                query, server.activity?.run { listOf(incomeCents, spendingCents, excludedCount.toLong()) },
                own.activity.takeIf { it.count > 0 }?.run { listOf(incomeCents, spendingCents, transfers.toLong()) },
            )
            if (period.mode == PeriodMode.Month) assertNull(core.store.refresh(FinanceDocs.month(own.end)))
            if (period == month) {
                assertEquals(server.budget!!.spendingCents, book.budgetRows(own.start, own.end, subscriptions).sumOf { -it.amountCents })
                assertNull(core.store.refresh(FinanceDocs.budgetRows(own.end, 1)))
            }
            for (income in listOf(true, false)) {
                val doc = FinanceDocs.breakdown(income, own.start, own.end)
                assertNull(core.store.refresh(doc))
                val theirs = core.store.peek(doc)!!
                val ours = localBreakdown(book.between(own.start, own.end), income)
                assertEquals(theirs.totalCents, ours.totalCents)
                assertEquals(theirs.transactionCount, ours.transactionCount)
                assertEquals(breakdownItems(theirs).map { it.name to it.totalCents }.toSet(), breakdownItems(ours).map { it.name to it.totalCents }.toSet())
            }
        }
    }
}
