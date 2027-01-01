package nl.sbase.photos

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.MapPinOff
import com.composables.icons.lucide.Star
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.timeline.TimelineSkeleton
import nl.sbase.photos.viewer.Viewer

/** The bar for the selected photos, over whatever it belongs to. */
@Composable
fun BoxScope.SelectionOverlay(selection: Selection, photos: PhotoActions, extra: List<SelectionExtra> = emptyList()) {
    BackHandler(selection.isActive) { selection.clear() }
    AnimatedVisibility(selection.isActive, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        SelectionBar(selection, photos, extra = extra)
    }
}

/** All photos of one query, by month, with selecting and the viewer. [header] is above them. */
@Composable
fun Collection(
    query: AssetQuery,
    padding: PaddingValues,
    selection: Selection = remember { Selection() },
    extra: List<SelectionExtra> = emptyList(),
    empty: @Composable () -> Unit = { EmptyState(t("photos.eventEmpty")) },
    header: (@Composable () -> Unit)? = null,
) {
    val actions = rememberActions()
    val pages = rememberPages(query)
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val months = remember(pages.assets) { pages.assets.groupBy { it.month }.toList() }
    Box(Modifier.fillMaxSize()) {
        PullRefresh(pages.refreshing, { actions.refresh(PhotoDocs.assets(query)) }) {
            PhotoGrid(pages.assets, { opened = it.id }, selection = selection, padding = padding, onEnd = pages.loadMore) {
                if (header != null) full("header") { header() }
                when {
                    pages.isLoading -> full("loading") { TimelineSkeleton() }
                    !pages.loaded -> full("failed") { FailureState(pages.error, { actions.refresh(PhotoDocs.assets(query)) }) }
                    pages.assets.isEmpty() -> full("empty") { empty() }
                }
                for ((month, assets) in months) {
                    full("month:$month") {
                        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(PhotoText.month(month).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = Sb.type.title)
                            if (selection.isActive) SbButton(t("photos.select"), { selection.toggleAll(assets) }, kind = ButtonKind.Ghost, compact = true)
                        }
                    }
                    photos(assets)
                }
            }
        }
        SelectionOverlay(selection, rememberPhotoActions(), extra)
    }
    opened?.let { id -> Viewer(pages.assets, id, { opened = null }, onEnd = pages.loadMore) }
}

@Composable
private fun CollectionScreen(title: String, query: AssetQuery, selection: Selection = remember { Selection() }, actions: @Composable RowScope.() -> Unit = {}, empty: @Composable () -> Unit, header: (@Composable () -> Unit)? = null) =
    SbScreen(title, actions = actions, maxWidth = 1100.dp) { padding -> Collection(query, padding, selection, empty = empty, header = header) }

@Composable
fun FavoritesScreen() = CollectionScreen(
    t("photos.favorites"), AssetQuery(favorite = true), empty = { EmptyState(t("photos.noFavoritesTitle"), text = t("photos.noFavoritesText"), icon = Lucide.Star) },
)

/** Photos outside any moment, from one day to another. */
@Composable
fun PeriodScreen(from: String, to: String) =
    CollectionScreen(PhotoText.range(from, to), AssetQuery(from = minOf(from, to), to = maxOf(from, to)), empty = { EmptyState(t("photos.emptyTitle")) })

@Composable
fun WithoutPlaceScreen() {
    val selection = remember { Selection() }
    val query = AssetQuery(noPlace = true)
    CollectionScreen(
        t("photos.map.without"), query, selection, empty = { EmptyState(t("photos.map.allPlaced"), icon = Lucide.MapPinOff) },
        header = {
            val shown = rememberPages(query).assets
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(t("photos.map.withoutHint"), style = Sb.type.small, color = Sb.colors.muted)
                if (shown.isNotEmpty()) SbButton(t("photos.map.selectShown", "count" to shown.size), { selection.toggleAll(shown) }, Modifier.padding(top = 10.dp), ButtonKind.Outline)
            }
        },
    )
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
        place?.name ?: t("photos.place"), AssetQuery(placeId = id),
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
        empty = { EmptyState(t("photos.map.noPhotos"), icon = Lucide.MapPin) },
        header = {
            Text(
                listOfNotNull(place?.country ?: place?.let { t("photos.places.own") }, place?.let { PhotoText.count(it.count) }).joinToString(" · "),
                Modifier.padding(horizontal = 16.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
    )
    if (renaming && place != null) TextSheet(t("app.photos.renamePlace"), t("photos.places.own"), place.name, { renaming = false }) {
        actions.submit(PhotoChanges.updatePlace(id, it, place.lat, place.lon))
    }
}
