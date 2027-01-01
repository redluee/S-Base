package nl.sbase.photos.timeline

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarSearch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPinned
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Users
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.MonthCount
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.upload.UploadPill
import nl.sbase.photos.upload.UploadSheet

enum class TimelineZoom(val key: String) {
    Years("years"), Moments("moments"), All("all");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Moments
    }
}

@Composable
fun PhotosScreen(startZoom: String? = null, startMonth: String? = null, upload: Boolean = false) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    var zoom by rememberSaveable { mutableStateOf(if (startMonth != null) TimelineZoom.All else TimelineZoom.of(startZoom)) }
    var month by rememberSaveable { mutableStateOf(startMonth) }
    var uploading by rememberSaveable { mutableStateOf(upload) }
    var jumping by rememberSaveable { mutableStateOf(false) }
    val months = rememberDoc(PhotoDocs.months).value
    val selection = remember { Selection() }
    val kept = rememberSaveableStateHolder()
    fun goTo(value: String) {
        month = value
        zoom = TimelineZoom.All
    }

    SbScreen(
        t("photos.title"), large = true,
        actions = {
            SbIconButton(Lucide.Search, t("photos.search"), { navigate("/photos/search") })
            if (!months.data.isNullOrEmpty()) SbIconButton(Lucide.CalendarSearch, t("photos.jumpToMonth"), { jumping = true })
            OverflowMenu(
                listOf(
                    MenuItem(t("photos.favorites"), Lucide.Star) { navigate("/photos/favorites") },
                    MenuItem(t("photos.trash"), Lucide.Trash2) { navigate("/photos/trash") },
                    MenuItem(t("photos.devices.title"), Lucide.Smartphone) { navigate("/photos/devices") },
                ),
                t("photos.more"),
            )
        },
        fab = if (selection.isActive) null else ({ SbFab(Lucide.Upload, t("photos.upload"), { uploading = true }) }),
        maxWidth = 1100.dp,
    ) { padding ->
        Column(Modifier.fillMaxSize()) {
            Segmented(
                TimelineZoom.entries.map { it to t("photos.zoom.${it.key}") }, zoom,
                {
                    month = null
                    zoom = it
                },
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val first = rememberDoc(PhotoDocs.timeline()).value
            PullRefresh(first.refreshing || months.refreshing, { actions.refresh(PhotoDocs.timeline(), PhotoDocs.months, PhotoDocs.years, PhotoDocs.flashbacks) }) {
                Crossfade(zoom, label = "zoom") { shown ->
                    kept.SaveableStateProvider(shown.key) {
                        when (shown) {
                            TimelineZoom.Years -> YearsView(padding) { year -> months.data?.firstOrNull { it.month.startsWith(year) }?.let { goTo(it.month) } }
                            TimelineZoom.Moments -> MomentsView(padding) { uploading = true }
                            TimelineZoom.All -> AllView(months, month, { month = null }, selection, padding) { uploading = true }
                        }
                    }
                }
                SelectionOverlay(selection, rememberPhotoActions())
                if (!selection.isActive) UploadPill({ uploading = true }, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(20.dp))
            }
        }
    }
    if (uploading) UploadSheet({ uploading = false })
    if (jumping) MonthSheet(months.data.orEmpty(), { jumping = false }, ::goTo)
}

/** Where else to go; the web app has these in its side bar. */
@Composable
internal fun Shortcuts(modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    ChipRow(modifier) {
        SbChip(t("photos.people"), false, { navigate("/photos/people") }, icon = Lucide.Users)
        SbChip(t("photos.map"), false, { navigate("/photos/map") }, icon = Lucide.MapPinned)
        SbChip(t("photos.favorites"), false, { navigate("/photos/favorites") }, icon = Lucide.Star)
    }
}

@Composable
internal fun NoPhotos(onUpload: () -> Unit, modifier: Modifier = Modifier) = EmptyState(
    t("photos.emptyTitle"), modifier, t("app.photos.emptyText"), Lucide.Upload,
) { SbButton(t("photos.upload"), onUpload, kind = ButtonKind.Primary, icon = Lucide.Upload) }

@Composable
private fun MonthSheet(months: List<MonthCount>, onClose: () -> Unit, onPick: (String) -> Unit) {
    SbSheet(onClose, title = t("photos.jumpToMonth"), scrolls = false) { close ->
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(months.groupBy { it.month.take(4) }.toList(), { it.first }) { (year, list) ->
                Text(year, Modifier.padding(top = 12.dp, bottom = 2.dp), style = Sb.type.title)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (entry in list.reversed()) SbChip("${PhotoText.monthName(entry.month)}  ${entry.count}", false, {
                        onPick(entry.month)
                        close()
                    })
                }
            }
        }
    }
}
