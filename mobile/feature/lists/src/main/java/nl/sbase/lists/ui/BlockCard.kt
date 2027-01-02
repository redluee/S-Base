package nl.sbase.lists.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb

/** From the size and corners of [from] to those of the element itself, held at the top left. `motion/sheet-morph.ts` */
internal class MorphShape(private val from: Size, private val corner: Float, private val end: Float, private val at: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = minOf(from.width, size.width)
        val height = minOf(from.height, size.height)
        val start = minOf(corner, width / 2, height / 2)
        return Outline.Rounded(RoundRect(0f, 0f, lerp(width, size.width, at), lerp(height, size.height, at), CornerRadius(lerp(start, end, at))))
    }
}

private const val FADE_IN = 160
private const val FADE_OUT = 140
private const val CLOSE = 300
private const val CLOSE_DELAY = 40
private const val CONTENT_DELAY = 110
private const val CONTENT_IN = 240
private const val CONTENT_OUT = 120
private const val BACKDROP = 300
private const val RETURN = 180

/** Opening, closing and dragging of the card: `motion/use-block-morph.ts`. */
@Stable
internal class CardMotion(private val scope: CoroutineScope, private val calm: Boolean) {
    private val opening = Animatable(0f)
    private val leaving = Animatable(0f)
    val drag = Animatable(0f)
    var place by mutableStateOf<Rect?>(null)
    var closing by mutableStateOf(false)
    var onClosed: () -> Unit = {}
    var onLeave: () -> Unit = {}
    /** Whether the card comes out of its row and goes back to it. */
    private var morphs = false

    suspend fun open(fromRow: Boolean) {
        morphs = fromRow && !calm
        opening.animateTo(1f, tween(Motion.MORPH, easing = LinearEasing))
    }

    fun close(toRow: Boolean) {
        if (closing) return
        morphs = toRow && !calm
        closing = true
        onLeave()
        scope.launch {
            try {
                val length = if (morphs) CLOSE + CLOSE_DELAY else BACKDROP
                leaving.animateTo(1f, tween(length, easing = LinearEasing))
            } finally {
                onClosed()
            }
        }
    }

    private val opened get() = opening.value * Motion.MORPH
    private val left get() = leaving.value * if (morphs) CLOSE + CLOSE_DELAY else BACKDROP

    /** How far the card is from its row. */
    val at: Float get() = when {
        !morphs -> 1f
        closing -> 1 - Motion.Sheet.transform(((left - CLOSE_DELAY) / CLOSE).coerceIn(0f, 1f))
        else -> Motion.Sheet.transform(opening.value)
    }
    val alpha: Float get() = when {
        !morphs -> if (closing) 1 - Motion.EaseOut.transform((left / FADE_OUT).coerceAtMost(1f)) else Motion.EaseOut.transform((opened / FADE_IN).coerceAtMost(1f))
        closing -> (at / 0.3f).coerceAtMost(1f)
        else -> (at / 0.2f).coerceAtMost(1f)
    }
    val content: Float get() = when {
        !morphs -> 1f
        closing -> 1 - Motion.EaseOut.transform((left / CONTENT_OUT).coerceAtMost(1f))
        else -> Motion.EaseOut.transform(((opened - CONTENT_DELAY) / CONTENT_IN).coerceIn(0f, 1f))
    }
    /** The dark behind the card, and how blurred the list is. */
    val veil: Float get() {
        val open = Motion.Out.transform(opening.value)
        val gone = if (closing) Motion.EaseOut.transform((left / BACKDROP).coerceAtMost(1f)) else 0f
        return open * (1 - gone) * (1 - drag.value / FADES).coerceAtLeast(0.2f)
    }

    fun dragBy(delta: Float) {
        if (!closing) scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
    }

    fun settle() {
        scope.launch { drag.animateTo(0f, tween(RETURN, easing = Motion.Sheet)) }
    }

    fun release(velocity: Float, toRow: Boolean, density: Density) = with(density) {
        if (closing || drag.value == 0f) return@with
        if (drag.value >= 96.dp.toPx() || drag.value > 24.dp.toPx() && velocity >= 600.dp.toPx()) close(toRow) else settle()
    }

    private companion object {
        /** Pixels after which the backdrop is at its lightest, over the density of a common phone. */
        const val FADES = 1_050f
    }
}

/**
 * An item, floating over the blurred list. It grows out of its row ([rowPlace]) and shrinks back into it. Everything in
 * it saves itself. `shared/item-card.tsx`
 */
@Composable
internal fun BlockCard(title: String, motion: CardMotion, rowPlace: () -> Rect?, onClosed: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    val closed by rememberUpdatedState(onClosed)
    val row = remember { arrayOfNulls<Rect>(1) }
    fun fromRow(): Boolean {
        row[0] = rowPlace()
        return row[0] != null
    }
    fun close() = motion.close(fromRow())
    motion.onClosed = { closed() }
    motion.onLeave = { focus.clearFocus() }
    LaunchedEffect(motion.place != null) { if (motion.place != null) motion.open(fromRow()) }
    PredictiveBackHandler { events ->
        try {
            events.collect { motion.drag.snapTo(with(density) { 64.dp.toPx() } * it.progress) }
            close()
        } catch (error: CancellationException) {
            motion.settle()
            throw error
        }
    }
    val pulls = remember(motion) { pullToClose(motion) { motion.release(it, fromRow(), density) } }

    val veil = if (Sb.colors.isLight) Sb.colors.backdrop else Color.Black.copy(alpha = 0.5f)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = motion.veil }.background(veil)
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
            val radius = 18.dp
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.88f).dp)
                    .onGloballyPositioned { at ->
                        // Parent coordinates do not move with the animation, unlike those of the window.
                        val parent = at.parentLayoutCoordinates?.parentLayoutCoordinates
                        motion.place = parent?.localBoundingBoxOf(at, clipBounds = false) ?: at.boundsInParent()
                    }
                    .graphicsLayer {
                        val card = motion.place
                        if (card == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val at = motion.at
                        val from = row[0] ?: card
                        alpha = motion.alpha
                        translationX = (from.left - card.left) * (1 - at)
                        translationY = (from.top - card.top) * (1 - at) + motion.drag.value * at
                        clip = true
                        shape = MorphShape(from.size, 12.dp.toPx(), radius.toPx(), at)
                    }
                    .background(Sb.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
                    .semantics { paneTitle = title },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).draggable(
                        rememberDraggableState { motion.dragBy(it) }, Orientation.Vertical,
                        onDragStopped = { motion.release(it, fromRow(), density) },
                    ),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(40.dp, 4.dp).background(Sb.colors.muted.copy(alpha = 0.4f), CircleShape)) }
                Box(
                    Modifier.weight(1f, fill = false).nestedScroll(pulls).graphicsLayer {
                        alpha = motion.content
                        translationY = if (motion.closing) 0f else 4.dp.toPx() * (1 - motion.content)
                    },
                ) { content(::close) }
            }
        }
    }
}

/** Pulling down at the top of the content moves the whole card. */
private fun pullToClose(motion: CardMotion, onRelease: (Float) -> Unit) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (motion.drag.value <= 0f || available.y >= 0f) return Offset.Zero
        val used = available.y.coerceAtLeast(-motion.drag.value)
        motion.dragBy(used)
        return Offset(0f, used)
    }

    override fun onPostScroll(
        consumed: Offset, available: Offset, source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        motion.dragBy(available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (motion.drag.value <= 0f) return Velocity.Zero
        onRelease(available.y)
        return available
    }
}
