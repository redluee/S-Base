package nl.sbase.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.enter

/** Under the right end of its button, or the left one with [atStart], or above it when there is no room, and never closer than [edge] to the side. */
internal class Under(private val gap: Int, private val edge: Int, private val atStart: Boolean) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (if (atStart) anchorBounds.left else anchorBounds.right - popupContentSize.width).coerceIn(edge, maxOf(edge, windowSize.width - popupContentSize.width - edge))
        val under = anchorBounds.bottom + gap
        val above = anchorBounds.top - gap - popupContentSize.height
        val y = if (under + popupContentSize.height <= windowSize.height - edge || above < edge) under else above
        return IntOffset(x, y)
    }
}

/** What opens under a round button of the header or on a tile. Put it in a box with the button. */
@Composable
internal fun Popover(
    name: String,
    width: Dp,
    onClose: () -> Unit,
    entrance: Entrance = Entrance.Zoom,
    fill: Color = Sb.colors.surface,
    edge: Color = Sb.colors.line,
    radius: Dp = 18.dp,
    atStart: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val place = remember(density) { with(density) { Under(8.dp.roundToPx(), 16.dp.roundToPx(), atStart) } }
    Popup(place, onClose, PopupProperties(focusable = true)) {
        val shape = RoundedCornerShape(radius)
        Box(Modifier.enter(entrance)) {
            Column(
                Modifier.width(width).clip(shape).background(fill).border(1.dp, edge, shape).verticalScroll(rememberScrollState()).semantics { paneTitle = name },
                content = content,
            )
        }
    }
}
