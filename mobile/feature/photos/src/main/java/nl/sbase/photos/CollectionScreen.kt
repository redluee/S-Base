package nl.sbase.photos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import kotlinx.coroutines.isActive
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.viewer.Viewer

/** The bar for the selected photos, over whatever it belongs to. */
@Composable
fun BoxScope.SelectionOverlay(selection: Selection, photos: PhotoActions, extra: List<SelectionExtra> = emptyList()) {
    BackHandler(selection.isActive) { selection.clear() }
    if (selection.isActive) SelectionBar(selection, photos, Modifier.align(Alignment.BottomCenter), extra)
}

/** All photos of one query in one grid, with selecting and the viewer. [header] is above them. */
@Composable
fun Collection(
    query: AssetQuery,
    padding: PaddingValues,
    nav: @Composable () -> Unit,
    selection: Selection = remember { Selection() },
    extra: List<SelectionExtra> = emptyList(),
    empty: @Composable () -> Unit = { Nothing(t("photos.eventEmpty"), Modifier.padding(horizontal = 16.dp)) },
    header: (@Composable () -> Unit)? = null,
) {
    val actions = rememberActions()
    val pages = rememberPages(query)
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    PullRefresh(pages.refreshing, { actions.refresh(PhotoDocs.assets(query)) }) {
        PhotoGrid(pages.assets, { opened = it.id }, selection = selection, padding = padding, onEnd = pages.loadMore) {
            full("nav") { nav() }
            full("header") { Box(Modifier.padding(top = 12.dp)) { header?.invoke() } }
            when {
                pages.isLoading -> full("loading") { Loading() }
                !pages.loaded -> full("failed") { LoadFailed(pages.error, { actions.refresh(PhotoDocs.assets(query)) }, Modifier.padding(horizontal = 16.dp)) }
                pages.assets.isEmpty() -> full("empty") { empty() }
            }
            photos(pages.assets)
            if (pages.hasMore && pages.loaded) full("more") { Loading() }
        }
        SelectionOverlay(selection, rememberPhotoActions(), extra)
    }
    opened?.let { id -> Viewer(pages.assets, id, { opened = null }, onEnd = pages.loadMore) }
}

@Composable
private fun CollectionScreen(
    title: String, tab: PhotosTab, query: AssetQuery, selection: Selection = remember { Selection() }, actions: @Composable RowScope.() -> Unit = {},
    empty: @Composable () -> Unit, header: (@Composable () -> Unit)? = null,
) = PhotosPage(title, tab, selecting = selection.isActive, actions = actions) { padding, nav -> Collection(query, padding, nav, selection, empty = empty, header = header) }

@Composable
fun FavoritesScreen() = CollectionScreen(
    t("photos.favorites"), PhotosTab.Favorites, AssetQuery(favorite = true),
    empty = { Nothing(t("photos.noFavoritesTitle"), Modifier.padding(horizontal = 16.dp), t("photos.noFavoritesText")) },
)

/** Photos outside any moment, from one day to another. */
@Composable
fun PeriodScreen(from: String, to: String) = CollectionScreen(
    PhotoText.range(from, to), PhotosTab.Timeline, AssetQuery(from = minOf(from, to), to = maxOf(from, to)), empty = { Nothing(t("photos.emptyTitle"), Modifier.padding(horizontal = 16.dp)) },
)

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(horizontal = 16.dp), style = Sb.type.text, color = Sb.colors.muted)

@Composable
fun WithoutPlaceScreen() {
    val selection = remember { Selection() }
    val photos = rememberPhotoActions()
    val query = AssetQuery(noPlace = true)
    var placing by rememberSaveable { mutableStateOf(false) }
    CollectionScreen(
        t("photos.map.without"), PhotosTab.Map, query, selection, empty = { Hint(t("photos.map.allPlaced")) },
        header = {
            val shown = rememberPages(query).assets
            if (shown.isNotEmpty()) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                Text(t("photos.map.withoutHint"), style = Sb.type.text, color = Sb.colors.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("photos.map.selectShown", "count" to shown.size), { selection.toggleAll(shown) })
                    SbButton(t("photos.map.givePlace", "count" to selection.assets.size), { placing = true }, kind = ButtonKind.Primary, icon = Lucide.MapPin, enabled = selection.isActive)
                }
            }
        },
    )
    if (placing) PlaceSheet({ placing = false }, canClear = false) { place ->
        photos.place(selection.assets, place)
        selection.clear()
    }
}

@Composable
fun PlaceScreen(key: String) {
    val id = rememberRealKey(key)
    val back = LocalBack.current
    val confirm = rememberConfirm()
    val actions = rememberActions()
    val place = rememberDoc(PhotoDocs.places).value.data?.firstOrNull { it.id == id }
    var renaming by rememberSaveable { mutableStateOf(false) }
    CollectionScreen(
        place?.name ?: t("photos.place"), PhotosTab.Map, AssetQuery(placeId = id),
        actions = {
            if (place?.custom == true) OverflowMenu(
                listOf(
                    MenuItem(t("app.photos.renamePlace")) { renaming = true },
                    MenuItem(t("app.photos.deletePlace"), danger = true) {
                        confirm(t("app.photos.deletePlaceTitle"), t("app.photos.deletePlaceText")) {
                            actions.submit(PhotoChanges.deletePlace(id))
                            back()
                        }
                    },
                ),
            )
        },
        empty = { Hint(t("photos.map.noPhotos")) },
    )
    if (renaming && place != null) TextSheet(t("app.photos.renamePlace"), t("photos.places.own"), place.name, { renaming = false }) {
        actions.submit(PhotoChanges.updatePlace(id, it, place.lat, place.lon))
    }
}
