package nl.sbase.movies

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ellipsis
import java.util.concurrent.atomic.AtomicInteger
import kotlin.Unit
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics

private val counter = AtomicInteger()

/** One visit to a screen. What is there when it opens comes in one after the other; what is scrolled to later just is there. */
@Stable
internal class Visit {
    val id = counter.incrementAndGet()
    var isFresh = true
    var hasCounted = false
}

@Composable
internal fun rememberVisit(vararg keys: Any?): Visit {
    val visit = remember(*keys) { Visit() }
    LaunchedEffect(visit) {
        delay(120)
        visit.isFresh = false
    }
    return visit
}

/** `animate-mov-row`, [step] ms after the one before, up to 10 rows. */
@Composable
internal fun Modifier.staggered(visit: Visit, index: Int, step: Int = 50, entrance: Entrance = Entrance.Row): Modifier {
    val plays = remember(visit) { visit.isFresh }
    return if (!plays) this else key(visit.id) { enter(entrance, index.coerceAtMost(10) * step) }
}

/** Plays [entrance] every time this comes into the composition, also when it was open before. */
@Composable
internal fun Modifier.arrive(entrance: Entrance, again: Any? = Unit, delay: Int = 0): Modifier {
    val id = remember(again) { counter.incrementAndGet() }
    return key(id) { enter(entrance, delay) }
}

/** `segmented.tsx`. Green for a filter of the whole page, quiet for the order of a list. */
@Composable
internal fun <T> Segments(
    options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, accent: Boolean = true, name: (T) -> String? = { null },
) {
    val haptics = rememberHaptics()
    val chosen = options.indexOfFirst { it.first == selected }
    val place by animateFloatAsState(
        chosen.coerceAtLeast(0).toFloat(),
        if (Sb.reducedMotion) snap() else tween(560, easing = Motion.Slide), label = "segment",
    )
    BoxWithConstraints(modifier.fillMaxWidth().height(52.dp).background(Sb.colors.surface, CircleShape).padding(4.dp)) {
        val width = maxWidth / options.size
        if (chosen >= 0) Box(
            Modifier.width(width).fillMaxHeight().graphicsLayer { translationX = size.width * place }
                .background(if (accent) Sb.colors.accent else Sb.colors.raised, CircleShape),
        )
        Row {
            for ((value, text) in options) {
                val isOn = value == selected
                val ink by animateColorAsState(
                    when {
                        isOn && accent -> Sb.colors.onAccent
                        isOn -> FinColors.strong
                        accent -> FinColors.seg
                        else -> Sb.colors.subtle
                    },
                    tween(300, easing = Motion.Ease), label = "segmentInk",
                )
                val source = remember { MutableInteractionSource() }
                val full = name(value)
                Box(
                    Modifier.width(width).fillMaxHeight().then(if (accent) Modifier.pressable(source) else Modifier).clip(CircleShape)
                        .clickable(source, null, role = Role.Tab) {
                            if (!isOn) haptics.tick()
                            onSelect(value)
                        }
                        .semantics {
                            this.selected = isOn
                            if (full != null) contentDescription = full
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text, Modifier.padding(horizontal = 6.dp), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal data class Swipe(val label: String, val color: Color, val ink: Color, val run: () -> Unit)

/** `swipe-row.tsx`: the word behind the row turns solid past the threshold; the row always springs back. */
@Composable
internal fun SwipeFilm(modifier: Modifier = Modifier, toRight: Swipe? = null, toLeft: Swipe? = null, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val right by rememberUpdatedState(toRight)
    val left by rememberUpdatedState(toLeft)
    val calm = Sb.reducedMotion
    val place = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current.density
    val reach = maxOf(88f * density, width * 0.3f)
    val side = if (place.value > 0) toRight else if (place.value < 0) toLeft else null
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).onSizeChanged { width = it.width.coerceAtLeast(1) }.semantics {
            customActions = listOfNotNull(toRight, toLeft).map { action ->
                CustomAccessibilityAction(action.label) {
                    action.run()
                    true
                }
            }
        },
    ) {
        if (side != null) {
            val fill by animateColorAsState(side.color.copy(alpha = if (armed) 1f else 0.25f), tween(150, easing = Motion.InOut), label = "swipeFill")
            val ink by animateColorAsState(if (armed) side.ink else side.color, tween(150, easing = Motion.InOut), label = "swipeInk")
            Box(Modifier.matchParentSize().background(fill).padding(horizontal = 24.dp), if (place.value > 0) Alignment.CenterStart else Alignment.CenterEnd) {
                Text(side.label, Modifier.clearAndSetSemantics { }, style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = ink)
            }
        }
        Box(
            Modifier.graphicsLayer { translationX = place.value }.draggable(
                rememberDraggableState { delta ->
                    drag += delta
                    val next = swiped(drag, reach * 1.4f, left != null, right != null)
                    val past = abs(next) >= reach
                    if (past != armed) {
                        armed = past
                        haptics.threshold()
                    }
                    scope.launch { place.snapTo(next) }
                },
                Orientation.Horizontal,
                enabled = toRight != null || toLeft != null,
                onDragStarted = { drag = 0f },
                onDragStopped = { velocity ->
                    val at = place.value
                    val flicked = abs(velocity) >= 600 * density && abs(at) >= 40 * density && velocity * at > 0
                    val action = if (armed || flicked) (if (at > 0) right else left) else null
                    armed = false
                    action?.run?.invoke()
                    if (calm) place.snapTo(0f) else place.animateTo(0f, tween(520, easing = Motion.Bounce))
                },
            ),
        ) { content() }
    }
}

/** `clampOffset`: only the sides that do something move, with resistance past [most]. */
internal fun swiped(drag: Float, most: Float, left: Boolean, right: Boolean): Float {
    if ((drag < 0 && !left) || (drag > 0 && !right)) return 0f
    val size = abs(drag)
    return (if (size <= most) size else most + (size - most) * 0.25f) * if (drag < 0) -1 else 1
}

/** Rows make room for each other; a new one just is there, as on the web. */
@Composable
internal fun Modifier.moves(scope: LazyItemScope): Modifier {
    val calm = Sb.reducedMotion
    return with(scope) { animateItem(null, if (calm) null else tween(260, easing = Motion.EaseOut), null) }
}

/** Lets something run to the edges of the phone, past the [side] padding of the list. */
internal fun Modifier.bleed(side: Dp) = layout { measurable, limits ->
    val more = (side * 2).roundToPx()
    val placed = measurable.measure(limits.copy(minWidth = limits.minWidth + more, maxWidth = limits.maxWidth + more))
    layout(placed.width - more, placed.height) { placed.place(-side.roundToPx(), 0) }
}
