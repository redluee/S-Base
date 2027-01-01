package nl.sbase.movies

import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReducerTest {
    private val film = Movie("tt0000001", "Een film", year = 2020, runtime = 90, genres = listOf("Drama"))
    private fun item(id: String, last: String?) = WatchedItem(id, id, lastWatchedOn = last)
    private fun Change.answer(json: String) = copy(answer = AppJson.parseToJsonElement(json))

    @Test
    fun watchlistTakesInAndLetsGo() {
        val added = Watchlist(listOf(WatchlistItem("tt9", "Ander", runtime = 30))).after(Changes.watchlist(film, Mark(match = 77), true))
        assertEquals(listOf("tt0000001", "tt9"), added.items.map { it.tconst })
        assertEquals(77, added.items[0].match)
        assertEquals(120, added.totalRuntime)
        val was = Mark(onWatchlist = true)
        assertEquals(listOf("tt9"), added.after(Changes.watchlist(film, was, false)).items.map { it.tconst })
        assertEquals(listOf("tt9"), added.after(Changes.watch(film, was, null)).items.map { it.tconst })
        assertEquals(listOf("tt9"), added.after(Changes.dismiss(film, was)).items.map { it.tconst })
        assertSame(added, added.after(Changes.rate(film, was, 3)))
    }

    @Test
    fun watchlistUsesTheTimeOfTheServer() {
        val change = Changes.watchlist(film, Mark(), true)
        val shown = Watchlist().after(change)
        assertEquals(5L, shown.after(change.answer("""{"rating":null,"onWatchlist":true,"watchlistAddedAt":5,"dismissed":false,"favourite":false,"watches":[]}""")).items.single().addedAt)
    }

    @Test
    fun watchedFilmsKeepTheirOrder() {
        val page = WatchedPage(listOf(item("tt1", "2026-01-05"), item("tt2", "2025-01-05"), item("tt3", null)), 3)
        fun ids(day: String?) = page.after(Changes.watch(film, Mark(), day), first = true).let { next ->
            assertEquals(4, next.total)
            next.items.map { it.tconst }
        }
        assertEquals(listOf("tt0000001", "tt1", "tt2", "tt3"), ids("2026-01-05"))
        assertEquals(listOf("tt1", "tt0000001", "tt2", "tt3"), ids("2025-06-01"))
        assertEquals(listOf("tt1", "tt2", "tt0000001", "tt3"), ids(null))
        val later = page.after(Changes.watch(film, Mark(), null), first = false)
        assertEquals(listOf("tt1", "tt2", "tt3"), later.items.map { it.tconst })
    }

    @Test
    fun aRewatchCountsAndMoves() {
        val page = WatchedPage(listOf(item("tt1", "2026-01-05"), item(film.tconst, "2025-01-05")), 2)
        val next = page.after(Changes.watch(film, Mark(watchCount = 1, lastWatchedOn = "2025-01-05", rating = 3), "2026-02-01"), first = true)
        assertEquals(2, next.total)
        assertEquals(film.tconst, next.items[0].tconst)
        assertEquals(2, next.items[0].watchCount)
        assertEquals(3, next.items[0].rating)
    }

    @Test
    fun theLastWatchTakesTheFilmAndTheHeartAway() {
        val entry = Entry(rating = null, favourite = true, watches = listOf(Watch(7, "2026-01-01")))
        val change = Changes.deleteWatch(film, entry, entry.watches[0])
        assertEquals(0, WatchedPage(listOf(item(film.tconst, "2026-01-01")), 1).after(change, first = true).total)
        assertTrue(listOf(Favourite(film.tconst, "x")).favouritesAfter(change).isEmpty())
        assertNull(entry.after(change))
        assertNotNull(entry.copy(rating = 4).after(change))
    }

    @Test
    fun entryFollowsTheServerRules() {
        val hidden: Entry? = (null as Entry?).after(Changes.dismiss(film, Mark()))
        assertTrue(hidden!!.dismissed)
        val saved = hidden.after(Changes.watchlist(film, Mark(dismissed = true), true))!!
        assertTrue(saved.onWatchlist && !saved.dismissed)
        assertNull(saved.after(Changes.watchlist(film, Mark(onWatchlist = true), false)))
        val seen = saved.after(Changes.watch(film, Mark(), "2026-01-02", " mooi ", 4, true))!!
        assertEquals("mooi", seen.watches.single().note)
        assertTrue(seen.favourite && !seen.onWatchlist && seen.rating == 4)
        val again = seen.after(Changes.watch(film, Mark(), null))!!
        assertEquals(4, again.rating)
        assertEquals(listOf("2026-01-02", null), again.watches.map { it.watchedOn })
        assertNull(again.after(Changes.rate(film, Mark(), null))!!.rating)
    }

    @Test
    fun editedWatch() {
        val entry = Entry(watches = listOf(Watch(1, "2025-01-01", "a"), Watch(2, "2026-01-01", null)))
        assertNull(Changes.editWatch(film, entry, entry.watches[0], "2025-01-01", "a "))
        val change = Changes.editWatch(film, entry, entry.watches[0], "2026-05-01", "a")!!
        assertEquals(setOf("watchedOn"), change.body!!.keys)
        assertEquals(listOf(2L, 1L), entry.after(change)!!.watches.map { it.id })
        assertEquals("2026-05-01", change.markAfter()!!.lastWatchedOn)
    }

    @Test
    fun hiddenAndFavourites() {
        val hidden = emptyList<Movie>().hiddenAfter(Changes.dismiss(film, Mark()))
        assertEquals(1, hidden.size)
        assertTrue(hidden.hiddenAfter(Changes.undismiss(film, Mark(dismissed = true))).isEmpty())
        val loved = emptyList<Favourite>().favouritesAfter(Changes.favourite(film, Mark(watchCount = 1, rating = 5), true))
        assertEquals(5, loved.single().rating)
        assertEquals(2, loved.favouritesAfter(Changes.rate(film, Mark(watchCount = 1, favourite = true, rating = 5), 2)).single().rating)
        assertTrue(loved.favouritesAfter(Changes.favourite(film, Mark(watchCount = 1, favourite = true), false)).isEmpty())
    }

    @Test
    fun hoursOfThisYear() {
        val year = Rules.today().take(4)
        assertEquals(3.5, YearStats(2.0).after(Changes.watch(film, Mark(), "$year-01-01")).hours, 0.001)
        assertEquals(2.0, YearStats(2.0).after(Changes.watch(film, Mark(), null)).hours, 0.001)
        val entry = Entry(watches = listOf(Watch(1, "$year-01-01")))
        assertEquals(0.5, YearStats(2.0).after(Changes.deleteWatch(film, entry, entry.watches[0])).hours, 0.001)
    }

    @Test
    fun tipsLeaveOutWhatYouSawOrHid() {
        val tips = Tips(top = Tip(film, Match(90)), items = listOf(Tip(film.copy(tconst = "tt2"), Match(80)), Tip(film.copy(tconst = "tt3"), Match(70))))
        val library = Library(marks = mapOf(film.tconst to Mark(watchCount = 1), "tt3" to Mark(onWatchlist = true)))
        val shown = shownTips(tips, tips.items, library)
        assertEquals("tt2", shown.hero?.movie?.tconst)
        assertEquals(listOf("tt3"), shown.rows.map { it.movie.tconst })
    }
}
