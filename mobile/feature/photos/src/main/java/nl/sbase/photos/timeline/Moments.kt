package nl.sbase.photos.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetImage
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.Chapter
import nl.sbase.photos.Event
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotoTile
import nl.sbase.photos.Story
import nl.sbase.photos.Timeline
import nl.sbase.photos.event.ShareSheet
import nl.sbase.photos.flashbackStories
import nl.sbase.photos.photoShade
import nl.sbase.photos.viewer.QueryViewer
import nl.sbase.photos.viewer.StoryPlayer

private class Loaded(val chapters: List<Chapter>, val first: DocState<Timeline>, val more: (() -> Unit)?)

@Composable
private fun rememberTimeline(): Loaded {
    var wanted by rememberSaveable { mutableIntStateOf(1) }
    val chapters = ArrayList<Chapter>()
    var cursor: String? = null
    var first: DocState<Timeline> = DocState()
    for (index in 0 until wanted) {
        val state = key(cursor) { rememberDoc(PhotoDocs.timeline(cursor)).value }
        if (index == 0) first = state
        val page = state.data ?: break
        chapters += page.chapters
        cursor = page.next ?: break
    }
    return Loaded(chapters.distinctBy { it.key }, first, if (cursor != null) ({ wanted++ }) else null)
}

private class Opened(val query: AssetQuery, val first: List<Asset>, val id: String)

@Composable
internal fun MomentsView(padding: PaddingValues, onUpload: () -> Unit) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val timeline = rememberTimeline()
    val stories = flashbackStories(rememberDoc(PhotoDocs.flashbacks).value.data.orEmpty())
    var story by remember { mutableStateOf<Int?>(null) }
    var sharing by remember { mutableStateOf<Event?>(null) }
    var opened by remember { mutableStateOf<Opened?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item("shortcuts") { Shortcuts(Modifier.padding(top = 4.dp)) }
        if (stories.isNotEmpty()) item("flashbacks") { Flashbacks(stories) { story = it } }
        when {
            timeline.first.isLoading -> item { TimelineSkeleton() }
            timeline.first.data == null -> item { FailureState(timeline.first.error, { actions.refresh(PhotoDocs.timeline()) }) }
            timeline.chapters.isEmpty() -> item { NoPhotos(onUpload) }
        }
        items(timeline.chapters, { it.key }, contentType = { if (it.event == null) "everyday" else it.event.status }) { chapter ->
            Box(Modifier.animateItem()) {
                val event = chapter.event
                when {
                    event == null -> EverydayChapter(chapter) { asset -> opened = Opened(AssetQuery(from = chapter.startAt, to = chapter.endAt), chapter.preview, asset.id) }
                    event.isSuggested -> SuggestionChapter(event, chapter.preview) { asset -> opened = Opened(AssetQuery(eventId = event.id), chapter.preview, asset.id) }
                    else -> EventChapter(event, chapter.preview, { navigate("/photos/event/${event.id}") }) { sharing = event }
                }
            }
        }
        timeline.more?.let { more ->
            item("more") {
                LaunchedEffect(timeline.chapters.size) { more() }
                TimelineSkeleton(1)
            }
        }
    }
    story?.let { StoryPlayer(stories, it) { story = null } }
    sharing?.let { ShareSheet(it) { sharing = null } }
    opened?.let { QueryViewer(it.query, it.first, it.id, { opened = null }) }
}

@Composable
internal fun TimelineSkeleton(count: Int = 3) = Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
    repeat(count) {
        Skeleton(Modifier.width(140.dp).height(18.dp))
        Skeleton(Modifier.fillMaxWidth().height(230.dp), 16.dp)
        Gap(12.dp)
    }
}

