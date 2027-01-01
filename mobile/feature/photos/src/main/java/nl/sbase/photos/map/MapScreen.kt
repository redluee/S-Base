package nl.sbase.photos.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPinOff
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotoTile
import nl.sbase.photos.Place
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

    SbScreen(
        t("photos.map"), maxWidth = 2000.dp,
        actions = { SbIconButton(Lucide.MapPinOff, t("photos.map.without"), { navigate("/photos/map/without") }) },
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                WorldMap(used, placeId, { ids ->
                    group = ids
                    placeId = used.filter { it.id in ids }.maxByOrNull { it.count }?.id
                }, Modifier.fillMaxSize())
                if (state.data != null && used.isEmpty()) Text(
                    t("photos.map.empty"), Modifier.align(Alignment.Center).padding(32.dp).clip(RoundedCornerShape(16.dp)).background(Sb.colors.surface).padding(16.dp), color = Sb.colors.muted,
                )
            }
            AnimatedVisibility(selected != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                // Keeps its contents while it folds away.
                var last by remember { mutableStateOf(selected) }
                LaunchedEffect(selected) { if (selected != null) last = selected }
                Column(Modifier.padding(top = 8.dp)) {
                    if (inGroup.size > 1) ChipRow { for (place in inGroup) SbChip("${place.name} · ${place.count}", place.id == placeId, { placeId = place.id }) }
                    (selected ?: last)?.let { PlaceStrip(it) }
                }
            }
            if (unmapped.isNotEmpty() && selected == null) Column(Modifier.padding(vertical = 8.dp)) {
                Text(t("photos.map.unmapped"), Modifier.padding(horizontal = 16.dp), style = Sb.type.small, color = Sb.colors.muted)
                ChipRow { for (place in unmapped) SbChip("${place.name} · ${place.count}", false, { navigate("/photos/map/${place.id}") }) }
            }
            Box(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun PlaceStrip(place: Place) {
    val navigate = LocalNavigate.current
    val query = AssetQuery(placeId = place.id)
    val assets = rememberPages(query).assets.take(12)
    var opened by remember { mutableStateOf<String?>(null) }
    Column(Modifier.padding(bottom = 10.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(place.name, style = Sb.type.title)
                if (place.country != null) Text(place.country, style = Sb.type.small, color = Sb.colors.muted)
            }
            SbButton(
                if (place.count == 1) t("photos.map.allOne") else t("photos.map.all", "count" to place.count), { navigate("/photos/map/${place.id}") }, kind = ButtonKind.Ghost, compact = true,
            )
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(assets, { it.id }) { asset ->
                PhotoTile(
                    asset, Modifier.size(92.dp).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = PhotoText.describe(asset) }.tap(shape = RoundedCornerShape(12.dp)) { opened = asset.id },
                )
            }
        }
    }
    opened?.let { QueryViewer(query, assets, it, { opened = null }) }
}
