package nl.sbase.movies

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.composables.icons.lucide.Search
import kotlinx.coroutines.flow.filter
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store

class MoviesFeature : Feature {
    override val id = "movies"

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/movies?tab={tab}") { entry -> MoviesHome(entry.arguments?.getString("tab")) }
        composable("/movies/movie/{tconst}") { entry -> DetailScreen(entry.arguments?.getString("tconst").orEmpty()) }
        composable("/movies/search?log={log}") { entry -> MoviesHome(null, if (entry.arguments?.getString("log") == "1") Ask.Log else Ask.Search) }
        composable("/movies/onboarding") { MoviesHome(null, Ask.Round) }
    }

    override fun prefetch(): List<Doc<*>> = listOf(
        Docs.watchlist, Docs.watched(0), Docs.watched(1), Docs.favourites, Docs.hidden, Docs.year, Docs.tips(), Docs.onboarding,
    )

    /** What you may want to watch tonight: the story of the best tips and of the newest on the watchlist. */
    override suspend fun prefetchDetails(store: Store): List<Doc<*>> {
        val tips = store.peek(Docs.tips())
        val wanted = listOfNotNull(tips?.top?.movie?.tconst) + tips?.items.orEmpty().take(4).map { it.movie.tconst } +
            store.peek(Docs.watchlist)?.items.orEmpty().take(25).map { it.tconst }
        return wanted.distinct().map(Docs::detail).filter { store.peek(it) == null }.take(12)
    }
}
