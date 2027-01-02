package nl.sbase.photos.event

import nl.sbase.photos.timeline.GroupTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.ActionButton
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.CoverCard
import nl.sbase.photos.Event
import nl.sbase.photos.EventList
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.Nothing
import nl.sbase.photos.PersonRef
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDialog
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionExtra
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.Tone
import nl.sbase.photos.eventDays
import nl.sbase.photos.eventStory
import nl.sbase.photos.heroShade
import nl.sbase.photos.rememberPages
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.rememberRealKey
import nl.sbase.photos.timeline.rememberSuggestionAnswer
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

    PhotosPage(t("photos.title"), PhotosTab.Timeline, eventId = id, selecting = selection.isActive) { padding, nav ->
        if (event == null) {
            Column {
                nav()
                if (state.isLoading) Loading() else LoadFailed(state.error, { actions.refresh(PhotoDocs.event(id)) }, Modifier.padding(horizontal = 16.dp))
            }
            return@PhotosPage
        }
        PullRefresh(state.refreshing || pages.refreshing, { actions.refresh(PhotoDocs.event(id), PhotoDocs.assets(AssetQuery(eventId = id))) }) {
            PhotoGrid(ordered, { opened = it.id }, selection = selection, padding = padding) {
                full("nav") { nav() }
                full("hero") { Hero(event) { actions.submit(PhotoChanges.rename(id, it)) } }
                if (event.isSuggested) full("suggestion") { Suggestion(event, back) }
                full("actions") {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp), Arrangement.spacedBy(14.dp)) {
                        if (event.people.isNotEmpty()) People(event.people) { navigate("/photos/search?q=${urlPart(it)}") }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton(t(if (event.shared) "photos.shared" else "photos.share"), { sheet = "share" }, tone = Tone.Primary, icon = Lucide.ExternalLink)
                            ActionButton(t("photos.addPhotos"), { sheet = "upload" }, icon = Lucide.Upload)
                            ActionButton(t("photos.slideshow"), { sheet = "play" }, icon = Lucide.Play, enabled = ordered.any { it.isReady })
                            ActionButton("", { sheet = "menu" }, icon = Lucide.Ellipsis, description = t("photos.more"))
                        }
                    }
                }
                when {
                    pages.isLoading -> full("loading") { Loading() }
                    !pages.loaded -> full("failed") { LoadFailed(pages.error, { actions.refresh(PhotoDocs.assets(AssetQuery(eventId = id))) }, Modifier.padding(horizontal = 16.dp)) }
                    ordered.isEmpty() -> full("empty") { Nothing(t("photos.eventEmpty"), Modifier.padding(horizontal = 16.dp)) }
                }
                for ((index, day) in days.withIndex()) {
                    full("day:${day.date}", "day") { GroupTitle(PhotoText.shortDay(day.date), day.assets, selection, day.places.joinToString(", "), first = index == 0) }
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
        }
    }

    val close = { sheet = null }
    if (event != null) when (sheet) {
        "share" -> ShareSheet(event, close)
        "upload" -> UploadSheet(close, eventId = id)
        "play" -> StoryPlayer(listOf(eventStory(event, ordered)), 0, close)
        "menu" -> PhotoDialog(close, PhotoText.title(event)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(t("photos.mergeEvent"), { sheet = "merge" }, Modifier.fillMaxWidth(), icon = Lucide.Merge)
                ActionButton(t("photos.splitEvent"), { sheet = "split" }, Modifier.fillMaxWidth(), icon = Lucide.Scissors, enabled = days.size > 1)
                ActionButton(t("photos.deleteEvent"), {
                    sheet = null
                    confirm(t("photos.deleteEventTitle"), t("photos.deleteEventText"), t("photos.deleteEvent")) {
                        actions.submit(PhotoChanges.deleteEvent(event))
                        notices.say(t("photos.eventDeleted"))
                        back()
                    }
                }, Modifier.fillMaxWidth(), Tone.Danger, Lucide.Trash2)
            }
        }
        "merge" -> PhotoDialog(close, t("photos.mergeEvent"), scrolls = false) {
            Text(t("photos.mergeHint"), Modifier.padding(bottom = 12.dp), style = Sb.type.text, color = Tw.zinc400)
            EventList({ other ->
                core.scope.launch { core.store.submit(PhotoChanges.merge(event, other, core.store.peek(PhotoDocs.assets(AssetQuery(eventId = other.id)))?.assets.orEmpty())) }
                notices.say(t("photos.eventMerged"))
                sheet = null
            }, without = id)
        }
        "split" -> PhotoDialog(close, t("photos.splitEvent")) {
            Text(t("photos.splitHint"), Modifier.padding(bottom = 12.dp), style = Sb.type.text, color = Tw.zinc400)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (day in days.drop(1)) ActionButton(t("photos.splitFrom", "date" to PhotoText.shortDay(day.date)), {
                    sheet = null
                    split(day.assets.first().takenAt)
                }, Modifier.fillMaxWidth())
            }
        }
    }
    opened?.let { start -> Viewer(ordered, start, { opened = null }) }
}

/** `event-hero.tsx`: the name is a field on the photo, saved as soon as it is left. */
@Composable
private fun Hero(event: Event, onRename: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val title = PhotoText.title(event)
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    CoverCard(
        event.cover, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth().height(340.dp).clip(RoundedCornerShape(18.dp)), heroShade,
    ) {
        Text(PhotoText.range(event.startAt, event.endAt), style = Sb.type.text, color = Tw.zinc200)
        BasicTextField(
            draft ?: title, { draft = it.take(120) },
            Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics { contentDescription = t("photos.eventName") }.onFocusChanged {
                val name = draft?.trim()
                if (it.isFocused || draft == null) return@onFocusChanged
                draft = null
                if (!name.isNullOrEmpty() && name != title) onRename(name)
            },
            textStyle = Sb.type.display.copy(fontSize = 30.sp, lineHeight = 1.25.em, color = Color.White), cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            singleLine = true,
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().drawBehind {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                        drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx(), pathEffect = dash)
                    }.padding(vertical = 6.dp),
                ) { field() }
            },
        )
        Text(event.places.joinToString(", "), style = Sb.type.text.copy(fontSize = 15.2.sp), color = Tw.zinc200)
    }
}

@Composable
private fun Suggestion(event: Event, onDismissed: () -> Unit) {
    val answer = rememberSuggestionAnswer(event)
    FlowRow(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Sb.colors.surface).padding(12.dp),
        Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(t("photos.belongsTogether"), Modifier.weight(1f).widthIn(min = 180.dp), style = Sb.type.text, color = Tw.zinc300)
        ActionButton(t("photos.keepEvent"), { answer.keep(PhotoText.title(event)) }, tone = Tone.Primary, icon = Lucide.Check)
        ActionButton(t("photos.noEvent"), {
            answer.dismiss()
            onDismissed()
        }, tone = Tone.Outline)
    }
}

@Composable
private fun People(people: List<PersonRef>, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    for (person in people) Row(
        Modifier.heightIn(min = 44.dp).tap(scale = 1f) { onPick(person.name.orEmpty()) }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        FaceAvatar(person.faceId, person.name, 36.dp)
        Text(person.name.orEmpty(), style = Sb.type.text, color = Color.White)
    }
}
