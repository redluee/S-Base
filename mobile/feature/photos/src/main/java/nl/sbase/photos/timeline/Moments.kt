package nl.sbase.photos.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.ActionButton
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetImage
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.Chapter
import nl.sbase.photos.CoverCard
import nl.sbase.photos.Event
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.Pages
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGridScope
import nl.sbase.photos.PhotoText
import nl.sbase.photos.TextLink
import nl.sbase.photos.Timeline
import nl.sbase.photos.Tone
import nl.sbase.photos.rememberPages

internal val Chapter.query get() = event?.let { AssetQuery(eventId = it.id) } ?: AssetQuery(from = minOf(startAt, endAt), to = maxOf(startAt, endAt))

/** The chapters that were loaded so far, with every photo of an ordinary day that was unfolded. */
internal class Moments(val chapters: List<Chapter>, val first: DocState<Timeline>, private val whole: Map<String, Pages>, val more: () -> Unit, val hasMore: Boolean) {
    fun pagesOf(chapter: Chapter) = whole[chapter.key]
    fun photosOf(chapter: Chapter) = pagesOf(chapter)?.assets?.ifEmpty { null } ?: chapter.preview

    /** Only what is in a grid can be selected. */
    val photos = chapters.filter { it.event == null }.flatMap(::photosOf)
    fun chapterOf(asset: Asset) = chapters.firstOrNull { it.event == null && asset in photosOf(it) }?.let { it to photosOf(it) }
}

@Composable
internal fun rememberMoments(expanded: List<String>): Moments {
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
    val all = chapters.distinctBy { it.key }
    val whole = HashMap<String, Pages>()
    for (chapter in all) if (chapter.key in expanded) key(chapter.key) { whole[chapter.key] = rememberPages(chapter.query) }
    val hasMore = cursor != null
    return Moments(all, first, whole, {
        if (hasMore) wanted++
        whole.values.forEach { if (it.hasMore) it.loadMore() }
    }, hasMore)
}

internal fun PhotoGridScope.moments(
    moments: Moments, onRetry: () -> Unit, onOpen: (Event) -> Unit, onShare: (Event) -> Unit, onExpand: (Chapter) -> Unit, onPhoto: (Event, Asset) -> Unit,
) {
    when {
        moments.first.isLoading -> full("loading") { Loading() }
        moments.first.data == null -> full("failed") { LoadFailed(moments.first.error, onRetry, Modifier.padding(horizontal = 16.dp)) }
        moments.chapters.isEmpty() -> full("empty") { NoPhotos() }
    }
    for (chapter in moments.chapters) {
        val event = chapter.event
        val range = if (event == null) PhotoText.range(chapter.startAt, chapter.endAt) else PhotoText.range(event.startAt, event.endAt)
        when {
            event == null -> {
                full("${chapter.key}:title", "chapterTitle") { ChapterTitle(range, "${t("photos.everyday")}, ${PhotoText.count(chapter.count)}") }
                photos(moments.photosOf(chapter))
                full("${chapter.key}:end", "chapterEnd") {
                    val pages = moments.pagesOf(chapter)
                    when {
                        pages?.isLoading == true -> Loading(Modifier.padding(bottom = 40.dp))
                        pages == null && chapter.count > chapter.preview.size -> ActionButton(
                            t("photos.showAll", "count" to chapter.count), { onExpand(chapter) }, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 40.dp), Tone.Outline,
                        )
                        else -> Gap(40.dp)
                    }
                }
            }
            event.isSuggested -> full(chapter.key, "suggestion") { SuggestionChapter(range, event, chapter.preview, { onOpen(event) }) { onPhoto(event, it) } }
            else -> full(chapter.key, "event") { EventChapter(range, event, chapter.preview, { onOpen(event) }) { onShare(event) } }
        }
    }
    if (moments.hasMore) full("more") { Loading() }
}