@Composable
private fun Flashbacks(stories: List<Story>, onOpen: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.semantics { contentDescription = t("photos.flashbacks") },
    ) {
        itemsIndexed(stories, { _, story -> story.id }) { index, story ->
            Box(Modifier.width(132.dp).aspectRatio(0.72f).tap(shape = RoundedCornerShape(18.dp)) { onOpen(index) }) {
                AssetImage(story.assets.first(), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(photoShade))
                Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                    Text(story.title, style = Sb.type.title, color = Color.White)
                    Text(story.subtitle, style = Sb.type.tiny, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ChapterDate(date: String, note: String? = null, dot: Color = Sb.colors.subtle) = Row(
    Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
    Text(date, style = Sb.type.label)
    if (note != null) Text(note, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun EverydayChapter(chapter: Chapter, onOpen: (Asset) -> Unit) {
    val navigate = LocalNavigate.current
    Column {
        ChapterDate(PhotoText.range(chapter.startAt, chapter.endAt), "${t("photos.everyday")}, ${PhotoText.count(chapter.count)}")
        Mosaic(chapter.preview, onOpen)
        if (chapter.count > chapter.preview.size) SbButton(
            t("photos.showAll", "count" to chapter.count), { navigate("/photos/period?from=${chapter.startAt}&to=${chapter.endAt}") },
            Modifier.padding(start = 16.dp, top = 10.dp), ButtonKind.Outline,
        )
    }
}

/** Rows of three or four that always fill the width. */
internal fun mosaicRows(count: Int): List<Int> = when {
    count <= 4 -> if (count == 0) emptyList() else listOf(count)
    count % 4 == 1 -> listOf(3) + mosaicRows(count - 3)
    count % 4 == 2 -> listOf(3, 3) + mosaicRows(count - 6)
    else -> listOf(4) + mosaicRows(count - 4)
}

@Composable
private fun Mosaic(assets: List<Asset>, onOpen: (Asset) -> Unit) = Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)), Arrangement.spacedBy(3.dp)) {
    var from = 0
    for (size in mosaicRows(assets.size)) {
        val row = assets.subList(from, from + size)
        from += size
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (asset in row) PhotoTile(
                asset, Modifier.weight(1f).aspectRatio(if (size < 3) 1.3f else 1f).semantics { contentDescription = PhotoText.describe(asset) }
                    .tap(shape = RoundedCornerShape(3.dp)) { onOpen(asset) },
            )
        }
    }
}

@Composable
private fun EventChapter(event: Event, preview: List<Asset>, onOpen: () -> Unit, onShare: () -> Unit) {
    val title = PhotoText.title(event)
    val cover = event.cover ?: preview.firstOrNull()
    val rest = preview.filter { it.id != cover?.id }.take(3)
    Column {
        ChapterDate(PhotoText.range(event.startAt, event.endAt), dot = Color.White)
        Column(
            Modifier.padding(horizontal = 16.dp).semantics { contentDescription = t("photos.openEvent", "title" to title) }
                .tap(shape = RoundedCornerShape(18.dp), onLongPress = onShare, onTap = onOpen),
            Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(if (rest.isEmpty()) 1.25f else 1.45f)) {
                if (cover != null) AssetImage(cover, Modifier.fillMaxSize(), "screen")
                Box(Modifier.fillMaxSize().background(photoShade))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp), Arrangement.spacedBy(3.dp)) {
                    Text(title, style = Sb.type.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(event.places.joinToString(", "), PhotoText.count(event.count)).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = Sb.type.small, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (rest.isNotEmpty()) Row(Modifier.fillMaxWidth().height(104.dp), Arrangement.spacedBy(3.dp)) {
                for (asset in rest) PhotoTile(asset, Modifier.weight(1f).fillMaxSize())
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy((-8).dp), Alignment.CenterVertically) {
                for (person in event.people.take(5)) FaceAvatar(person.faceId, person.name, 30.dp)
                if (event.people.isNotEmpty()) Text(
                    event.people.mapNotNull { it.name }.joinToString(", "), Modifier.padding(start = 16.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            SbButton(t(if (event.shared) "photos.shared" else "photos.share"), onShare, kind = ButtonKind.Ghost, icon = Lucide.Share2, compact = true)
        }
    }
}

@Composable
private fun SuggestionChapter(event: Event, preview: List<Asset>, onOpen: (Asset) -> Unit) {
    val navigate = LocalNavigate.current
    Column {
        ChapterDate(PhotoText.range(event.startAt, event.endAt), t("photos.newSuggestion"), Sb.colors.accent)
        SbCard(Modifier.padding(horizontal = 16.dp), padding = PaddingValues(0.dp)) {
            Row(Modifier.fillMaxWidth().height(112.dp), Arrangement.spacedBy(3.dp)) {
                for (asset in preview.take(4)) PhotoTile(asset, Modifier.weight(1f).fillMaxSize().tap(shape = RoundedCornerShape(3.dp)) { onOpen(asset) }, compact = true)
            }
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("photos.belongsTogether"), style = Sb.type.title)
                        Text((listOf(PhotoText.count(event.count)) + event.places).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted)
                    }
                    SbButton(t("photos.viewAll"), { navigate("/photos/event/${event.id}") }, kind = ButtonKind.Ghost, compact = true)
                }
                Gap(10.dp)
                SuggestionAnswer(event)
            }
        }
    }
}

/** Keep the suggestion under a name, or say that it is nothing. */
@Composable
fun SuggestionAnswer(event: Event, onDismissed: () -> Unit = {}) {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    var name by rememberSaveable(event.id) { mutableStateOf(PhotoText.title(event)) }
    fun keep() {
        if (name.isBlank()) return
        haptics.confirm()
        actions.submit(PhotoChanges.rename(event.id, name))
        notices.say(t("photos.eventKept"))
    }
    SbField(
        name, { name = it }, t("photos.eventName"),
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { keep() }),
    )
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        SbButton(t("photos.keepEvent"), ::keep, kind = ButtonKind.Primary, icon = Lucide.Check, enabled = name.isNotBlank())
        SbButton(
            t("photos.noEvent"),
            {
                actions.submit(PhotoChanges.dismiss(event))
                notices.say(t("photos.eventDismissed"))
                onDismissed()
            },
            kind = ButtonKind.Outline,
        )
    }
}
