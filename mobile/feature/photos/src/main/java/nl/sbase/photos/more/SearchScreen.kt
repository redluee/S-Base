package nl.sbase.photos.more

import nl.sbase.photos.tw
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.OutlinePill
import nl.sbase.photos.PHOTO_COLORS
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.Pills
import nl.sbase.photos.SEARCH_EXAMPLES
import nl.sbase.photos.SearchChip
import nl.sbase.photos.SectionHeading
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.urlPart
import nl.sbase.photos.viewer.Viewer
import nl.sbase.photos.withColor

@Composable
fun SearchScreen(start: String) {
    val query = start.trim()
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val selection = remember { Selection() }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val doc = PhotoDocs.search(query)
    val state = if (query.isEmpty()) null else key(query) { rememberDoc(doc).value }
    val result = state?.data
    val assets = result?.assets.orEmpty()
    fun search(value: String) = navigate("/photos/search?q=${urlPart(value)}")

    PhotosPage(t("photos.search.title"), null, query = query, selecting = selection.isActive) { padding, nav ->
        PhotoGrid(assets, { opened = it.id }, selection = selection, padding = padding) {
            full("nav") { nav() }
            full("about") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                    if (!result?.chips.isNullOrEmpty()) Pills(Modifier.semantics { contentDescription = t("photos.search.understood") }) { for (chip in result.chips) Understood(chip) }
                    if (query.isEmpty()) Pills(Modifier.semantics { contentDescription = t("photos.search.examples") }) { for (example in SEARCH_EXAMPLES) OutlinePill(example, { search(example) }) }
                    Colors(query, ::search)
                    when {
                        state == null -> Known(::search)
                        state.isLoading -> Text(t("photos.search.busy"), style = Sb.type.text, color = Sb.colors.muted)
                        result == null -> LoadFailed(state.error, { actions.refresh(doc) })
                        else -> {
                            if (!result.semantic) Text(t("photos.search.noSemantic"), style = Sb.type.text, color = Sb.colors.muted)
                            val found = when (assets.size) {
                                0 -> t("photos.search.none", "query" to query)
                                1 -> t("photos.search.one", "query" to query)
                                else -> t("photos.search.many", "count" to assets.size, "query" to query)
                            }
                            Text(found, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.text, color = Sb.colors.muted)
                        }
                    }
                }
            }
            photos(assets)
        }
        SelectionOverlay(selection, rememberPhotoActions())
    }
    opened?.let { id -> Viewer(assets, id, { opened = null }) }
}

@Composable
private fun Understood(chip: SearchChip) = Row(
    Modifier.heightIn(min = 36.dp).clip(CircleShape).background(Sb.colors.raised).padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Text(t("photos.search.chip.${chip.kind}"), style = Sb.type.text, color = Sb.colors.muted)
    Text(chip.label, style = Sb.type.text)
}

@Composable
private fun Colors(query: String, onSearch: (String) -> Unit) = FlowRow(
    Modifier.semantics { contentDescription = t("photos.search.colors") }, Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp),
) {
    for (color in PHOTO_COLORS) Box(
        Modifier.size(44.dp).semantics { contentDescription = color.key }.tap(shape = CircleShape, scale = 1f) { onSearch(withColor(query, color.key)) }, Alignment.Center,
    ) { Box(Modifier.size(36.dp).border(2.dp, tw.white.copy(alpha = 0.25f), CircleShape).padding(4.dp).clip(CircleShape).background(Color(color.color))) }
}

/** People and places of the user, one tap away. The web has no such list. */
@Composable
private fun Known(onSearch: (String) -> Unit) {
    val people = rememberDoc(PhotoDocs.people).value.data.orEmpty().filter { it.name != null && !it.hidden }.sortedByDescending { it.count }.take(12)
    val places = rememberDoc(PhotoDocs.places).value.data.orEmpty().filter { it.count > 0 }.take(12)
    if (people.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(t("photos.people"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (person in people) Row(Modifier.heightIn(min = 44.dp).tap(shape = CircleShape, scale = 1f) { onSearch(person.name!!) }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                FaceAvatar(person.faceId, person.name, 36.dp)
                Text(person.name.orEmpty(), style = Sb.type.text)
            }
        }
    }
    if (places.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(t("photos.place"))
        Pills { for (place in places) OutlinePill(place.name, { onSearch(place.name) }) }
    }
}
