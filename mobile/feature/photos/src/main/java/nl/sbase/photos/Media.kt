package nl.sbase.photos

import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.Look
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Play
import nl.sbase.core.ui.icons.Star
import com.composables.icons.lucide.User
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.hex
import nl.sbase.core.ui.tap

/** The twins the worker makes: `thumb` is 512 pixels, `screen` and `video` fill a screen, `original` is what was uploaded. */
fun assetUrl(id: String, variant: String) = "/api/photos/assets/$id/file/$variant"
fun faceUrl(faceId: String) = "/api/photos/faces/$faceId/image"

/** The colour of the photo itself while it loads. */
@Composable
fun tintOf(asset: Asset?): Color = hex(asset?.tint, Sb.colors.raised)

@Composable
fun AssetImage(asset: Asset, modifier: Modifier = Modifier, variant: String = "thumb", description: String? = null) {
    // The icons of a photo that cannot be shown are white.
    val fill = if (asset.isReady) tintOf(asset) else hex(asset.tint, SignalDark.raised)
    Box(modifier.background(fill), contentAlignment = Alignment.Center) {
        when {
            asset.isReady -> SbImage(assetUrl(asset.id, variant), description, Modifier.fillMaxSize())
            asset.status == "failed" -> Icon(Lucide.CircleAlert, t("photos.processingFailed"), Modifier.size(24.dp), tint = Color.White.copy(alpha = 0.8f))
            else -> Box(Modifier.semantics { contentDescription = t("photos.processing") }) { Spinner(24.dp, Color.White.copy(alpha = 0.8f)) }
        }
    }
}

@Composable
private fun Badge(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Row(
    modifier.padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
) { content() }

/** `shared/grid-tile.tsx`. [selected] is null when nothing is being selected. */
@Composable
fun PhotoTile(asset: Asset, modifier: Modifier = Modifier, selected: Boolean? = null, badge: String? = null, radius: Dp = 4.dp) {
    val chosen = animateFloatAsState(if (selected == true) 1f else 0f, if (Sb.reducedMotion) snap() else tween(150, easing = Motion.InOut), label = "tile")
    Box(modifier.clip(RoundedCornerShape(radius)).background(tintOf(asset))) {
        AssetImage(
            asset,
            Modifier.fillMaxSize().graphicsLayer {
                val scale = 1f - 0.1f * chosen.value
                scaleX = scale
                scaleY = scale
                if (selected == true) {
                    shape = RoundedCornerShape(10.dp)
                    clip = true
                }
            },
        )
        val note = badge ?: asset.guestName?.let { t("photos.fromGuest", "name" to it) }
        when {
            asset.isVideo -> Badge(Modifier.align(Alignment.BottomStart)) {
                Icon(Lucide.Play.filled, null, Modifier.size(12.dp), tint = Color.White)
                asset.durationMs?.let { Text(PhotoText.duration(it), style = Sb.type.small, color = Color.White) }
            }
            asset.hasLive -> Badge(Modifier.align(Alignment.BottomStart)) { Text(t("photos.live"), style = Sb.type.small, color = Color.White) }
            note != null -> Badge(Modifier.align(Alignment.BottomStart)) { Text(note, style = Sb.type.small, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (selected != null) SelectionMark(selected, Modifier.align(Alignment.TopStart).padding(10.dp))
    }
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier) = Box(
    modifier.size(24.dp).clip(CircleShape).background(if (selected) Sb.colors.accent else Color.Black.copy(alpha = 0.3f)).border(2.dp, if (selected) Sb.colors.accent else Color.White, CircleShape),
    contentAlignment = Alignment.Center,
) { if (selected) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.onAccent) }

/** The star in the corner of a photo. Its shadow keeps it readable on white. */
@Composable
fun FavoriteStar(asset: Asset, modifier: Modifier = Modifier, onTap: () -> Unit) = Box(
    modifier.size(44.dp).tap(scale = 1f, onTap = onTap).semantics { contentDescription = t(if (asset.favorite) "photos.unfavorite" else "photos.favorite") }, Alignment.Center,
) {
    val star = if (asset.favorite) Lucide.Star.filled else Lucide.Star
    // On a photo, so the accent of the dark theme.
    val accent = Look.accent("photos", false)
    Icon(star, null, Modifier.size(20.dp).offset(y = 1.dp).blur(2.dp), tint = Color.Black.copy(alpha = 0.75f))
    Icon(star, null, Modifier.size(20.dp), tint = if (asset.favorite) accent else Color.White)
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
val photoShade = Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))
val heroShade = Brush.verticalGradient(0.33f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))
