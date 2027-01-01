package nl.sbase.photos

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.User
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.hex

/** The twins the worker makes: `thumb` is 512 pixels, `screen` and `video` fill a screen, `original` is what was uploaded. */
fun assetUrl(id: String, variant: String) = "/api/photos/assets/$id/file/$variant"
fun faceUrl(faceId: String) = "/api/photos/faces/$faceId/image"

/** The colour of the photo itself while it loads. */
@Composable
fun tintOf(asset: Asset?): Color = hex(asset?.tint, Sb.colors.raised)

@Composable
fun AssetImage(asset: Asset, modifier: Modifier = Modifier, variant: String = "thumb", description: String? = null) {
    Box(modifier.background(tintOf(asset)), contentAlignment = Alignment.Center) {
        when {
            asset.isReady -> SbImage(assetUrl(asset.id, variant), description, Modifier.fillMaxSize())
            asset.status == "failed" -> Icon(Lucide.CircleAlert, t("photos.processingFailed"), Modifier.size(22.dp), tint = Color.White.copy(alpha = 0.8f))
            else -> CircularProgressIndicator(
                Modifier.size(20.dp).semantics { contentDescription = t("photos.processing") }, color = Color.White.copy(alpha = 0.7f), strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
fun Badge(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Row(
    modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
) { content() }

/** One photo in a grid with what is worth knowing about it. [selected] is null when nothing is being selected. */
@Composable
fun PhotoTile(asset: Asset, modifier: Modifier = Modifier, selected: Boolean? = null, compact: Boolean = false, badge: String? = null) {
    val inset by animateDpAsState(if (selected == true) 10.dp else 0.dp, label = "tileInset")
    val corner by animateDpAsState(if (selected == true) 12.dp else 3.dp, label = "tileCorner")
    Box(modifier.background(if (selected == true) Sb.colors.accent.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(3.dp))) {
        Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(corner))) {
            AssetImage(asset, Modifier.fillMaxSize())
            if (!compact) {
                if (asset.isVideo) Badge(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
                    Icon(Lucide.Play, null, Modifier.size(9.dp), tint = Color.White)
                    asset.durationMs?.let { Text(PhotoText.duration(it), style = Sb.type.tiny, color = Color.White) }
                } else if (asset.hasLive) Badge(Modifier.align(Alignment.TopEnd).padding(5.dp)) { Text(t("photos.live"), style = Sb.type.tiny, color = Color.White) }
                val note = badge ?: asset.guestName?.let { t("photos.fromGuest", "name" to it) }
                if (note != null) Badge(Modifier.align(Alignment.BottomStart).padding(5.dp)) {
                    Text(note, style = Sb.type.tiny, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (asset.favorite) Icon(Lucide.Star, null, Modifier.align(Alignment.BottomEnd).padding(5.dp).size(if (compact) 10.dp else 14.dp), tint = Color.White)
        }
        if (selected != null) SelectionMark(selected, Modifier.align(Alignment.TopStart).padding(5.dp))
    }
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier) {
    val size by animateFloatAsState(if (selected) 1f else 0.85f, label = "mark")
    Box(
        modifier.size(22.dp).scale(size).clip(CircleShape).background(if (selected) Sb.colors.accent else Color.Black.copy(alpha = 0.35f))
            .border(1.5.dp, if (selected) Sb.colors.accent else Color.White.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = Sb.colors.onAccent) }
}

@Composable
fun FaceAvatar(faceId: String?, name: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Sb.colors.raised), contentAlignment = Alignment.Center) {
        val initial = name?.trim()?.firstOrNull()?.uppercase()
        if (initial != null) Text(initial, style = Sb.type.title, color = Sb.colors.muted) else Icon(Lucide.User, null, Modifier.size(size / 2.4f), tint = Sb.colors.muted)
        if (faceId != null) SbImage(faceUrl(faceId), name, Modifier.fillMaxSize())
    }
}

/** Dark at the bottom, so white words stay readable on any photo. */
val photoShade = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.78f))
