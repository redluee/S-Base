package nl.sbase.photos.timeline

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.CoverCard
import nl.sbase.photos.Event
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.MonthCount
import nl.sbase.photos.Nothing
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotoGridScope
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.Story
import nl.sbase.photos.YearCount
import nl.sbase.photos.event.ShareSheet
import nl.sbase.photos.flashbackStories
import nl.sbase.photos.rememberGridLayout
import nl.sbase.photos.rememberGridSize
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.viewer.QueryViewer
import nl.sbase.photos.viewer.StoryPlayer

enum class TimelineZoom(val key: String) {
    Years("years"), Moments("moments"), All("all");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Moments
    }
}

private class Opened(val query: AssetQuery, val first: List<Asset>, val id: String)

@Composable
fun PhotosScreen(startZoom: String? = null, startMonth: String? = null, upload: Boolean = false) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    var zoom by rememberSaveable { mutableStateOf(if (startMonth != null) TimelineZoom.All else TimelineZoom.of(startZoom)) }
    var month by rememberSaveable { mutableStateOf(startMonth) }
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var story by rememberSaveable { mutableStateOf<Int?>(null) }
    var sharing by remember { mutableStateOf<Event?>(null) }
    var opened by remember { mutableStateOf<Opened?>(null) }
    val months = rememberDoc(PhotoDocs.months).value
    val stories = flashbackStories(rememberDoc(PhotoDocs.flashbacks).value.data.orEmpty())
    val selection = remember { Selection() }
    val list = rememberLazyListState()
    fun go(next: TimelineZoom, at: String?) {
        zoom = next
        month = at
        selection.clear()
        scope.launch { list.scrollToItem(0) }
    }

    PhotosPage(t("photos.title"), PhotosTab.Timeline, startUpload = upload, selecting = selection.isActive) { padding, nav ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val layout = rememberGridLayout(maxWidth, rememberGridSize())
            val head = 2 + (if (stories.isEmpty()) 0 else 1) + (if (month == null) 0 else 1)
            val moments = if (zoom == TimelineZoom.Moments) rememberMoments(expanded) else null
            val library = if (zoom == TimelineZoom.All) rememberLibrary(months, month, layout, list, head) else null
            val years = if (zoom == TimelineZoom.Years) rememberDoc(PhotoDocs.years).value else null
            val first = rememberDoc(PhotoDocs.timeline()).value
            PullRefresh(first.refreshing || months.refreshing, { actions.refresh(PhotoDocs.timeline(), PhotoDocs.months, PhotoDocs.years, PhotoDocs.flashbacks) }) {
                PhotoGrid(
                    moments?.photos ?: library?.shown.orEmpty(),
                    onOpen = { asset ->
                        if (library != null) library.open(asset.id) else moments?.chapterOf(asset)?.let { (chapter, photos) -> opened = Opened(chapter.query, photos, asset.id) }
                    },
                    selection = selection, state = list, padding = padding, given = layout, onEnd = { moments?.more?.invoke() },
                ) {
                    full("nav") { nav() }
                    if (stories.isNotEmpty()) full("flashbacks") { Flashbacks(stories) { story = it } }
                    full("toolbar") { Toolbar(zoom, months.data.orEmpty(), month, { go(it, null) }) { go(if (it == null) zoom else TimelineZoom.All, it) } }
                    month?.let { chosen -> full("months") { YearMonths(months.data.orEmpty(), chosen) { go(TimelineZoom.All, it) } } }
                    when {
                        moments != null -> moments(
                            moments, { actions.refresh(PhotoDocs.timeline()) }, { navigate("/photos/event/${it.id}") }, { sharing = it }, { expanded = expanded + it.key },
                        ) { event, asset -> opened = Opened(AssetQuery(eventId = event.id), moments.chapters.first { it.event?.id == event.id }.preview, asset.id) }
                        library != null -> library(library, selection) { actions.refresh(PhotoDocs.months) }
                        years != null -> years(years, { actions.refresh(PhotoDocs.years) }) { year -> go(TimelineZoom.All, months.data?.firstOrNull { it.month.startsWith(year) }?.month) }
                    }
                }
                if (library != null) FastScroller(list, library.places, head)
                SelectionOverlay(selection, rememberPhotoActions())
            }
            library?.Viewer()
        }
    }
    story?.let { StoryPlayer(stories, it) { story = null } }
    sharing?.let { ShareSheet(it) { sharing = null } }
    opened?.let { QueryViewer(it.query, it.first, it.id, { opened = null }) }
}

