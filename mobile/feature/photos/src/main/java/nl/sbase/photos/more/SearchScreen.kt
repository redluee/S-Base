package nl.sbase.photos.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.PHOTO_COLORS
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.SEARCH_EXAMPLES
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionOverlay
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.timeline.TimelineSkeleton
import nl.sbase.photos.viewer.Viewer
import nl.sbase.photos.withColor

@Composable
fun SearchScreen(start: String) {
    var text by rememberSaveable { mutableStateOf(start) }
    var query by rememberSaveable { mutableStateOf(start.trim()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(text) {
        if (text.trim() == query) return@LaunchedEffect
        // Searching by what is on a photo is work for the server, so wait for a pause in the typing.
        if (text.isNotBlank()) delay(450)
        query = text.trim()
    }
    LaunchedEffect(Unit) { if (start.isBlank()) runCatching { focus.requestFocus() } }
    fun search(value: String) {
        text = value
        query = value.trim()
    }
    SbScreen(t("photos.search.title"), maxWidth = 1100.dp) { padding ->
        Column(Modifier.fillMaxSize()) {
            SearchField(text, { text = it }, t("photos.searchPlaceholder"), Modifier.padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus))
            if (query.isEmpty()) Ideas(padding, ::search) else Results(query, padding, ::search)
        }
    }
}

@Composable
private fun Colors(query: String, onSearch: (String) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = t("photos.search.colors") }) {
    for (color in PHOTO_COLORS) Box(
        Modifier.size(50.dp).semantics { contentDescription = color.key }.tap(shape = CircleShape) { onSearch(withColor(query, color.key)) }, contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(32.dp).clip(CircleShape).background(Color(color.color)).border(1.5.dp, Color.White.copy(alpha = 0.3f), CircleShape)) }
}

@Composable
private fun Ideas(padding: PaddingValues, onSearch: (String) -> Unit) {
    val people = rememberDoc(PhotoDocs.people).value.data.orEmpty().filter { it.name != null && !it.hidden }.sortedByDescending { it.count }.take(12)
    val places = rememberDoc(PhotoDocs.places).value.data.orEmpty().filter { it.count > 0 }.take(12)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(padding)) {
        SectionTitle(t("photos.search.examples"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (example in SEARCH_EXAMPLES) SbChip(example, false, { onSearch(example) }) }
        SectionTitle(t("photos.search.colors"))
        Colors("", onSearch)
        if (people.isNotEmpty()) {
            SectionTitle(t("photos.people"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (person in people) Column(Modifier.tap(shape = RoundedCornerShape(16.dp)) { onSearch(person.name!!) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    FaceAvatar(person.faceId, person.name, 60.dp)
                    Text(person.name.orEmpty(), style = Sb.type.small)
                }
            }
        }
        if (places.isNotEmpty()) {
            SectionTitle(t("photos.place"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (place in places) SbChip(place.name, false, { onSearch(place.name) }) }
        }
    }
}

@Composable
private fun Results(query: String, padding: PaddingValues, onSearch: (String) -> Unit) {
    val actions = rememberActions()
    val doc = PhotoDocs.search(query)
    val state = androidx.compose.runtime.key(query) { rememberDoc(doc).value }
    val result = state.data
    val selection = remember { Selection() }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val assets = result?.assets.orEmpty()
    Box(Modifier.fillMaxSize()) {
        PhotoGrid(assets, { opened = it.id }, selection = selection, padding = padding) {
            full("about") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    if (!result?.chips.isNullOrEmpty()) FlowRow(Modifier.semantics { contentDescription = t("photos.search.understood") }, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                        for (chip in result.chips) Pill("${t("photos.search.chip.${chip.kind}")}: ${chip.label}", color = Sb.colors.accent)
                    }
                    if (result?.semantic == false) Text(t("photos.search.noSemantic"), style = Sb.type.small, color = Sb.colors.muted)
                    if (assets.isNotEmpty()) Text(
                        if (assets.size == 1) t("photos.search.one", "query" to query) else t("photos.search.many", "count" to assets.size, "query" to query), style = Sb.type.small, color = Sb.colors.muted,
                    )
                    Colors(query, onSearch)
                }
            }
            when {
                state.isLoading -> full("loading") { TimelineSkeleton(2) }
                result == null -> full("failed") { FailureState(state.error, { actions.refresh(doc) }) }
                assets.isEmpty() -> full("none") { EmptyState(t("photos.search.none", "query" to query), icon = Lucide.SearchX) }
            }
            photos(assets)
        }
        SelectionOverlay(selection, rememberPhotoActions())
    }
    opened?.let { id -> Viewer(assets, id, { opened = null }) }
}
