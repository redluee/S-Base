package nl.sbase.photos.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.Selection
import nl.sbase.photos.TRASH_DAYS
import nl.sbase.photos.rememberPages
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.timeline.TimelineSkeleton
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
    SbScreen(
        t("photos.trash"), maxWidth = 1100.dp,
        actions = {
            if (pages.assets.isNotEmpty()) SbButton(t("photos.trashPage.emptyAll"), {
                confirm(t("photos.trashPage.emptyTitle"), t("photos.trashPage.emptyHint"), t("photos.trashPage.emptyAll")) {
                    actions.submit(PhotoChanges.emptyTrash())
                    selection.clear()
                }
            }, Modifier.padding(end = 8.dp), ButtonKind.Danger, compact = true)
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            PullRefresh(pages.refreshing, { actions.refresh(PhotoDocs.assets(query)) }) {
                PhotoGrid(pages.assets, selection::toggle, selection = selection, padding = padding, onEnd = pages.loadMore) {
                    full("intro") { Text(t("photos.trashPage.intro", "days" to TRASH_DAYS), Modifier.padding(16.dp), style = Sb.type.small, color = Sb.colors.muted) }
                    when {
                        pages.isLoading -> full("loading") { TimelineSkeleton(1) }
                        !pages.loaded -> full("failed") { FailureState(pages.error, { actions.refresh(PhotoDocs.assets(query)) }) }
                        pages.assets.isEmpty() -> full("empty") { EmptyState(t("photos.trashPage.nothing"), icon = Lucide.Trash2) }
                    }
                    photos(pages.assets) { asset ->
                        val days = trashDaysLeft(asset.deletedAt)
                        if (days == 1) t("photos.trashPage.dayLeft") else t("photos.trashPage.daysLeft", "days" to days)
                    }
                }
            }
            if (selection.isActive) Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(8.dp).clip(RoundedCornerShape(20.dp)).background(Sb.colors.raised).padding(4.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                val picked = selection.assets
                SbIconButton(Lucide.X, t("photos.clearSelection"), selection::clear)
                Text(picked.size.toString(), Modifier.weight(1f), style = Sb.type.title)
                SbButton(t("photos.trashPage.purge"), {
                    confirm(t("photos.trashPage.purgeTitle"), t(if (picked.size == 1) "photos.trashPage.purgeHint" else "app.photos.purgeMany"), t("photos.trashPage.purge")) {
                        actions.submit(*PhotoChanges.purge(picked).toTypedArray())
                        selection.clear()
                    }
                }, kind = ButtonKind.Danger, icon = Lucide.Trash2)
                SbButton(t("photos.trashPage.restore"), {
                    haptics.confirm()
                    photos.restore(picked)
                    selection.clear()
                }, kind = ButtonKind.Primary, icon = Lucide.Undo2)
            }
        }
    }
    // What another device restored or wiped cannot stay selected.
    LaunchedEffect(pages.assets) { selection.assets.filter { picked -> pages.loaded && !pages.hasMore && pages.assets.none { it.id == picked.id } }.forEach(selection::toggle) }
}