/** `timeline/flashback-cards.tsx`: one card fills the width, more of them show that there is a next one. */
@Composable
private fun Flashbacks(stories: List<Story>, onOpen: (Int) -> Unit) = Column(Modifier.padding(top = 12.dp, bottom = 36.dp).semantics { contentDescription = t("photos.flashbacks") }) {
    Text(
        t("photos.flashbacksOf", "date" to PhotoText.dayMonth(Dates.today().toString())), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).semantics { heading() },
        style = Sb.type.title.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
    )
    BoxWithConstraints {
        val least = minOf(270.dp, maxWidth * 0.74f)
        val width = maxOf(least, (maxWidth - 32.dp - 8.dp * (stories.size - 1)) / stories.size)
        val state = rememberLazyListState()
        LazyRow(
            state = state, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        ) {
            itemsIndexed(stories, { _, story -> story.id }) { index, story ->
                CoverCard(story.assets.first(), Modifier.size(width, 210.dp).tap(shape = RoundedCornerShape(14.dp), scale = 1f) { onOpen(index) }) {
                    Text(story.title, style = Sb.type.heading, color = Color.White)
                    Text(story.subtitle, Modifier.padding(top = 4.dp), style = Sb.type.text, color = Tw.zinc200, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Toolbar(zoom: TimelineZoom, months: List<MonthCount>, month: String?, onZoom: (TimelineZoom) -> Unit, onMonth: (String?) -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(12.dp),
) {
    Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Sb.colors.surface).padding(4.dp).semantics { contentDescription = t("photos.zoomLevel") }) {
        for (option in TimelineZoom.entries) {
            val here = option == zoom
            Choice(t("photos.zoom.${option.key}"), here, if (here) Color.White else Color.Transparent, if (here) Tw.zinc950 else Tw.zinc300, 16.dp) { onZoom(option) }
        }
    }
    if (months.isNotEmpty()) MonthJump(months, month, onMonth)
}

@Composable
private fun Choice(text: String, here: Boolean, fill: Color, ink: Color, inset: Dp, onTap: () -> Unit) = Box(
    Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(fill).tap(shape = RoundedCornerShape(10.dp), scale = 1f, onTap = onTap).semantics { selected = here }.padding(horizontal = inset),
    Alignment.Center,
) { Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1) }

@Composable
private fun MonthJump(months: List<MonthCount>, month: String?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun label(entry: MonthCount) = "${PhotoText.month(entry.month)} (${entry.count})"
    Box {
        Row(
            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(Sb.colors.surface).tap(shape = RoundedCornerShape(14.dp), scale = 1f) { open = true }
                .semantics { contentDescription = t("photos.jumpToMonth") }.padding(start = 16.dp, end = 12.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Text(months.firstOrNull { it.month == month }?.let(::label) ?: t("photos.allMonths"), style = Sb.type.text.copy(fontSize = 16.sp), color = Color.White)
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Color.White)
        }
        SbMenu(
            open, { open = false },
            listOf(MenuItem(t("photos.allMonths"), selected = month == null) { onPick(null) }) + months.map { entry -> MenuItem(label(entry), selected = entry.month == month) { onPick(entry.month) } },
        )
    }
}

/** The other months of the same year. */
@Composable
private fun YearMonths(months: List<MonthCount>, month: String, onPick: (String) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp), Arrangement.spacedBy(4.dp),
) {
    for (entry in months) if (entry.month.take(4) == month.take(4)) {
        val here = entry.month == month
        Choice(PhotoText.month(entry.month).substringBefore(' ').replaceFirstChar { it.uppercase() }, here, if (here) Sb.colors.raised else Color.Transparent, if (here) Color.White else Tw.zinc400, 12.dp) { onPick(entry.month) }
    }
}

internal fun PhotoGridScope.years(state: DocState<List<YearCount>>, onRetry: () -> Unit, onPick: (String) -> Unit) {
    val years = state.data
    when {
        years == null && state.isLoading -> full("loading") { Loading() }
        years == null -> full("failed") { LoadFailed(state.error, onRetry, Modifier.padding(horizontal = 16.dp)) }
        years.isEmpty() -> full("empty") { NoPhotos() }
    }
    for (year in years.orEmpty()) full("year:${year.year}", "year") {
        CoverCard(
            year.cover, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().height(220.dp).semantics { contentDescription = t("photos.openYear", "year" to year.year) }
                .tap(shape = RoundedCornerShape(14.dp), scale = 1f) { onPick(year.year) },
            inset = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(year.year, style = Sb.type.heading.copy(fontSize = 36.sp, lineHeight = 1.em), color = Color.White)
            Text(PhotoText.count(year.count), Modifier.padding(top = 4.dp), style = Sb.type.text, color = Tw.zinc200)
        }
    }
}

@Composable
internal fun NoPhotos() = Nothing(t("photos.emptyTitle"), Modifier.padding(horizontal = 16.dp), t("app.photos.emptyText"))
