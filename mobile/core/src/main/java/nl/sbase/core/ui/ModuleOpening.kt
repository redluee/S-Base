package nl.sbase.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nl.sbase.core.app.AppModule

/** Opening a module from a tile: its badge and name on a panel that grows out of the tile. See `module-transition-provider.tsx`. */
class ModuleOpening {
    internal data class Entry(val module: AppModule, val from: Rect, val number: Int)

    internal var entry by mutableStateOf<Entry?>(null)
    private var count = 0

    /** Call it right before going to the module. [from] is the place of the tile in the window. */
    fun begin(module: AppModule, from: Rect) {
        if (!module.external) entry = Entry(module, from, ++count)
    }
}

val LocalModuleOpening = staticCompositionLocalOf { ModuleOpening() }

private const val GROW = 240
private const val NAME_DELAY = 60
private const val NAME = 180

@Composable
fun ModuleOpeningHost(opening: ModuleOpening) {
    val entry = opening.entry ?: return
    val calm = Sb.reducedMotion
    key(entry.number) {
        val time = remember { Animatable(0f) }
        val cover = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            time.animateTo(GROW.toFloat(), tween(if (calm) 100 else GROW, easing = LinearEasing))
            cover.animateTo(0f, tween(120, easing = Motion.Out))
            if (opening.entry === entry) opening.entry = null
        }
        Box(Modifier.fillMaxSize().clearAndSetSemantics { }.graphicsLayer { alpha = cover.value }, contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val at = Motion.Expo.transform(time.value / GROW)
                    if (calm) {
                        alpha = at
                        return@graphicsLayer
                    }
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = entry.from.left * (1 - at)
                    translationY = entry.from.top * (1 - at)
                    scaleX = entry.from.width / size.width * (1 - at) + at
                    scaleY = entry.from.height / size.height * (1 - at) + at
                }.background(Tw.zinc950),
            )
            Column(
                Modifier.widthIn(max = 340.dp).graphicsLayer {
                    val at = Motion.Expo.transform(((time.value - NAME_DELAY) / NAME).coerceIn(0f, 1f))
                    alpha = at
                    if (calm) return@graphicsLayer
                    translationY = 8.dp.toPx() * (1 - at)
                    scaleX = 0.97f + 0.03f * at
                    scaleY = scaleX
                },
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ModuleBadge(entry.module, size = 80.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(entry.module.title, style = Sb.type.heading.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
                    Text(entry.module.subtitle, style = Sb.type.text.copy(textAlign = TextAlign.Center), color = Tw.zinc400)
                }
            }
        }
    }
}
