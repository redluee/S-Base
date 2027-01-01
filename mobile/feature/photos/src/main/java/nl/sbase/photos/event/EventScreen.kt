package nl.sbase.photos.event

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.AssetImage
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.Day
import nl.sbase.photos.Event
import nl.sbase.photos.EventPicker
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.SelectionExtra
import nl.sbase.photos.TextSheet
import nl.sbase.photos.eventDays
import nl.sbase.photos.eventStory
import nl.sbase.photos.photoShade
import nl.sbase.photos.rememberPages
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.rememberRealKey
import nl.sbase.photos.timeline.SuggestionAnswer
import nl.sbase.photos.upload.UploadPill
import nl.sbase.photos.upload.UploadSheet
import nl.sbase.photos.urlPart
import nl.sbase.photos.viewer.StoryPlayer
import nl.sbase.photos.viewer.Viewer

@Composable
fun EventScreen(key: String) {
    val id = rememberRealKey(key)
    val core = LocalCore.current
    val back = LocalBack.current
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val photos = rememberPhotoActions()
    val confirm = rememberConfirm()
    val state = rememberDoc(PhotoDocs.event(id)).value
    // While the page moves from its temporary id to the real one.
    var last by remember { mutableStateOf<Event?>(null) }
    LaunchedEffect(state.data) { state.data?.let { last = it } }
    val event = state.data ?: last
    val pages = rememberPages(AssetQuery(eventId = id))
    LaunchedEffect(pages.assets.size, pages.hasMore) { if (pages.hasMore) pages.loadMore() }
    val days = remember(pages.assets) { eventDays(pages.assets) }
    val ordered = remember(days) { days.flatMap { it.assets } }
    val selection = remember { Selection() }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

    fun split(at: String) {
        val made = PhotoChanges.newKey()
        val change = event?.let { PhotoChanges.split(it, ordered, at, made) } ?: return notices.error(t("photos.splitEmptySide"))
        actions.submit(change)
        notices.say(t("photos.eventSplit"))
        navigate("/photos/event/$made")
    }

    SbScreen(
        event?.let(PhotoText::title) ?: t("photos.event"), maxWidth = 1100.dp,
        actions = {
            if (event != null) {
                SbIconButton(Lucide.Share2, t(if (event.shared) "photos.shared" else "photos.share"), { sheet = "share" }, tint = if (event.shared) Sb.colors.accent else Sb.colors.text)
                OverflowMenu(
                    listOf(
                        MenuItem(t("photos.eventName"), Lucide.Pencil) { sheet = "name" },
                        MenuItem(t("photos.mergeEvent"), Lucide.Merge) { sheet = "merge" },
                        MenuItem(t("photos.splitEvent"), Lucide.Scissors, enabled = days.size > 1) { sheet = "split" },
                        MenuItem(t("photos.deleteEvent"), Lucide.Trash2, danger = true) {
                            confirm(t("photos.deleteEventTitle"), t("photos.deleteEventText"), t("photos.deleteEvent")) {
                                actions.submit(PhotoChanges.deleteEvent(event))
                                notices.say(t("photos.eventDeleted"))
                                back()
                            }
                        },
                    ),
                    t("photos.more"),
                )
            }
        },
    ) { padding ->
        if (event == null) {
            if (state.isLoading) ListSkeleton() else FailureState(state.error, { actions.refresh(PhotoDocs.event(id)) })
            return@SbScreen
        }
        PullRefresh(state.refreshing || pages.refreshing, { actions.refresh(PhotoDocs.event(id), PhotoDocs.assets(AssetQuery(eventId = id))) }) {
            PhotoGrid(ordered, { opened = it.id }, selection = selection, state = rememberLazyGridState(), padding = padding) {
                full("hero") { Hero(event, { sheet = "name" }) }
                if (event.isSuggested) full("suggestion") {
                    Column(Modifier.padding(16.dp)) {
                        Text(t("photos.belongsTogether"), Modifier.padding(bottom = 8.dp), style = Sb.type.title)
                        SuggestionAnswer(event, back)
                    }
                }
                full("actions") {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                        SbButton(t("photos.play"), { sheet = "play" }, Modifier.weight(1f), if (event.isSuggested) ButtonKind.Outline else ButtonKind.Primary, Lucide.Play, enabled = ordered.any { it.isReady })
                        SbButton(t("app.photos.add"), { sheet = "upload" }, Modifier.weight(1f), ButtonKind.Outline, Lucide.ImagePlus)
                    }
                }
                if (event.people.isNotEmpty()) full("people") {
                    ChipRow {
                        for (person in event.people) Row(
                            Modifier.height(48.dp).tap(shape = CircleShape) { navigate("/photos/search?q=${urlPart(person.name.orEmpty())}") }.padding(end = 12.dp),
                            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                        ) {
                            FaceAvatar(person.faceId, person.name, 36.dp)
                            Text(person.name.orEmpty(), style = Sb.type.label)
                        }
                    }
                }
                when {
                    pages.isLoading -> full("loading") { ListSkeleton(3) }
                    !pages.loaded -> full("failed") { FailureState(pages.error, { actions.refresh(PhotoDocs.assets(AssetQuery(eventId = id))) }) }
                    ordered.isEmpty() -> full("empty") { EmptyState(t("photos.eventEmpty"), icon = Lucide.Image) }
                }
                for (day in days) {
                    full("day:${day.date}") { DayTitle(day, selection) }
                    photos(day.assets)
                }
            }
            val single = selection.assets.singleOrNull()
            SelectionOverlay(
                selection, photos,
                if (single == null) emptyList() else listOf(
                    SelectionExtra(t("photos.setCover"), Lucide.Image) {
                        actions.submit(PhotoChanges.cover(id, it.first()))
                        notices.say(t("photos.coverSaved"))
                    },
                    SelectionExtra(t("photos.splitHere"), Lucide.Scissors) { split(it.first().takenAt) },
                ),
            )
            if (!selection.isActive) UploadPill({ sheet = "upload" }, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(20.dp))
        }
    }

    val close = { sheet = null }
    if (event != null) when (sheet) {
        "share" -> ShareSheet(event, close)
        "upload" -> UploadSheet(close, eventId = id)
        "name" -> TextSheet(t("photos.eventName"), t("photos.eventName"), PhotoText.title(event), close) { actions.submit(PhotoChanges.rename(id, it)) }
        "play" -> StoryPlayer(listOf(eventStory(event, ordered)), 0, close)
        "merge" -> EventPicker(t("photos.mergeEvent"), close, t("photos.mergeHint"), without = id) { other ->
            core.scope.launch { core.store.submit(PhotoChanges.merge(event, other, core.store.peek(PhotoDocs.assets(AssetQuery(eventId = other.id)))?.assets.orEmpty())) }
            notices.say(t("photos.eventMerged"))
        }
        "split" -> SplitSheet(days, close, ::split)
    }
    opened?.let { start -> Viewer(ordered, start, { opened = null }) }
}

