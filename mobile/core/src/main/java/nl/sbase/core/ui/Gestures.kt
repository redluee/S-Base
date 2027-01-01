package nl.sbase.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What a swipe does. With [leaves] the row slides out of the list, otherwise it springs back. */
data class SwipeAction(val icon: ImageVector, val color: Color, val label: String, val leaves: Boolean = true, val run: () -> Unit)

/**
 * A row that can be swiped both ways. Passing a quarter of the width gives a tick; letting go there runs the action.
 * Screen readers get the same actions in their menu.
 */
@Composable
fun SwipeRow(
    modifier: Modifier = Modifier,
    toRight: SwipeAction? = null,
    toLeft: SwipeAction? = null,
    radius: Dp = Sb.colors.cardRadius,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val right by rememberUpdatedState(toRight)
    val left by rememberUpdatedState(toLeft)
    val calm = Sb.reducedMotion
    BoxWithConstraints(
        modifier.fillMaxWidth().semantics {
            customActions = listOfNotNull(toRight, toLeft).map { action ->
                CustomAccessibilityAction(action.label) {
                    action.run()
                    true
                }
            }
        },
    ) {
        val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val place = remember { Animatable(0f) }
        var armed by remember { mutableStateOf(false) }
        val shown = if (place.value > 0) right else if (place.value < 0) left else null
        if (shown != null) {
            val strength = (abs(place.value) / (width * THRESHOLD)).coerceIn(0f, 1f)
            val grow by animateFloatAsState(if (armed) 1.2f else 0.9f, spring(0.5f, 700f), label = "swipeIcon")
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(radius)).background(shown.color.copy(alpha = 0.15f + 0.6f * strength)),
                contentAlignment = if (place.value > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(shown.icon, null, Modifier.padding(horizontal = 24.dp).size(22.dp).graphicsLayer { scaleX = grow; scaleY = grow }, tint = Color.White)
            }
        }
        Box(
            Modifier.fillMaxWidth().offset { IntOffset(place.value.roundToInt(), 0) }.draggable(
                rememberDraggableState { delta ->
                    val next = (place.value + delta).coerceIn(if (left != null) -width else 0f, if (right != null) width else 0f)
                    val past = abs(next) > width * THRESHOLD
                    if (past != armed) {
                        armed = past
                        haptics.threshold()
                    }
                    scope.launch { place.snapTo(next) }
                },
                Orientation.Horizontal,
                enabled = toRight != null || toLeft != null,
                onDragStopped = { velocity ->
                    val at = place.value
                    val action = if (at > 0) right else left
                    if (armed && action != null) {
                        if (action.leaves && !calm) place.animateTo(if (at > 0) width else -width, tween(160))
                        action.run()
                        if (!action.leaves) place.animateTo(0f, spring(0.8f, 500f), velocity) else place.snapTo(if (calm) 0f else place.value)
                    } else {
                        place.animateTo(0f, spring(0.75f, 500f), velocity)
                    }
                    armed = false
                },
            ),
        ) { content() }
    }
}

private const val THRESHOLD = 0.25f
