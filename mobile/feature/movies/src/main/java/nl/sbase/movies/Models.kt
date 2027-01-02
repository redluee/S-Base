package nl.sbase.movies

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

private val whileVisible = SharingStarted.WhileSubscribed(5_000)

/** The library of the user for one screen. Stays while that screen is on the back stack, so Back shows it at once. */
class LibraryModel(private val core: Core) : ViewModel() {
    val library: StateFlow<Library> = libraryFlow(core.store).stateIn(viewModelScope, whileVisible, Library())

    /** Off the watchlist on the screen; told to the server when the chance to undo is gone, so undo keeps the place. */
    var removed by mutableStateOf<WatchlistItem?>(null)
        private set

    /** Also those of which the server was just told, until the list follows. */
    val leaving = mutableStateListOf<String>()
    private var wait: Job? = null

    fun remove(item: WatchlistItem) {
        commit()
        removed = item
        leaving += item.tconst
        wait = viewModelScope.launch {
            delay(UNDO_MS)
            wait = null
            commit()
        }
    }

    fun undo() {
        wait?.cancel()
        removed?.let { leaving -= it.tconst }
        removed = null
    }

    /** The chance to undo is over: the time passed, another film goes too, or the screen goes away. */
    fun commit() {
        val item = removed ?: return
        wait?.cancel()
        removed = null
        core.scope.launch {
            core.store.submit(Changes.watchlist(item, Mark(onWatchlist = true, addedAt = item.addedAt, match = item.match), false))
            viewModelScope.launch {
                delay(500)
                leaving -= item.tconst
            }
        }
    }

    override fun onCleared() = commit()

    private companion object {
        const val UNDO_MS = 6_000L
    }
}

@Composable
fun libraryModel(): LibraryModel {
    val core = LocalCore.current
    return viewModel { LibraryModel(core) }
}

/** Tips after the first page. They belong to one ranked list of the server and are not kept. */
data class MoreTips(
    val genre: String = "",
    val listId: String = "",
    val items: List<Tip> = emptyList(),
    val hasMore: Boolean? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class TipsModel(private val core: Core) : ViewModel() {
    val genre = MutableStateFlow("")
    val tips: StateFlow<Pair<String, DocState<Tips>>> = genre.flatMapLatest { name -> core.store.watch(Docs.tips(name)).map { name to it } }
        .stateIn(viewModelScope, whileVisible, "" to DocState())
    val more = MutableStateFlow(MoreTips())

    fun loadMore(genre: String, first: Tips) {
        val now = more.value.takeIf { it.genre == genre && it.listId == first.listId } ?: MoreTips(genre, first.listId)
        if (now.loading || !(now.hasMore ?: first.hasMore)) return
        more.value = now.copy(loading = true, error = null)
        viewModelScope.launch {
            val offset = first.items.size + now.items.size
            val result = try {
                val page = core.api.get<Tips>(Docs.tipsPath(genre) + "&offset=$offset&listId=${first.listId}")
                now.copy(items = now.items + page.items, hasMore = page.hasMore && page.items.isNotEmpty())
            } catch (error: ApiException) {
                now.copy(error = if (error.isOffline) t("app.needsConnection") else error.userMessage())
            }
            more.update { if (it.genre == now.genre && it.listId == now.listId) result else it }
        }
    }
}

/** Asks for new tips once the server knows what the user just did. */
fun refreshTipsWhenSent(core: Core) {
    core.scope.launch {
        withTimeoutOrNull(20_000) { core.store.pending.first { all -> all.none { it.change.module == Changes.MODULE && !it.isRefused } } } ?: return@launch
        core.store.refresh(Docs.tips())
        core.store.refresh(Docs.onboarding)
    }
}
