package nl.sbase.movies

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import java.util.Collections
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.ui.Actions
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.rememberActions

@Stable
class MovieActions(private val core: Core, private val actions: Actions) {
    private fun prepared(change: Change, run: () -> Unit) {
        core.scope.launch {
            // Only documents in memory take in a change, and the page of the film may be open later without a connection.
            change.tconst?.let { core.store.peek(Docs.detail(it)) }
            run()
        }
    }

    fun submit(change: Change) = prepared(change) { actions.submit(change) }
    fun submitWithUndo(change: Change, text: String, inverse: () -> Change) = prepared(change) { actions.submitWithUndo(change, text, inverse) }
    fun refresh(vararg docs: Doc<*>) = actions.refresh(*docs)
}

@Composable
fun rememberMovieActions(): MovieActions {
    val core = LocalCore.current
    val actions = rememberActions()
    return remember(core, actions) { MovieActions(core, actions) }
}

/** Films that were just tapped, so their page has a title and a picture before the server answers. */
internal object Opened {
    private val films: MutableMap<String, Movie> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Movie>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Movie>) = size > 40
        },
    )

    fun put(film: Film) {
        films[film.tconst] = film.summary()
    }

    fun get(tconst: String): Movie? = films[tconst]
}

@Composable
fun rememberOpenFilm(): (Film) -> Unit {
    val navigate = LocalNavigate.current
    return remember(navigate) {
        { film ->
            Opened.put(film)
            navigate("/movies/movie/${film.tconst}")
        }
    }
}
