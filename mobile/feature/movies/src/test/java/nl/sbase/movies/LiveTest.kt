package nl.sbase.movies

import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Sends every change to a real backend, and expects the phone to have shown what the server made of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTest {
    private lateinit var core: Core
    private val lists = listOf(Docs.watchlist, Docs.watched(0), Docs.favourites, Docs.hidden)

    private suspend fun <T : Any> fresh(doc: Doc<T>): T {
        core.store.refresh(doc)?.let { throw AssertionError("${doc.path}: ${it.key}", it) }
        return core.store.peek(doc)!!
    }

    private suspend fun send(change: Change, film: Film): Entry? {
        val detail = Docs.detail(film.tconst)
        (lists + detail).forEach { core.store.peek(it) }
        core.store.submit(change)
        val shown = snapshot(film.tconst)
        Outbox(core.api, core.store).flush()
        val refused = core.store.pending.value
        assertTrue("${change.kind}: ${refused.map { it.row.error }}", refused.isEmpty())
        val settled = snapshot(film.tconst)
        (lists + detail).forEach { fresh(it) }
        val real = snapshot(film.tconst)
        assertEquals("${change.kind} before sending", real.plain(), shown.plain())
        assertEquals("${change.kind} after sending", real, settled)
        return core.store.peek(detail)!!.entry
    }

    private data class Snapshot(val entry: Entry?, val watchlist: List<WatchlistItem>, val watched: List<WatchedItem>, val loved: List<String>, val hidden: List<String>) {
        /** Without what only the server can know: ids, times and the match. */
        fun plain() = copy(
            entry = entry?.copy(watchlistAddedAt = null, watches = entry.watches.map { it.copy(id = 0, createdAt = 0) }),
            watchlist = watchlist.map { it.copy(addedAt = 0, match = null) },
        )
    }

    private suspend fun snapshot(tconst: String) = Snapshot(
        core.store.peek(Docs.detail(tconst))!!.entry, core.store.peek(Docs.watchlist)!!.items.map { it.copy(match = null) },
        watchedFrom(listOf(core.store.peek(Docs.watched(0))!!)), core.store.peek(Docs.favourites)!!.map { it.tconst }, core.store.peek(Docs.hidden)!!.map { it.tconst },
    )

    @Test
    fun everyChange() = runBlocking {
        core = liveCore()
        val page = core.api.get<SearchPage>("/movies/search?q=de&limit=25&offset=100")
        assertTrue("The test backend needs a catalogue with more than 100 films", page.items.isNotEmpty())
        val film = page.items.first { !it.watched && !it.onWatchlist }.summary()
        val detail = Docs.detail(film.tconst)
        (lists + detail + Docs.year).forEach { fresh(it) }
        suspend fun mark() = core.store.peek(detail)!!.entry.mark()
        suspend fun entry() = core.store.peek(detail)!!.entry!!
        val before = core.store.peek(detail)!!.entry

        assertTrue(send(Changes.dismiss(film, mark()), film)!!.dismissed)
        assertTrue(send(Changes.watchlist(film, mark(), true), film)!!.onWatchlist)
        assertNull(send(Changes.watchlist(film, mark(), false), film))
        assertTrue(send(Changes.dismiss(film, mark()), film)!!.dismissed)
        assertNull(send(Changes.undismiss(film, mark()), film))

        val hours = core.store.peek(Docs.year)!!.hours
        val today = Rules.today()
        assertEquals("mooi", send(Changes.watch(film, mark(), today, " mooi ", 4, true), film)!!.watches.single().note)
        assertEquals(hours + film.runtime!! / 60.0, core.store.peek(Docs.year)!!.hours, 0.001)
        assertEquals(hours + film.runtime!! / 60.0, fresh(Docs.year).hours, 1.0)
        send(Changes.favourite(film, mark(), false), film)
        send(Changes.favourite(film, mark(), true), film)
        send(Changes.rate(film, mark(), 2), film)

        // A second time without a connection: the watch can be edited before the server knows it.
        core.store.submit(Changes.watch(film, mark(), null, "nog eens"))
        val temporary = entry().watches.last()
        assertTrue(Ids.isTemporary(temporary.id))
        core.store.submit(Changes.editWatch(film, entry(), temporary, "2001-02-03", null)!!)
        Outbox(core.api, core.store).flush()
        assertTrue(core.store.pending.value.toString(), core.store.pending.value.isEmpty())
        val seen = fresh(detail).entry!!
        assertEquals(listOf("2001-02-03", today), seen.watches.map { it.watchedOn })
        assertEquals(listOf(null, "mooi"), seen.watches.map { it.note })
        lists.forEach { fresh(it) }

        send(Changes.deleteWatch(film, entry(), entry().watches[0]), film)
        send(Changes.editWatch(film, entry(), entry().watches[0], null, "anders")!!, film)
        send(Changes.deleteWatch(film, entry(), entry().watches[0]), film)
        send(Changes.rate(film, mark(), null), film)
        assertEquals(before, core.store.peek(detail)!!.entry)
    }

    @Test
    fun everyDocument() = runBlocking {
        core = liveCore()
        for (doc in MoviesFeature().prefetch()) fresh(doc)
        val tips = core.store.peek(Docs.tips())!!
        assertNotNull(tips.top)
        val path = "/movies/recommendations?limit=10"
        val first = core.api.get<Tips>(path)
        val more = core.api.get<Tips>("$path&offset=${first.items.size}&listId=${first.listId}")
        assertTrue(more.items.isNotEmpty())
        assertTrue(more.items.none { item -> first.items.any { it.movie.tconst == item.movie.tconst } })
        assertTrue(fresh(Docs.tips("Sci-Fi")).items.all { "Sci-Fi" in it.movie.genres })
        assertTrue(fresh(Docs.detail(tips.top!!.movie.tconst)).cast.isNotEmpty())
        assertEquals(20, core.store.peek(Docs.onboarding)!!.size)
        assertTrue(MoviesFeature().prefetchDetails(core.store).isNotEmpty())
    }
}