@Composable
private fun ChapterTitle(date: String, note: String? = null, dot: Color = Tw.zinc500) = Row(
    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
    Text(date, Modifier.semantics { heading() }, style = Sb.type.title.copy(fontSize = 15.2.sp, fontWeight = FontWeight.SemiBold), color = Color.White)
    if (note != null) Text(note, style = Sb.type.text, color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun EventChapter(range: String, event: Event, preview: List<Asset>, onOpen: () -> Unit, onShare: () -> Unit) {
    val title = PhotoText.title(event)
    val cover = event.cover ?: preview.firstOrNull()
    val rest = preview.filter { it.id != cover?.id }.take(3)
    Column(Modifier.padding(bottom = 40.dp)) {
        ChapterTitle(range, dot = Color.White)
        Column(
            Modifier.padding(horizontal = 16.dp).semantics { contentDescription = t("photos.openEvent", "title" to title) }
                .tap(shape = RoundedCornerShape(14.dp), scale = 1f, onLongPress = onShare, onTap = onOpen),
            Arrangement.spacedBy(4.dp),
        ) {
            CoverCard(cover, Modifier.fillMaxWidth().height(270.dp)) {
                Text(title, style = Sb.type.heading.copy(fontSize = 24.sp, lineHeight = 1.25.em), color = Color.White)
                Text(listOf(event.places.joinToString(", "), PhotoText.count(event.count)).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 8.dp), style = Sb.type.text, color = Tw.zinc200)
            }
            // The first of three, and each of two, has a row of its own.
            val rows = if (rest.size == 3) listOf(rest.take(1), rest.drop(1)) else rest.map { listOf(it) }
            if (rows.isNotEmpty()) Column(Modifier.fillMaxWidth().height(208.dp), Arrangement.spacedBy(4.dp)) {
                for (row in rows) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                    for (asset in row) AssetImage(asset, Modifier.weight(1f).fillMaxSize())
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    for (person in event.people.take(5)) FaceAvatar(person.faceId, person.name, 32.dp, Modifier.border(2.dp, Color.Black, CircleShape))
                }
                Text(event.people.mapNotNull { it.name }.joinToString(", "), Modifier.padding(start = 10.dp), style = Sb.type.text, color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ActionButton(t(if (event.shared) "photos.shared" else "photos.share"), onShare, tone = Tone.Outline, icon = Lucide.ExternalLink)
        }
    }
}

@Composable
private fun SuggestionChapter(range: String, event: Event, preview: List<Asset>, onOpen: () -> Unit, onPhoto: (Asset) -> Unit) = Column(Modifier.padding(bottom = 40.dp)) {
    ChapterTitle(range, t("photos.newSuggestion"), Sb.colors.accent)
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Sb.colors.surface)) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
            val rows = preview.take(4).chunked(2)
            for (row in rows) Row(Modifier.fillMaxWidth().height(if (rows.size == 1) 256.dp else 128.dp), Arrangement.spacedBy(3.dp)) {
                for (asset in row) AssetImage(
                    asset, Modifier.weight(1f).fillMaxSize().semantics { contentDescription = PhotoText.describe(asset) }.tap(shape = RectangleShape, scale = 1f) { onPhoto(asset) },
                )
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        Column(Modifier.padding(20.dp)) {
            Text(t("photos.belongsTogether"), Modifier.padding(bottom = 6.dp).semantics { heading() }, style = Sb.type.heading.copy(lineHeight = 1.25.em), color = Color.White)
            Text(listOf(PhotoText.count(event.count), event.places.joinToString(", ")).filter { it.isNotEmpty() }.joinToString(" · "), style = Sb.type.text, color = Tw.zinc400)
            TextLink(t("photos.viewAll"), onOpen)
            SuggestionAnswer(event, Modifier.padding(top = 14.dp))
        }
    }
}

/** Keep the suggestion under a name, or say that it is nothing. */
@Composable
private fun SuggestionAnswer(event: Event, modifier: Modifier = Modifier) {
    val answer = rememberSuggestionAnswer(event)
    var name by rememberSaveable(event.id) { mutableStateOf(PhotoText.title(event)) }
    fun keep() {
        if (name.isNotBlank()) answer.keep(name)
    }
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Text(t("photos.eventName"), Modifier.clearAndSetSemantics { }, style = Sb.type.small, color = Tw.zinc400)
        SbField(
            name, { name = it.take(120) }, t("photos.eventName"), showLabel = false, fill = Color.Black,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { keep() }),
        )
        FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            ActionButton(t("photos.keepEvent"), ::keep, tone = Tone.Primary, icon = Lucide.Check, enabled = name.isNotBlank())
            ActionButton(t("photos.noEvent"), { answer.dismiss() }, tone = Tone.Outline)
        }
    }
}

class SuggestionAnswers(val keep: (String) -> Unit, val dismiss: () -> Unit)

@Composable
fun rememberSuggestionAnswer(event: Event): SuggestionAnswers {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    return SuggestionAnswers(
        { name ->
            haptics.confirm()
            actions.submit(PhotoChanges.rename(event.id, name))
            notices.say(t("photos.eventKept"))
        },
        {
            actions.submit(PhotoChanges.dismiss(event))
            notices.say(t("photos.eventDismissed"))
        },
    )
}
