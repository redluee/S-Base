package nl.sbase.photos.map

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPinOff
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.OutlinePill
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.Pills
import nl.sbase.photos.SectionHeading
import nl.sbase.photos.TextLink
import nl.sbase.photos.rememberPages
import nl.sbase.photos.viewer.QueryViewer

@Composable
fun MapScreen() {
    val navigate = LocalNavigate.current
    val state = rememberDoc(PhotoDocs.places).value
    val used = state.data.orEmpty().filter { it.count > 0 && it.id != null }
    val unmapped = used.filter { it.lat == null || it.lon == null }
    var group by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var placeId by rememberSaveable { mutableStateOf<String?>(null) }
    val inGroup = used.filter { it.id in group }.sortedByDescending { it.count }
    val selected = used.firstOrNull { it.id == placeId }

    val strip = selected?.let { rememberPages(AssetQuery(placeId = it.id)).assets.take(PREVIEW) }.orEmpty()
    var opened by remember { mutableStateOf<String?>(null) }

    PhotosPage(t("photos.map"), PhotosTab.Map) { padding, nav ->
        PhotoGrid(strip, { opened = it.id }, padding = padding, pinch = false) {
            full("nav") { nav() }
            full("without") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), Arrangement.End) {
                    SbButton(t("photos.map.without"), { navigate("/photos/map/without") }, kind = ButtonKind.Outline, icon = Lucide.MapPinOff)
                }
            }
            if (state.data != null && used.isEmpty()) full("empty") { Text(t("photos.map.empty"), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), style = Sb.type.text, color = Sb.colors.muted) }
            full("map") {
                val shape = RoundedCornerShape(18.dp)
                WorldMap(used, placeId, { ids ->
                    group = ids
                    placeId = used.filter { it.id in ids }.maxByOrNull { it.count }?.id
                }, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(maxOf(288.dp, LocalConfiguration.current.screenHeightDp.dp * 0.55f)).clip(shape).border(1.dp, Color.White.copy(alpha = 0.1f), shape))
            }
            if (inGroup.size > 1) full("group") {
                Pills(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).semantics { contentDescription = t("photos.map.placesHere") }) {
                    for (place in inGroup) OutlinePill("${place.name} · ${place.count}", { placeId = place.id }, place.id == placeId)
                }
            }
            if (selected != null) {
                full("place") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(selected.name, Modifier.weight(1f).semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp))
                        TextLink(if (selected.count == 1) t("photos.map.allOne") else t("photos.map.all", "count" to selected.count), { navigate("/photos/map/${selected.id}") })
                    }
                }
                photos(strip)
            }
            if (unmapped.isNotEmpty()) full("unmapped") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), Arrangement.spacedBy(8.dp)) {
                    SectionHeading(t("photos.map.unmapped"))
                    Pills { for (place in unmapped) OutlinePill("${place.name} · ${place.count}", { navigate("/photos/map/${place.id}") }) }
                }
            }
        }
    }
    opened?.let { QueryViewer(AssetQuery(placeId = placeId), strip, it, { opened = null }) }
}

private const val PREVIEW = 8
