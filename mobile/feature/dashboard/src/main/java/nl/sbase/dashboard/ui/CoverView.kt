package nl.sbase.dashboard.ui

import nl.sbase.core.ui.grain
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.dashboard.CoverPhoto
import nl.sbase.dashboard.CoverStore
import nl.sbase.dashboard.R

private val Centre = BiasAlignment(0f, -0.24f)

/** The radius that Android needs for a blur of 1px in CSS, which gives the deviation instead. */
private const val BLUR = 1.732f

private fun model(photo: CoverPhoto, file: File?): Any? = when (photo) {
    CoverPhoto.Default -> R.drawable.dashboard_cover
    CoverPhoto.Own -> file
    CoverPhoto.None -> null
}

/** The photo behind the greeting, fading into the black of the page so text on it stays readable. */
@Composable
internal fun CoverView(store: CoverStore, modifier: Modifier = Modifier) {
    val cover = store.cover
    Box(modifier.clipToBounds()) {
        model(cover.photo, store.file(cover))?.let { image ->
            key(image) {
                var ready by remember { mutableStateOf(false) }
                val shown = animateFloatAsState(if (ready) 1f else 0f, tween(if (Sb.reducedMotion) 0 else 700, easing = Motion.Out), label = "cover")
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
                    AsyncImage(
                        image, null,
                        Modifier.fillMaxSize().then(if (cover.blur > 0) Modifier.graphicsLayer(scaleX = 1.12f, scaleY = 1.12f).blur((cover.blur * BLUR).dp) else Modifier),
                        alignment = Centre, contentScale = ContentScale.Crop, onSuccess = { ready = true },
                    )
                    if (cover.brightness < 100) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - cover.brightness / 100f)))
                }
            }
        }
        Box(
            Modifier.fillMaxSize()
                .background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.7f to Color.Transparent))
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.4f to Color.Black.copy(alpha = 0.35f), 0.95f to Color.Black))
                .grain(fades = true),
        )
    }
}