@Composable
private fun Hero(event: Event, onRename: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(300.dp).padding(horizontal = 12.dp).tap(shape = RoundedCornerShape(22.dp), label = t("photos.eventName"), onTap = onRename)) {
        event.cover?.let { AssetImage(it, Modifier.fillMaxSize(), "screen") } ?: Box(Modifier.fillMaxSize().background(Sb.colors.raised))
        Box(Modifier.fillMaxSize().background(photoShade))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp), Arrangement.spacedBy(4.dp)) {
            Text(PhotoText.range(event.startAt, event.endAt), style = Sb.type.small, color = Color.White.copy(alpha = 0.85f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PhotoText.title(event), Modifier.weight(1f, fill = false), style = Sb.type.display, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Icon(Lucide.Pencil, null, Modifier.size(16.dp), tint = Color.White.copy(alpha = 0.7f))
            }
            Text((listOf(PhotoText.count(event.count)) + event.places).joinToString(" · "), style = Sb.type.small, color = Color.White.copy(alpha = 0.85f), maxLines = 2)
        }
    }
}

@Composable
internal fun DayTitle(day: Day, selection: Selection) = Row(
    // One height with and without the button, so nothing moves under the finger when selecting starts.
    Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text(PhotoText.shortDay(day.date), style = Sb.type.title)
    Text(day.places.joinToString(", "), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (selection.isActive) SbButton(t("photos.select"), { selection.toggleAll(day.assets) }, kind = ButtonKind.Ghost, compact = true)
}

@Composable
private fun SplitSheet(days: List<Day>, onClose: () -> Unit, onSplit: (String) -> Unit) = SbSheet(onClose, title = t("photos.splitEvent")) { close ->
    Text(t("photos.splitHint"), style = Sb.type.small, color = Sb.colors.muted)
    Gap(8.dp)
    for (day in days.drop(1)) SbRow(
        t("photos.splitFrom", "date" to PhotoText.shortDay(day.date)), detail = (listOf(PhotoText.count(day.assets.size)) + day.places).joinToString(" · "),
        leading = { AssetImage(day.assets.first(), Modifier.size(48.dp)) },
        onClick = {
            onSplit(day.assets.first().takenAt)
            close()
        },
    )
}
