package nl.sbase.finance

import java.time.LocalDate
import kotlin.system.measureTimeMillis
import nl.sbase.core.net.AppJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    private val today = LocalDate.of(2027, 1, 1)
    private val sample = Sample(today)
    private val book = sample.book

    @Test fun historySurvivesStorage() {
        val again = AppJson.decodeFromString(HistorySerializer, AppJson.encodeToString(HistorySerializer, sample.history))
        assertEquals(sample.history.days, again.days)
        for ((before, after) in sample.history.tracks.zip(again.tracks)) {
            assertEquals(before.account, after.account)
            assertTrue(before.balances.contentEquals(after.balances))
            assertTrue(before.lastSeen.contentEquals(after.lastSeen))
        }
        assertTrue(Book(sample.rows, again).matches(sample.data, TransactionPage(sample.rows.take(1), sample.rows.size)))
        assertFalse(book.matches(sample.data.copy(observations = sample.data.observations.dropLast(1) + Observation(2, today.toString(), 1)), null))
        assertFalse(book.matches(sample.data, TransactionPage(sample.rows.take(1), sample.rows.size + 1)))
    }

    @Test fun reportAddsUp() {
        for (period in listOf(Period.initial(today), Period.initial(today).step(-1), Period.initial(today).copy(mode = PeriodMode.Year).step(-1))) {
            val report = buildReport(book, period, sample.history.start, today)
            val own = sample.payments.filter { it.date >= report.start && it.date <= report.end }
            assertEquals(own.sumOf { it.cents }, report.changeCents)
            assertEquals(own.filter { it.other == null && it.cents > 0 }.sumOf { it.cents }, report.activity.incomeCents)
            assertEquals(own.filter { it.other == null && it.cents < 0 }.sumOf { -it.cents }, report.activity.spendingCents)
            assertEquals(own.count { it.other != null }, report.activity.transfers)
            assertEquals(report.closing, report.totals.last())
            assertEquals(report.changeCents, report.activity.incomeCents - report.activity.spendingCents)
        }
        val all = buildReport(book, Period.initial(today).copy(mode = PeriodMode.All), sample.history.start, today)
        assertEquals(sample.history.days, all.days)
        assertEquals(sample.payments.sumOf { it.cents }, all.closing)
    }

    @Test fun unknownBalancesAreNotGuessed() {
        val start = today.minusDays(2)
        val late = Account(9, "Later", openingDate = today.minusDays(1).toString())
        val history = History(start, 3, listOf(
            Track(Account(1, "Een", openingDate = start.toString()), longArrayOf(100, 200, 200), IntArray(3) { start.toEpochDay().toInt() + minOf(it, 1) }),
            Track(late, longArrayOf(Track.UNKNOWN, Track.UNKNOWN, 50), intArrayOf(Track.NEVER, Track.NEVER, today.toEpochDay().toInt())),
        ))
        val report = buildReport(Book(emptyList(), history), Period(PeriodMode.Custom, today, start, today), start, today)
        assertEquals(listOf(100L, null, 250L), report.totals)
        assertNull(report.changeCents)
        assertEquals(start.plusDays(1) to null, report.dateAt(1) to dayChange(report, 2))
    }

    @Test fun activityGroupsAndSorts() {
        val rows = book.between(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        val byDay = buildActivity(rows, null, Sort.Newest, Grouping.Day)
        assertEquals(rows.size, byDay.count)
        val days = byDay.items.filterIsInstance<ActivityItem.Header>().map { it.key }
        assertEquals(days.sortedDescending(), days)
        assertEquals(days.sorted(), buildActivity(rows, null, Sort.Oldest, Grouping.Day).items.filterIsInstance<ActivityItem.Header>().map { it.key })
        val out = buildActivity(rows, Kind.Out, Sort.Largest, Grouping.None)
        assertEquals("Woonstichting Voorbeeld", (out.items.first() as ActivityItem.Row).entry.name)
        assertEquals(0L, out.incomeCents)
        val moved = buildActivity(rows, Kind.Transfer, Sort.Newest, Grouping.Type).items.first() as ActivityItem.Header
        assertEquals(0L to 70_000L, moved.netCents to moved.movedCents)
    }

    @Test fun searchLooksEverywhere() {
        assertEquals(sample.rows.count { it.name == "Filmdienst" }, Search("film abonnement").matching(book).size)
        assertEquals(sample.rows.count { it.amountCents == -98_500L }, Search(min = "985", max = "985,00").matching(book).size)
        assertTrue(Search(from = LocalDate.of(2026, 12, 24)).matching(book).all { it.date == "2026-12-24" })
        assertEquals("finance.search.amountOrder", Search(min = "10", max = "5").error)
        assertTrue(Search(min = "x").matching(book).isEmpty())
    }

    @Test fun subscriptionsReactToEveryChange() {
        val before = sample.subscriptions
        val film = before.entries.first { it.name == "Filmdienst" }
        val sport = before.entries.first { it.name == "Sportclub Noord" }
        val off = reduceSubscriptions(before, FinanceChanges.setInactive(film, true))!!
        assertEquals(before.monthlyCents - film.monthlyCents, off.monthlyCents)
        assertTrue(off.entries.first { it.id == film.id }.inactive)
        assertEquals("Films", reduceSubscriptions(before, FinanceChanges.rename(film, "Films"))!!.entries.first { it.id == film.id }.name)
        val one = reduceSubscriptions(before, FinanceChanges.merge(listOf(film.id, sport.id), "Samen", book.lastImported))!!
        val merged = one.entries.first { it.name == "Samen" }
        assertEquals(film.totalCents + sport.totalCents, merged.totalCents)
        assertEquals(before.entries.size - 1, one.entries.size)
        assertEquals(film.paymentCount + sport.paymentCount, book.payments(merged).size)
        val without = reduceSubscriptions(before, FinanceChanges.remove(film))!!
        assertEquals(before.entries.size - 1, without.entries.size)
        val row = sample.rows.first { it.name == "Filmdienst" }
        assertEquals(before, reduceSubscriptions(without, FinanceChanges.add(row, Cadence.Monthly, film)))
        assertEquals(40_000L, reduceData(sample.data, FinanceChanges.budget(40_000))!!.monthlyBudgetCents)
        assertNull(reduceData(sample.data, FinanceChanges.budget(null))!!.monthlyBudgetCents)
        assertEquals("pink", reduceData(sample.data, FinanceChanges.appearance(1, "Nieuw", null, "pink"))!!.accounts[0].color)
    }

    @Test fun staysFastWithYearsOfRows() {
        val many = (1L..60_000L).map { Transaction(it, it % 3, today.minusDays(it / 8).toString(), if (it % 9 == 0L) 250_000 else -(it % 9000 + 1), "Winkel ${it % 400}", "Omschrijving $it") }
        val large = Book(many, sample.history)
        large.texts
        val spent = measureTimeMillis {
            buildActivity(Search("winkel 39").matching(large), null, Sort.Largest, Grouping.Source)
            buildActivity(large.rows, null, Sort.Newest, Grouping.Day)
        }
        assertTrue("$spent ms", spent < 2_000)
        assertEquals(8, large.between(today.minusDays(5), today.minusDays(5)).size)
    }
}
