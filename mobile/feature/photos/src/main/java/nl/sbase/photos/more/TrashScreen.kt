package nl.sbase.photos.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotoTile
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.Selection
import nl.sbase.photos.TRASH_DAYS
import nl.sbase.photos.rememberPages
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.trashDaysLeft

/** Tap photos to pick them, then put them back or wipe them. */
@Composable
fun TrashScreen() {
    val query = AssetQuery(trash = true)
    val actions = rememberActions()
    val photos = rememberPhotoActions()
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val pages = rememberPages(query)
    val selection = remember { Selection() }
    BackHandler(selection.isActive) { selection.clear() }
    fun restore(assets: List<Asset>) {
        haptics.confirm()
        photos.restore(assets)
        selection.clear()
    }
    fun purge(assets: List<Asset>) = confirm(t("photos.trashPage.purgeTitle"), t(if (assets.size == 1) "photos.trashPage.purgeHint" else "app.photos.purgeMany"), t("photos.trashPage.purge")) {
        actions.submit(*PhotoChanges.purge(assets).toTypedArray())
        selection.clear()
    }
    PhotosPage(t("photos.trash"), PhotosTab.Trash, selecting = selection.isActive, actions = {
        if (pages.assets.isNotEmpty()) SbButton(t("photos.trashPage.emptyAll"), {
            confirm(t("photos.trashPage.emptyTitle"), t("photos.trashPage.emptyHint"), t("photos.trashPage.emptyAll")) {
                actions.submit(PhotoChanges.emptyTrash())
                selection.clear()
            }
        }, Modifier.padding(end = 8.dp), ButtonKind.Danger)
    }) { padding, nav ->
        PullRefresh(pages.refreshing, { actions.refresh(PhotoDocs.assets(query)) }) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = if (maxWidth < 640.dp) 2 else if (maxWidth < 768.dp) 3 else 4
                val rows = pages.assets.chunked(columns)
                LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                    item("nav") { nav() }
                    item("intro") { Text(t("photos.trashPage.intro", "days" to TRASH_DAYS), Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp), style = Sb.type.text, color = Sb.colors.muted) }
                    when {
                        pages.isLoading -> item("loading") { Loading() }
                        !pages.loaded -> item("failed") { LoadFailed(pages.error, { actions.refresh(PhotoDocs.assets(query)) }, Modifier.padding(horizontal = 16.dp)) }
                        pages.assets.isEmpty() -> item("empty") { Text(t("photos.trashPage.nothing"), Modifier.padding(horizontal = 16.dp), style = Sb.type.text) }
                    }
                    items(rows, { row -> row.first().id }) { row ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
                            for (asset in row) key(asset.id) { TrashTile(asset, selection, Modifier.weight(1f), { restore(listOf(asset)) }) { purge(listOf(asset)) } }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (pages.hasMore && pages.loaded) item("more") {
                        LaunchedEffect(pages.assets.size) { pages.loadMore() }
                        Loading()
                    }
                }
            }
            if (selection.isActive) PickedBar(selection, { restore(selection.assets) }, { purge(selection.assets) }, Modifier.align(Alignment.BottomCenter))
        }
    }
    // What another device restored or wiped cannot stay selected.
    LaunchedEffect(pages.assets) { selection.assets.filter { picked -> pages.loaded && !pages.hasMore && pages.assets.none { it.id == picked.id } }.forEach(selection::toggle) }
}

/** Hold a photo to pick more than one of them. */
@Composable
private fun TrashTile(asset: Asset, selection: Selection, modifier: Modifier, onRestore: () -> Unit, onPurge: () -> Unit) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val haptics = rememberHaptics()
    PhotoTile(
        asset,
        Modifier.fillMaxWidth().aspectRatio(4f / 3).semantics { contentDescription = PhotoText.describe(asset) }.tap(
            shape = RoundedCornerShape(14.dp), scale = 1f,
            onLongPress = {
                haptics.lift()
                selection.toggle(asset)
            },
        ) { if (selection.isActive) selection.toggle(asset) },
        selected = if (selection.isActive) asset.id in selection else null, radius = 14.dp,
    )
    val days = trashDaysLeft(asset.deletedAt)
    Text(if (days == 1) t("photos.trashPage.dayLeft") else t("photos.trashPage.daysLeft", "days" to days), style = Sb.type.text, color = Sb.colors.muted)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        SbButton(t("photos.trashPage.restore"), onRestore, Modifier.weight(1f), compact = true)
        Box(Modifier.heightIn(min = 44.dp).tap(scale = 1f, onTap = onPurge).padding(horizontal = 12.dp), Alignment.Center) {
            Text(t("photos.trashPage.purge"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.danger)
        }
    }
}

@Composable
private fun PickedBar(selection: Selection, onRestore: () -> Unit, onPurge: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.navigationBarsPadding().padding(8.dp).clip(shape).background(Sb.colors.surface).border(1.dp, Color.White.copy(alpha = 0.15f), shape).padding(4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        SbIconButton(Lucide.X, t("photos.clearSelection"), selection::clear, tint = Color.White, size = 44.dp, iconSize = 20.dp)
        Text(t("photos.selectedCount", "count" to selection.assets.size), Modifier.padding(end = 8.dp), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Color.White)
        SbIconButton(Lucide.Undo2, t("photos.trashPage.restore"), onRestore, tint = Color.White, size = 44.dp, iconSize = 20.dp)
        SbIconButton(Lucide.Trash2, t("photos.trashPage.purge"), onPurge, tint = Sb.colors.danger, size = 44.dp, iconSize = 20.dp)
    }
}
