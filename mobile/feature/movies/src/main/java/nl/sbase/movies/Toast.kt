package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb

/** What was just done, in a pill above the tabs. A new one replaces the last. */
@Stable
class Toasts {
    internal var current by mutableStateOf<Pair<Int, String>?>(null)
        private set
    private var count = 0

    /** A sheet that stays open shows the message itself, because it lies over the page. */
    internal var inSheet by mutableStateOf(false)

    fun show(text: String) {
        current = ++count to text
    }

    internal fun clear() {
        current = null
    }
}

internal val LocalToasts = staticCompositionLocalOf { Toasts() }
internal val TOAST_ROOM = 100.dp

@Composable
internal fun ToastPill(toasts: Toasts, modifier: Modifier = Modifier) {
    val (id, text) = toasts.current ?: return
    key(id) {
        Row(
            modifier.semantics { liveRegion = LiveRegionMode.Polite }.arrive(Entrance.Rise).widthIn(max = 480.dp)
                .dropShadow(CircleShape, Shadow(radius = 40.dp, color = Color.Black.copy(alpha = if (Sb.colors.isLight) 0.16f else 0.5f), offset = DpOffset(0.dp, 16.dp)))
                .background(Mov.light, CircleShape).padding(start = 14.dp, top = 12.dp, end = 20.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            // The pill is dark in the light theme, so the accent on it is a pale one there.
            val isLight = Sb.colors.isLight
            val mark = if (isLight) lerp(Color.White, Sb.colors.accent, 0.45f) else Sb.colors.accent
            Box(Modifier.size(24.dp).background(mark, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Glyphs.check, null, Modifier.size(14.dp), tint = if (isLight) Mov.light else Sb.colors.onAccent)
            }
            Text(text, style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Mov.lightInk)
        }
    }
}
