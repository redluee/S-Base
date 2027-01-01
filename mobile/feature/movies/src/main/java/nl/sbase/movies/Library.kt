package nl.sbase.movies

import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.DocState
import nl.sbase.core.store.Store

/** Everything of the user that is on the phone, put together from the lists of the server. */
data class Library(
    val watchlist: List<WatchlistItem>? = null,
    val watched: List<WatchedItem>? = null,
    val watchedTotal: Int = 0,
    val favourites: List<Favourite>? = null,
    val hidden: List<Movie>? = null,
    val marks: Map<String, Mark> = emptyMap(),
    /** Every film that the phone knows something about. */
    val films: Map<String, Movie> = emptyMap(),
    val error: ApiException? = null,
    val refreshing: Boolean = false,
    val settled: Boolean = false,
) {
    /** All lists are there, so a film without a mark is one without an entry. */
    val isComplete get() = watchlist != null && watched != null && favourites != null && hidden != null && watched.size >= watchedTotal

    fun mark(tconst: String) = marks[tconst] ?: Mark()

    /** A list as the kit wants it. */
    fun <T : Any> state(data: T?) = DocState(data, settled, refreshing, null, error)

    private val index by lazy { films.values.map { Words(it) } }

    /** Films on the phone with words that start like those of [query], the user's own first. */
    fun search(query: String, limit: Int = 30): List<Movie> {
        val asked = words(query)
        if (asked.isEmpty()) return emptyList()
        return index.mapNotNull { film -> film.score(asked)?.let { film.movie to it + if (film.movie.tconst in marks) 0 else 10 } }
            .sortedWith(compareBy({ it.second }, { it.first.title })).take(limit).map { it.first }
    }

    private class Words(val movie: Movie) {
        val title = words(movie.title)
        val rest = words(movie.originalTitle) + movie.directors.flatMap(::words)

        /** Lower is better; null is no match. */
        fun score(asked: List<String>): Int? {
            if (asked.indices.all { title.getOrNull(it)?.startsWith(asked[it]) == true }) return 0
            if (asked.all { word -> title.any { it.startsWith(word) } }) return 1
            return if (asked.all { word -> title.any { it.startsWith(word) } || rest.any { it.startsWith(word) } }) 2 else null
        }
    }

    companion object {
        private val accents = Regex("\\p{M}+")
        private val word = Regex("[\\p{L}\\p{N}]+")
        internal fun words(text: String): List<String> =
            word.findAll(accents.replace(Normalizer.normalize(text, Normalizer.Form.NFKD), "").lowercase()).map { it.value }.toList()
    }
}

private fun watchedFlow(store: Store): Flow<DocState<WatchedPage>> = store.watch(Docs.watched(0))
    .map { ((it.data?.total ?: 0) + Docs.PAGE - 1).div(Docs.PAGE).coerceAtLeast(1) }
    .distinctUntilChanged()
    .flatMapLatest { count ->
        combine((0 until count).map { store.watch(Docs.watched(it)) }) { pages ->
            val first = pages[0]
            if (first.data == null) first
            else first.copy(data = WatchedPage(watchedFrom(pages.mapNotNull { it.data }), first.data!!.total), error = pages.firstNotNullOfOrNull { it.error })
        }
    }

fun libraryFlow(store: Store): Flow<Library> = combine(
    store.watch(Docs.watchlist), watchedFlow(store), store.watch(Docs.favourites), store.watch(Docs.hidden), store.watch(Docs.tips()),
) { watchlist, watched, favourites, hidden, tips -> library(watchlist, watched, favourites, hidden, tips.data) }
    .distinctUntilChanged().flowOn(Dispatchers.Default)

internal fun library(
    watchlist: DocState<Watchlist>, watched: DocState<WatchedPage>, favourites: DocState<List<Favourite>>, hidden: DocState<List<Movie>>, tips: Tips?,
): Library {
    val marks = HashMap<String, Mark>()
    val films = HashMap<String, Movie>()
    fun note(film: Film, change: (Mark) -> Mark) {
        marks[film.tconst] = change(marks[film.tconst] ?: Mark())
        films.getOrPut(film.tconst) { film.summary() }
    }
    for (item in watched.data?.items.orEmpty()) note(item) {
        it.copy(rating = item.rating, favourite = item.favourite, watchCount = item.watchCount, lastWatchedOn = item.lastWatchedOn)
    }
    for (item in watchlist.data?.items.orEmpty()) note(item) { it.copy(onWatchlist = true, addedAt = item.addedAt, match = item.match) }
    for (item in favourites.data.orEmpty()) note(item) {
        it.copy(favourite = true, favouritedAt = item.favouritedAt, rating = item.rating, watchCount = maxOf(1, it.watchCount), lastWatchedOn = item.lastWatchedOn)
    }
    for (movie in hidden.data.orEmpty()) note(movie) { it.copy(dismissed = true) }
    for (tip in listOfNotNull(tips?.top) + tips?.items.orEmpty()) films.getOrPut(tip.movie.tconst) { tip.movie }
    val states = listOf(watchlist, watched, favourites, hidden)
    return Library(
        watchlist.data?.items, watched.data?.items, watched.data?.total ?: 0, favourites.data, hidden.data, marks, films,
        states.firstNotNullOfOrNull { it.error }, states.any { it.refreshing }, states.all { it.loaded },
    )
}
