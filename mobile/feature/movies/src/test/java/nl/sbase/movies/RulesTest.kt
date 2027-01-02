package nl.sbase.movies

import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ports of the tests next to `frontend/src/app/movies` and of `movies-library.test.ts`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RulesTest {
    @Before
    fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun watched(id: String, last: String?, rating: Int? = null, count: Int = 1, runtime: Int? = 60, genres: List<String> = emptyList()) =
        WatchedItem(id, "Film $id", runtime = runtime, genres = genres, rating = rating, lastWatchedOn = last, watchCount = count)

    @Test
    fun formats() {
        assertEquals("2u 4m", Rules.runtime(124))
        assertEquals("2u", Rules.runtime(120))
        assertEquals("45m", Rules.runtime(45))
        assertEquals("", Rules.runtime(null))
        assertEquals("1 film", Rules.count(1))
        assertEquals("0 films", Rules.count(0))
        assertEquals("4,0", Rules.average(4.0))
        assertEquals("–", Rules.average(null))
        assertEquals("06" to "dec", Rules.dayMonth("2026-12-06"))
        assertEquals("mrt", Rules.dayMonth("2026-03-15")?.second)
        assertNull(Rules.dayMonth(null))
        assertEquals("Komedie", Rules.genre("Comedy"))
        assertEquals("Film-Noir", Rules.genre("Film-Noir"))
        assertEquals("perfect days", Rules.query("  perfect   days "))
        assertEquals(Rules.QUERY_MAX, Rules.query("a".repeat(150)).length)
    }

    @Test
    fun metaAndChips() {
        val film = Movie("tt0000001", "F", year = 2023, runtime = 124, genres = listOf("Comedy", "Music"), directors = listOf("Wim Wenders"), imdbRating = 7.9)
        assertEquals("2023 · 2u 4m", Rules.meta(film))
        assertEquals("2023 · Komedie · 2u 4m · Wim Wenders", Rules.fullMeta(film))
        assertEquals("2023 · Komedie · 2u 4m", Rules.fullMeta(film, director = false))
        assertEquals("", Rules.fullMeta(Movie("tt0000001", "F")))
        assertEquals(listOf("Komedie", "Muziek", "2u 4m", "Wim Wenders", "Japans", "IMDb 7,9"), Rules.chips(film, "ja"))
        assertEquals("XX", Rules.language("xx"))
        assertTrue(Rules.isLatin("Le Fabuleux Destin d'Amélie Poulain"))
        assertFalse(Rules.isLatin("千と千尋の神隠し"))
    }

    @Test
    fun watchDays() {
        val today = LocalDate.of(2026, 3, 1)
        assertEquals(LocalDate.of(2026, 2, 28), dayOf(When.yesterday, today, today))
        assertNull(dayOf(When.unknown, today, today))
        assertTrue(Rules.isWatchDay(LocalDate.of(1888, 1, 1), today))
        assertFalse(Rules.isWatchDay(LocalDate.of(1887, 12, 31), today))
        assertFalse(Rules.isWatchDay(today.plusDays(1), today))
        assertTrue(Rules.isTconst("tt0111161"))
        assertFalse(Rules.isTconst("tt01/../x"))
    }

    @Test
    fun historyIsNewestFirstAndMarksTheFirst() {
        val past = Rules.history(listOf(Watch(1, null, createdAt = 1), Watch(2, "2020-01-01"), Watch(3, "2024-05-05"), Watch(4, "2022-02-02")))
        assertEquals(listOf(3L, 4L, 2L, 1L), past.map { it.watch.id })
        assertEquals(listOf(2L), past.filter { it.isFirst }.map { it.watch.id })
        assertTrue(Rules.history(listOf(Watch(5, null))).single().isFirst)
    }

    /** Values made with the web version of these functions. */
    @Test
    fun drawingIsTheSameAsOnTheWeb() {
        assertEquals(0x811c9dc5L, Rules.hash(""))
        assertEquals(0xe40c292cL, Rules.hash("a"))
        assertEquals(0xbf9cf968L, Rules.hash("foobar"))
        val seeds = (1..300).map { Rules.art("tt" + it.toString().padStart(7, '0')) }
        assertEquals(5, seeds.map { it.palette }.toSet().size)
        assertEquals(3, seeds.map { it.shape }.toSet().size)
        assertEquals(2, seeds.map { it.mirrored }.toSet().size)
    }

    @Test
    fun watchlistSorts() {
        val items = listOf(
            WatchlistItem("tt1", "A", runtime = 120, addedAt = 1, match = null), WatchlistItem("tt2", "B", runtime = null, addedAt = 2, match = 60),
            WatchlistItem("tt3", "C", runtime = 90, addedAt = 3, match = 80),
        )
        fun ids(sort: Rules.Sort) = Rules.sorted(items, sort).map { it.tconst }
        assertEquals(listOf("tt3", "tt2", "tt1"), ids(Rules.Sort.added))
        assertEquals(listOf("tt3", "tt2", "tt1"), ids(Rules.Sort.match))
        assertEquals(listOf("tt3", "tt1", "tt2"), ids(Rules.Sort.runtime))
    }

    @Test
    fun statistics() {
        val all = listOf(
            watched("tt1", "2026-02-01", 5, 2, 120, listOf("Drama", "Comedy")), watched("tt2", "2025-02-01", 4, 1, 60, listOf("Drama")),
            watched("tt3", null, null, 1, 60, listOf("Horror")),
        )
        val ever = Rules.stats(all, null)
        assertEquals(6, ever.hours)
        assertEquals(4.5, ever.average!!, 0.0)
        assertEquals(listOf("Drama", "Comedy", "Horror"), ever.genres.map { it.genre })
        val year = Rules.stats(all, 2026, 4.4)
        assertEquals(1, year.films)
        assertEquals(4, year.hours)
        assertEquals(5.0, year.average!!, 0.0)
        assertNull(Rules.stats(emptyList(), 2026, 0.0).average)
    }

    @Test
    fun yearsAboveOlderFilms() {
        val rows = seenRows(listOf(watched("tt1", "2026-02-01"), watched("tt2", "2025-02-01"), watched("tt3", "2025-01-01"), watched("tt4", null)), 2026)
        assertEquals(listOf("tt1", "2025", "tt2", "tt3", "Datum onbekend", "tt4"), rows.map { if (it is SeenRow.Year) it.name else (it as SeenRow.Film).item.tconst })
    }

    @Test
    fun filters() {
        val film = watched("tt1", "2026-02-01", null, genres = listOf("Drama"))
        assertTrue(SeenFilter().accepts(film))
        assertTrue(SeenFilter("Drama", 0, 2026).accepts(film))
        assertFalse(SeenFilter(rating = 5).accepts(film))
        assertFalse(SeenFilter(year = 0).accepts(film))
    }

    @Test
    fun searchOnThePhone() {
        val films = listOf(
            Movie("tt1", "Amélie", "Le Fabuleux Destin d'Amélie Poulain", directors = listOf("Jean-Pierre Jeunet")),
            Movie("tt2", "De Lange Nacht"), Movie("tt3", "Nacht en dag"),
        ).associateBy { it.tconst }
        val library = Library(films = films, marks = mapOf("tt2" to Mark(onWatchlist = true)))
        fun ids(query: String) = library.search(query).map { it.tconst }
        assertEquals(listOf("tt1"), ids("amelie"))
        assertEquals(listOf("tt1"), ids("jeunet"))
        assertEquals(listOf("tt1"), ids("fabu pou"))
        assertEquals(listOf("tt2", "tt3"), ids("nacht"))
        assertEquals(emptyList<String>(), ids("acht"))
        assertEquals(emptyList<String>(), ids(" - "))
    }

    @Test
    fun aSwipeStopsWhereItShould() {
        assertEquals(50f, swiped(50f, 100f, left = true, right = true))
        assertEquals(110f, swiped(140f, 100f, left = true, right = true))
        assertEquals(-110f, swiped(-140f, 100f, left = true, right = true))
        assertEquals(0f, swiped(-50f, 100f, left = false, right = true))
        assertEquals(0f, swiped(50f, 100f, left = true, right = false))
    }

    @Test
    fun todayOnTheFirstTab() = assertEquals("za 2 jan", Rules.todayLabel(LocalDate.of(2027, 1, 2)))
}
