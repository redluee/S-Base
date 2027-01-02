package nl.sbase.movies

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import java.time.Duration
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.store.Doc
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private val server = FakeServer()
    private lateinit var core: Core
    private val went = mutableListOf<String>()

    private val names = listOf(
        "De vuurtoren", "Zomer in de stad", "Het laatste station van de noordelijke spoorlijn", "Stille nacht", "Kust", "De verloren brief",
        "Onder de brug", "Blauw uur", "Een dans", "Winterslaap", "De tuinman", "Morgen misschien",
    )
    private val genres = listOf("Drama", "Comedy", "Sci-Fi", "Thriller", "Romance", "Crime")
    private val films = names.mapIndexed { index, name ->
        Movie(
            "tt${1000100 + index}", name, if (index % 3 == 0) "The Original Title" else name, 1984 + index * 3, 84 + index * 9, 6.4 + index / 5.0,
            listOf(genres[index % 6], genres[(index + 2) % 6]), listOf("Regisseur ${index + 1}"),
        )
    }
    private val story = "Een vrouw keert na jaren terug naar het eiland van haar jeugd en vindt daar een man die beweert dat hij op haar heeft gewacht."

    private fun <T : Any> put(doc: Doc<T>, value: T) = runBlocking { core.store.put(doc, value) }

    private fun seed(empty: Boolean = false) = runBlocking {
        core = testCore(server)
        core.store.open(core.session.owner)
        val year = Dates.today().year
        val watched = if (empty) emptyList() else films.take(8).mapIndexed { index, film ->
            WatchedItem(
                film.tconst, film.title, film.originalTitle, film.year, film.runtime, film.imdbRating, film.genres, film.directors,
                rating = if (index == 3) null else 5 - index % 4, favourite = index % 3 == 0, watchCount = if (index == 1) 3 else 1,
                lastWatchedOn = when {
                    index < 4 -> "$year-01-01"
                    index < 7 -> "${year - 1}-11-${20 - index}"
                    else -> null
                },
            )
        }
        put(Docs.watched(0), WatchedPage(watched, watched.size))
        put(Docs.year, YearStats(7.4))
        put(Docs.favourites, watched.filter { it.favourite }.map {
            Favourite(it.tconst, it.title, it.originalTitle, it.year, it.runtime, it.imdbRating, it.genres, it.directors, rating = it.rating, favouritedAt = 1)
        })
        put(Docs.watchlist, Watchlist(if (empty) emptyList() else films.drop(8).mapIndexed { index, it ->
            WatchlistItem(it.tconst, it.title, it.originalTitle, it.year, it.runtime, it.imdbRating, it.genres, it.directors, addedAt = index.toLong(), match = 90 - index * 7)
        }))
        put(Docs.hidden, if (empty) emptyList() else listOf(Movie("tt0009999", "Liever niet", year = 2001, runtime = 99)))
        val tips = films.mapIndexed { index, it -> Tip(it.copy(tconst = "tt005${1000 + index}"), Match(97 - index * 3)) }
        put(Docs.tips(), Tips(empty, tips[0].copy(movie = tips[0].movie.copy(overview = story)), tips.drop(1), if (empty) emptyList() else genres.take(4)))
        put(Docs.onboarding, films)
    }

    private fun open(content: @Composable () -> Unit) = rule.show(core, { went += it }, content)

    private fun wait(text: String) = rule.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Before
    fun start() {
        server.answer = { json("""{"error":"common.serverError"}""", 500) }
    }

    @After
    fun stop() = server.close()

    @Test
    fun forYou() {
        seed()
        open { MoviesHome(null) }
        wait("Meer voor jou")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-voor-jou")
        rule.onNodeWithText("Op watchlist").assertDoesNotExist()
        rule.onAllNodes(hasText("Watchlist")).onFirst().performClick()
        wait("Op watchlist")
        assertEquals("PUT", core.store.pending.value.single().change.method)
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("De tuinman"))
        rule.shot("movies-voor-jou-list")
    }

    @Test
    fun coldStart() {
        seed(empty = true)
        open { MoviesHome(null) }
        wait("Beoordeel een paar films")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-cold-start")
        rule.onNodeWithText("Beginnen").performClick()
        wait("Film 1 van")
        rule.onNodeWithText("Niet gezien").assertExists()
    }

    @Test
    fun watchlist() {
        seed()
        open { MoviesHome("watchlist") }
        wait("kijkplezier")
        rule.shot("movies-watchlist")
        rule.onNodeWithText("Duur").performClick()
        rule.onNodeWithText("Winterslaap").performSemanticsAction(SemanticsActions.OnLongClick)
        rule.onNodeWithText("Verwijderen").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Winterslaap").assertDoesNotExist()
        assertTrue(core.store.pending.value.isEmpty())
        rule.shot("movies-watchlist-undo")
        rule.onNodeWithText("Ongedaan maken").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Winterslaap").assertExists()
        rule.mainClock.advanceTimeBy(8_000)
        assertTrue(core.store.pending.value.isEmpty())
    }

    @Test
    fun watchlistRemoval() {
        seed()
        open { MoviesHome("watchlist") }
        wait("kijkplezier")
        rule.onNodeWithContentDescription("Winterslaap van je watchlist halen").performClick()
        rule.waitForIdle()
        assertTrue(core.store.pending.value.isEmpty())
        // Another tab ends the chance to undo.
        rule.onNodeWithText("Gezien").performClick()
        rule.waitUntil(5_000) { core.store.pending.value.isNotEmpty() }
        assertEquals("""{"onWatchlist":false}""", core.store.pending.value.single().change.body.toString())
    }

    @Test
    fun empty() {
        seed(empty = true)
        open { MoviesHome("watchlist") }
        wait("watchlist is nog leeg")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-watchlist-empty")
        rule.onNodeWithText("Favorieten").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-favorieten-empty")
        rule.onNodeWithText("Gezien").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-gezien-empty")
    }

    @Test
    fun seen() {
        seed()
        open { MoviesHome("gezien") }
        wait("8 films")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-gezien")
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("Blauw uur"))
        rule.shot("movies-gezien-list")
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("Recent gezien"))
        rule.onNodeWithContentDescription("Filter", substring = true).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-gezien-filter")
    }

    @Test
    fun hidden() {
        seed()
        open { MovTheme { HiddenSheet(library = libraryOnce()) {} } }
        wait("Liever niet")
        rule.shot("movies-verborgen")
    }

    private fun libraryOnce() = Library(hidden = listOf(Movie("tt0009999", "Liever niet", year = 2001, runtime = 99)))

    @Test
    fun favourites() {
        seed()
        open { MoviesHome("favorieten") }
        wait("mooist vond")
        rule.shot("movies-favorieten")
    }

    private fun detail(film: Movie, entry: Entry?) = Detail(
        film.tconst, film.title, film.originalTitle, film.year, film.runtime, film.imdbRating, film.genres, film.directors, overview = story, language = "ja",
        writers = listOf("Schrijver A"), cast = listOf("Speler Een", "Speler Twee", "Speler Drie", "Speler met een langere naam"), entry = entry, match = Match(88),
        streaming = Streaming(listOf(Provider(1, "Filmdienst"), Provider(2, "Kijkplus")), "https://www.themoviedb.org/"),
    )

    @Test
    fun detail() {
        seed()
        val film = films[0]
        put(Docs.detail(film.tconst), detail(film, Entry(4, favourite = true, watches = listOf(Watch(1, "2021-02-03", "Prachtig licht en een sterk einde."), Watch(2, "2024-10-12")))))
        open { DetailScreen(film.tconst) }
        wait("KIJKGESCHIEDENIS")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-detail")
        rule.onNodeWithText("3 feb 2021").performScrollTo()
        rule.shot("movies-detail-end")
        rule.onNodeWithText("3 feb 2021").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        wait("Kijkmoment bewerken")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-watch-edit")
        rule.onNodeWithText("Verwijderen").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-watch-delete")
        assertTrue(core.store.pending.value.isEmpty())
    }

    @Test
    fun detailNotSeen() {
        seed()
        val film = films[2]
        put(Docs.detail(film.tconst), detail(film, Entry(dismissed = true)))
        open { DetailScreen(film.tconst) }
        wait("VERHAAL")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-detail-hidden")
    }

    @Test
    fun detailOffline() {
        seed()
        open { DetailScreen(films[9].tconst) }
        wait("zodra je weer verbinding hebt")
        rule.shot("movies-detail-offline")
        rule.onNodeWithText("Op watchlist").performClick()
        wait("Watchlist")
        assertEquals(Changes.WATCHLIST, core.store.pending.value.single().change.kind)
    }

    @Test
    fun log() {
        seed()
        open { MovTheme { LogSheet(films[1], Mark(), {}) } }
        wait("Opslaan bij gezien")
        rule.onNodeWithContentDescription("4 van 5: Heel goed").performClick()
        rule.onNodeWithText("Vandaag").performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-log")
        rule.onNodeWithText("Opslaan bij gezien").performClick()
        rule.waitUntil(5_000) { core.store.pending.value.isNotEmpty() }
        val change = core.store.pending.value.single().change
        assertEquals("""{"watchedOn":"${Rules.today()}","note":null,"rating":4}""", change.body.toString())
    }

    @Test
    fun search() {
        seed()
        server.answer = { request ->
            if ("search" in request.url.encodedPath) json("""{"items":[{"tconst":"tt0070001","title":"De avond","originalTitle":"De avond","year":1999,"directors":["Regisseur 40"],"genres":[],"watched":false,"onWatchlist":false,"favourite":false}],"hasMore":false}""")
            else json("{}", 500)
        }
        open { MoviesHome(null, Ask.Search) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-search-empty")
        rule.onNode(hasSetTextAction()).performTextInput("de v")
        wait("De avond")
        rule.shot("movies-search")
        server.answer = { json("""{"error":"common.serverError"}""", 500) }
        rule.onNode(hasSetTextAction()).performTextInput("e")
        rule.waitForIdle()
        rule.onAllNodes(hasText("De verloren brief")).onFirst().assertExists()
        rule.onAllNodes(hasContentDescription("De verloren brief (1999) als gezien loggen")).onFirst().assertExists()
    }

    @Test
    fun logFromSearch() {
        seed()
        open { MoviesHome(null, Ask.Log) }
        rule.onNode(hasSetTextAction()).performTextInput("de v")
        wait("De verloren brief")
        rule.onAllNodes(hasContentDescription("gezien", substring = true, ignoreCase = true) and hasContentDescription("De verloren brief", substring = true)).onLast().performClick()
        wait("Terug naar resultaten")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-search-log")
        rule.onNodeWithText("Opslaan bij gezien").performScrollTo().performClick()
        wait("De verloren brief")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-toast")
        assertEquals(Changes.WATCH, core.store.pending.value.single().change.kind)
        rule.onNodeWithText("Terug naar resultaten").assertDoesNotExist()
    }

    @Test
    fun onboarding() {
        seed(empty = true)
        open { MoviesHome(null, Ask.Round) }
        wait("Film 1 van")
        rule.shot("movies-onboarding")
        rule.onNodeWithContentDescription("5 van 5: Meesterwerk").performClick()
        wait("Film 2 van")
        assertEquals(Changes.WATCH, core.store.pending.value.single().change.kind)
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun smallWithLargeText() {
        seed()
        open { MoviesHome(null) }
        wait("Meer voor jou")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-small")
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun smallDetail() {
        seed()
        val film = films[1]
        put(Docs.detail(film.tconst), detail(film, Entry(4, onWatchlist = true, watches = listOf(Watch(1, "2021-02-03")))))
        open { DetailScreen(film.tconst) }
        wait("KIJKGESCHIEDENIS")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-small-detail")
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun smallLog() {
        seed()
        open { MovTheme { LogSheet(films[2], Mark(), {}) } }
        wait("WANNEER")
        rule.mainClock.advanceTimeBy(1_000)
        rule.shot("movies-small-log")
    }

    @Test
    @Config(sdk = [35], qualifiers = "nl-rNL-w1000dp-h700dp-land-hdpi")
    fun tablet() {
        seed()
        open { MoviesHome("gezien") }
        wait("8 films")
        rule.mainClock.advanceTimeBy(2_000)
        rule.shot("movies-tablet")
    }
}
