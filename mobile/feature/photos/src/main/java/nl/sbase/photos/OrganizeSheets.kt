package nl.sbase.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.MapPinOff
import com.composables.icons.lucide.MapPinPlus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.StarOff
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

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

@Composable
fun EventPicker(title: String, onClose: () -> Unit, hint: String? = null, without: String? = null, header: @Composable (close: () -> Unit) -> Unit = {}, onPick: (Event) -> Unit) {
    val (events, more) = rememberEvents()
    SbSheet(onClose, title = title, scrolls = false) { close ->
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            item { header(close) }
            if (hint != null) item { Text(hint, Modifier.padding(bottom = 8.dp), style = Sb.type.small, color = Sb.colors.muted) }
            val shown = events.filter { it.id != without }
            if (shown.isEmpty()) item { Text(t("photos.noEvents"), Modifier.padding(vertical = 16.dp), color = Sb.colors.muted) }
            items(shown, { it.id }) { event ->
                SbRow(
                    PhotoText.title(event), detail = "${PhotoText.range(event.startAt, event.endAt)} · ${PhotoText.count(event.count)}",
                    leading = { event.cover?.let { AssetImage(it, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))) } },
                    onClick = {
                        onPick(event)
                        close()
                    },
                )
            }
            if (more != null) item { LaunchedEffect(events.size) { more() } }
        }
    }
}

@Composable
fun MoveSheet(assets: List<Asset>, photos: PhotoActions, onClose: () -> Unit, onDone: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    EventPicker(
        t("photos.moveToEvent"), onClose,
        header = { close ->
            fun make() {
                if (title.isBlank()) return
                photos.moveToNew(assets, title)
                onDone()
                close()
            }
            SbField(
                title, { title = it }, t("photos.newEventName"),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                actions = KeyboardActions(onDone = { make() }),
                trailing = { SbIconButton(Lucide.Plus, t("photos.create"), ::make, enabled = title.isNotBlank(), tint = Sb.colors.accent) },
            )
            if (assets.any { it.eventId != null }) SbButton(
                t("photos.removeFromEvent"),
                {
                    photos.move(assets, null)
                    onDone()
                    close()
                },
                Modifier.fillMaxWidth().padding(top = 8.dp), ButtonKind.Outline,
            )
            Gap(8.dp)
        },
    ) {
        photos.move(assets, it.id)
        onDone()
    }
}

@Composable
fun PlaceSheet(onClose: () -> Unit, current: PlaceRef? = null, canClear: Boolean = true, onPick: (Place?) -> Unit) {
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
    SbSheet(onClose, title = t("photos.places.title"), scrolls = false) { close ->
        SearchField(query, { query = it.take(100) }, t("photos.places.search"))
        Gap(8.dp)
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 460.dp)) {
            if (canClear && current != null && text.isEmpty()) item {
                SbRow(t("photos.places.clear"), detail = current.name, leading = { Icon(Lucide.MapPinOff, null, tint = Sb.colors.muted) }, onClick = {
                    onPick(null)
                    close()
                })
            }
            items(choices, { it.id ?: "${it.custom}-${it.name}-${it.lat}-${it.lon}" }) { place ->
                val own = place.custom && place.id == null
                SbRow(
                    place.name,
                    detail = if (own) t("photos.places.saveOwn") else listOfNotNull(
                        if (place.custom) t("photos.places.own") else place.country,
                        if (place.count > 0) t("photos.places.count", "count" to place.count) else null,
                    ).joinToString(" · ").ifEmpty { null },
                    leading = { Icon(if (own) Lucide.MapPinPlus else Lucide.MapPin, null, tint = if (own) Sb.colors.accent else Sb.colors.muted) },
                    onClick = {
                        onPick(place)
                        close()
                    },
                )
            }
        }
    }
}

data class SelectionExtra(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val run: (List<Asset>) -> Unit)

/** What can be done with the selected photos. Sits at the bottom, where the thumb already is. */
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
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp).clip(RoundedCornerShape(20.dp))
            .background(Sb.colors.raised).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        SbIconButton(Lucide.X, t("photos.clearSelection"), selection::clear)
        Text(
            assets.size.toString(), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.title,
        )
        Spacer(Modifier.weight(1f))
        val allFavorite = assets.isNotEmpty() && assets.all { it.favorite }
        SbIconButton(if (allFavorite) Lucide.StarOff else Lucide.Star, t(if (allFavorite) "photos.unfavorite" else "photos.favorite"), { run { photos.favorite(assets, !allFavorite) } })
        SbIconButton(Lucide.FolderInput, t("photos.moveToEvent"), { moving = true })
        SbIconButton(Lucide.MapPin, t("photos.setPlace"), { placing = true })
        SbIconButton(Lucide.Trash2, t("photos.toTrash"), { run { photos.trash(assets) } })
        OverflowMenu(
            extra.map { item -> MenuItem(item.label, item.icon) { run { item.run(assets) } } } + listOf(
                MenuItem(t("photos.download"), Lucide.Download) { run { photos.download(assets) } },
                MenuItem(t("app.photos.send"), Lucide.Share2) { run { photos.send(assets) } },
            ),
            t("photos.more"),
        )
    }
    if (moving) MoveSheet(assets, photos, { moving = false }, selection::clear)
    if (placing) PlaceSheet({ placing = false }, current = assets.firstNotNullOfOrNull { it.place }) { place ->
        photos.place(assets, place)
        selection.clear()
    }
}
