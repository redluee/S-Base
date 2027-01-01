package nl.sbase.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.ui.rememberDoc

@Immutable
data class Pages(
    val assets: List<Asset>,
    val total: Int,
    val loaded: Boolean,
    val hasMore: Boolean,
    val refreshing: Boolean,
    val error: ApiException?,
    val loadMore: () -> Unit,
) {
    val isLoading get() = !loaded && error == null
}

/** The photos of a query, page after page. Every page is a document of its own, so what was seen stays on the phone. */
@Composable
fun rememberPages(query: AssetQuery): Pages {
    var wanted by remember(query) { mutableIntStateOf(1) }
    val assets = ArrayList<Asset>()
    var cursor: String? = null
    var total = 0
    var loaded = false
    var hasMore = false
    var refreshing = false
    var error: ApiException? = null
    for (index in 0 until wanted) {
        val state = key(query, cursor) { rememberDoc(PhotoDocs.assets(query, cursor)).value }
        refreshing = refreshing || state.refreshing
        if (error == null) error = state.error
        val page = state.data
        if (index == 0) {
            loaded = page != null
            total = page?.total ?: 0
        }
        if (page == null) {
            hasMore = index > 0
            break
        }
        assets += page.assets
        cursor = page.next
        hasMore = cursor != null
        if (cursor == null) break
    }
    val all = remember(assets) { assets.distinctBy { it.id } }
    return Pages(all, maxOf(total, all.size), loaded, hasMore, refreshing, error) { if (hasMore) wanted++ }
}

/** The id to use for something that may have been made without a connection, which changes once the server knows it. */
@Composable
fun rememberRealKey(id: String): String {
    val store = LocalCore.current.store
    return produceState(id, id) { store.realKey(id).collect { value = it } }.value
}
