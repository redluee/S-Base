package nl.sbase.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.StarOff
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** All moments that were loaded so far, newest first, with more on request. */
@Composable
fun rememberEvents(): Pair<List<Event>, (() -> Unit)?> {
    var wanted by remember { mutableIntStateOf(1) }
    val events = ArrayList<Event>()
    var cursor: String? = null
    for (index in 0 until wanted) {
        val page = androidx.compose.runtime.key(cursor) { rememberDoc(PhotoDocs.timeline(cursor)).value.data } ?: break
        events += page.chapters.mapNotNull { it.event }
        cursor = page.next ?: break
    }
    return events.distinctBy { it.id } to (if (cursor != null) ({ wanted++ }) else null)
}

/** `shared/event-list.tsx` */
@Composable
fun EventList(onPick: (Event) -> Unit, modifier: Modifier = Modifier, without: String? = null, header: (@Composable () -> Unit)? = null) {
    val (events, more) = rememberEvents()
    val shown = events.filter { it.id != without }
    LazyColumn(modifier.fillMaxWidth()) {
        if (header != null) item("header") { header() }
        if (shown.isEmpty() && more == null) item("none") { Text(t("photos.noEvents"), Modifier.padding(vertical = 12.dp), style = Sb.type.text, color = Tw.zinc400) }
        items(shown, { it.id }) { event -> PickRow(PhotoText.title(event), PhotoText.range(event.startAt, event.endAt), 56.dp) { onPick(event) } }
        if (more != null) item("more") { LaunchedEffect(events.size) { more() } }
    }
}

@Composable
private fun PickRow(title: String, detail: String, height: Dp, onTap: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    HairLine()
    Column(Modifier.fillMaxWidth().heightIn(min = height).tap(shape = RectangleShape, scale = 1f, onTap = onTap).padding(vertical = 8.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) Text(detail, style = Sb.type.small, color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MoveSheet(assets: List<Asset>, photos: PhotoActions, onClose: () -> Unit, onDone: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    fun finish(action: () -> Unit) {
        action()
        onDone()
        onClose()
    }
    fun make() {
        if (title.isNotBlank()) finish { photos.moveToNew(assets, title) }
    }
    PhotoDialog(onClose, t("photos.moveToEvent"), scrolls = false, unsaved = title.isNotBlank()) {
        EventList({ event -> finish { photos.move(assets, event.id) } }) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                SbField(
                    title, { title = it.take(120) }, t("photos.newEventName"), Modifier.weight(1f), placeholder = t("photos.newEventName"), showLabel = false, fill = Color.Black,
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { make() }),
                )
                ActionButton(t("photos.create"), ::make, tone = Tone.Primary, enabled = title.isNotBlank())
            }
            ActionButton(t("photos.removeFromEvent"), { finish { photos.move(assets, null) } }, Modifier.fillMaxWidth().padding(bottom = 12.dp), Tone.Outline)
        }
    }
}

@Composable
fun PlaceSheet(onClose: () -> Unit, canClear: Boolean = true, onPick: (Place?) -> Unit) {
    val core = LocalCore.current
    val known = rememberDoc(PhotoDocs.places).value.data.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<Pair<String, List<Place>>?>(null) }
    val text = query.trim()
    LaunchedEffect(text) {
        if (text.isEmpty()) return@LaunchedEffect
        delay(200)
        val places = try {
            core.api.get<List<Place>>("/photos/places/search?q=${urlPart(text)}")
        } catch (_: ApiException) {
            known.filter { fold(text) in fold(it.name) }
        }
        found = text to places
    }
    val choices = if (text.isEmpty()) known else placeChoices(found?.second.orEmpty(), query, found?.first.orEmpty())
    PhotoDialog(onClose, t("photos.places.title"), scrolls = false) { close ->
        fun pick(place: Place?) {
            onPick(place)
            close()
        }
        QuietLabel(t("photos.places.search"))
        SbField(query, { query = it.take(100) }, t("photos.places.search"), showLabel = false)
        val most = LocalConfiguration.current.screenHeightDp.dp * 0.45f
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 16.dp).heightIn(max = most)) {
            items(choices, { it.id ?: "${it.custom}-${it.name}-${it.lat}-${it.lon}" }) { place ->
                val detail = if (place.custom && place.id == null) t("photos.places.saveOwn") else listOfNotNull(
                    if (place.custom) t("photos.places.own") else place.country, if (place.count > 0) t("photos.places.count", "count" to place.count) else null,
                ).joinToString(" · ")
                PickRow(place.name, detail, 52.dp) { pick(place) }
            }
        }
        if (canClear) Box(Modifier.heightIn(min = 44.dp).tap(shape = RoundedCornerShape(10.dp), scale = 1f) { pick(null) }.padding(horizontal = 10.dp), Alignment.Center) {
            Text(t("photos.places.clear"), style = Sb.type.text, color = Sb.colors.muted)
        }
    }
}

data class SelectionExtra(val label: String, val icon: ImageVector, val run: (List<Asset>) -> Unit)

/** `shared/selection-bar.tsx`: as wide as what is in it, on more lines when that does not fit. */
@Composable
fun SelectionBar(selection: Selection, photos: PhotoActions, modifier: Modifier = Modifier, extra: List<SelectionExtra> = emptyList()) {
    var moving by remember { mutableStateOf(false) }
    var placing by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val assets = selection.assets
    fun run(action: () -> Unit) {
        haptics.confirm()
        action()
        selection.clear()
    }
    val shape = RoundedCornerShape(18.dp)
    FlowRow(
        modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp).widthIn(max = 448.dp).fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, Color.White.copy(alpha = 0.15f), shape)
            .pointerInput(Unit) { detectTapGestures { } }.padding(4.dp).semantics { contentDescription = t("photos.selectionActions") },
        Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(4.dp),
    ) {
        BarButton(Lucide.X, t("photos.clearSelection"), selection::clear)
        Box(Modifier.height(44.dp).padding(end = 8.dp), Alignment.Center) {
            Text(
                t("photos.selectedCount", "count" to assets.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Color.White, maxLines = 1,
            )
        }
        val allFavorite = assets.isNotEmpty() && assets.all { it.favorite }
        BarButton(if (allFavorite) Lucide.StarOff else Lucide.Star, t(if (allFavorite) "photos.unfavorite" else "photos.favorite")) { run { photos.favorite(assets, !allFavorite) } }
        BarButton(Lucide.FolderInput, t("photos.moveToEvent")) { moving = true }
        BarButton(Lucide.MapPin, t("photos.setPlace")) { placing = true }
        BarButton(Lucide.Download, t("photos.download")) { run { photos.download(assets) } }
        BarButton(Lucide.Share2, t("app.photos.send")) { run { photos.send(assets) } }
        BarButton(Lucide.Trash2, t("photos.toTrash")) { run { photos.trash(assets) } }
        for (item in extra) BarButton(item.icon, item.label) { run { item.run(assets) } }
    }
    if (moving) MoveSheet(assets, photos, { moving = false }, selection::clear)
    if (placing) PlaceSheet({ placing = false }) { place ->
        photos.place(assets, place)
        selection.clear()
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onTap: () -> Unit) = SbIconButton(icon, label, onTap, tint = Color.White, size = 44.dp, iconSize = 20.dp)
