package nl.sbase.core.ui

import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlinx.coroutines.launch
import nl.sbase.core.text.t

private const val CLOSE_DISTANCE = 120f
private const val CLOSE_FRACTION = 0.25f
/** Dp per second. */
private const val FLICK = 500f
private const val FLICK_DISTANCE = 24f
/** A sheet that overshoots shows this much more of itself below the edge. */
private val BELOW = 48.dp

/** Whether letting go here closes a sheet. All in dp. See `components/motion/sheet-drag.ts`. */
internal fun closesSheet(distance: Float, velocity: Float, height: Float): Boolean {
    if (distance <= 0) return false
    if (velocity >= FLICK && distance >= FLICK_DISTANCE) return true
    return distance >= if (height > 0) minOf(CLOSE_DISTANCE, height * CLOSE_FRACTION) else CLOSE_DISTANCE
}

/** The whole window for an overlay that draws its own backdrop and plays its own motion. */
@Composable
fun FullWindow(onDismiss: () -> Unit, blur: Dp = 0.dp, content: @Composable () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val radius = with(LocalDensity.current) { blur.roundToPx() }
        val view = LocalView.current
        val isLight = Sb.colors.isLight
        SideEffect {
            window?.run {
                setWindowAnimations(0)
                WindowCompat.getInsetsController(this, view).isAppearanceLightNavigationBars = isLight
                setDimAmount(0f)
                if (radius > 0) {
                    addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    attributes = attributes.apply { blurBehindRadius = radius }
                }
            }
        }
        CompositionLocalProvider(LocalVisit provides remember { Visit() }, content = content)
    }
}

/**
 * A sheet from the bottom. Put it in the composition only while it is open. With [unsaved] a swipe or a tap outside asks
 * first. Call the `close` that the content gets to slide it away before [onClose] runs. With [origin] it grows out of the
 * element that opened it.
 */
@Composable
fun SbSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    caption: String? = null,
    unsaved: Boolean = false,
    scrolls: Boolean = true,
    origin: Origin? = null,
    side: Dp = 20.dp,
    icon: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    val fin = Sb.isFin
    val colors = Sb.colors
    val dirty by rememberUpdatedState(unsaved)
    val closed by rememberUpdatedState(onClose)
    var asking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val shown = remember { Animatable(if (origin != null && !calm) 1f else 0f) }
    val backdrop = remember { Animatable(0f) }
    val morph = remember { Animatable(if (origin != null && !calm) 0f else 1f) }
    var drag by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(0f) }
    var box by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current

    val close: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch {
                launch { backdrop.animateTo(0f, tween(if (fin) 320 else 200)) }
                shown.animateTo(0f, tween(if (calm) 0 else if (fin) 300 else 200, easing = if (fin) Motion.Exit else Motion.Sheet))
                closed()
            }
        }
    }
    val leave: () -> Unit = { if (dirty && !leaving) asking = true else close() }
    suspend fun settle(velocity: Float) {
        val dp = density.density
        if (closesSheet(drag / dp, velocity / dp, height / dp)) leave()
        if (!leaving) animate(drag, 0f, animationSpec = tween(380, easing = Motion.Sheet)) { value, _ -> drag = value }
    }
    LaunchedEffect(Unit) {
        launch { backdrop.animateTo(1f, tween(if (fin) 320 else 200)) }
        if (calm) shown.snapTo(1f)
        else if (origin != null) morph.animateTo(1f, tween(Motion.MORPH, easing = androidx.compose.animation.core.LinearEasing))
        else shown.animateTo(1f, tween(if (fin) 640 else 380, easing = if (fin) Motion.Bounce else Motion.Sheet))
    }
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -drag)
                drag += used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                drag += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }

    FullWindow(onDismiss = leave, blur = if (fin) 0.dp else 2.dp) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // `max-h-[88vh]` of a Finance sheet counts the part below the edge.
            val room = if (fin) maxHeight * 0.88f - BELOW else maxHeight * 0.85f
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = backdrop.value }
                    .background(colors.backdrop)
                    .pointerInput(Unit) { detectTapGestures { leave() } },
            )
            val radius = if (fin) 28.dp else 18.dp
            val shape = RoundedCornerShape(topStart = radius, topEnd = radius)
            Column(
                modifier
                    .imePadding()
                    .offset(y = BELOW)
                    .widthIn(max = if (fin) 560.dp else 640.dp).fillMaxWidth()
                    .heightIn(max = room + BELOW)
                    .onGloballyPositioned {
                        height = it.size.height - with(density) { BELOW.toPx() }
                        if (box == null && origin != null) box = it.boundsInWindow()
                    }
                    .graphicsLayer {
                        translationY = (1 - shown.value) * (height + 16.dp.toPx()) + drag
                        if (!fin && leaving) alpha = shown.value.coerceIn(0f, 1f)
                        val target = box
                        if (origin != null && morph.value < 1f) {
                            val at = Motion.Sheet.transform(morph.value)
                            if (target == null) alpha = 0f else {
                                translationX = lerp(origin.bounds.left - target.left, 0f, at)
                                translationY += lerp(origin.bounds.top - target.top, 0f, at)
                                this.shape = Growing(origin.bounds.size, origin.radius, radius, at)
                                clip = true
                            }
                        } else {
                            this.shape = shape
                            clip = true
                        }
                    }
                    .then(if (origin?.color == null) Modifier.background(colors.sheet) else Modifier.drawBehind {
                        drawRect(lerp(origin.color, colors.sheet, Motion.EaseOut.transform((morph.value / 0.55f).coerceAtMost(1f))))
                    })
                    .then(if (fin) Modifier else Modifier.border(1.dp, colors.cardEdge, shape))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { if (title != null) paneTitle = title }
                    .nestedScroll(nested)
                    .padding(bottom = BELOW),
            ) {
                // The parts of a sheet that grows out of something come in after its edge.
                val parts = if (origin == null || calm) Modifier else Modifier.graphicsLayer {
                    val now = morph.value * Motion.MORPH
                    val at = Motion.EaseOut.transform(((now - if (origin.color != null) 150 else 70) / 260f).coerceIn(0f, 1f))
                    alpha = at
                    translationY = 6.dp.toPx() * (1 - at)
                }
                Column(
                    parts.fillMaxWidth().draggable(
                        rememberDraggableState { delta ->
                            drag += if (drag + delta > 0) delta else delta / 4
                        },
                        Orientation.Vertical,
                        onDragStopped = { velocity -> settle(velocity) },
                    ),
                ) {
                    Box(Modifier.fillMaxWidth().padding(top = if (fin) 14.dp else 8.dp, bottom = 8.dp), Alignment.Center) {
                        Box(Modifier.size(40.dp, 4.dp).background(if (fin) colors.line else colors.text.copy(alpha = 0.2f), CircleShape))
                    }
                    if (title != null) SheetTitle(title, caption, icon, actions, side, leave)
                }
                Column(
                    parts.fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .navigationBarsPadding().padding(start = side, end = side, top = if (fin) 18.dp else 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(if (fin) 22.dp else 16.dp),
                ) { content(close) }
            }
        }
        if (asking) {
            SbDialog(
                title = t("app.discardTitle"), text = t("app.discardText"), confirm = t("app.discard"), danger = true,
                onDismiss = { asking = false },
            ) {
                asking = false
                close()
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String, caption: String?, icon: (@Composable () -> Unit)?, actions: @Composable () -> Unit, side: Dp, leave: () -> Unit) {
    val fin = Sb.isFin
    Row(
        Modifier.fillMaxWidth().padding(start = side, end = if (fin) side else side - 10.dp, top = if (fin) 8.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(if (fin) 14.dp else 8.dp),
        verticalAlignment = if (fin) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (icon != null) Box(Modifier.padding(top = 3.dp).size(28.dp), Alignment.Center) { icon() }
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = if (fin) Sb.type.sheet else Sb.type.heading.copy(fontSize = 18.sp))
            if (caption != null) Text(caption, style = Sb.type.small.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Sb.colors.muted)
        }
        actions()
        SbIconButton(Lucide.X, t("app.close"), leave, size = 44.dp, iconSize = if (fin) 16.dp else 20.dp, fill = if (fin) Sb.colors.raised else Color.Transparent)
    }
}

/** From the size and corners of the origin to those of the sheet. */
private class Growing(private val from: Size, private val corner: Dp, private val end: Dp, private val at: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val width = minOf(from.width, size.width)
        val height = minOf(from.height, size.height)
        val start = minOf(corner.toPx(), width / 2, height / 2)
        val area = Size(lerp(width, size.width, at), lerp(height, size.height, at))
        RoundedCornerShape(lerp(start, end.toPx(), at), lerp(start, end.toPx(), at), lerp(start, 0f, at), lerp(start, 0f, at))
            .createOutline(area, layoutDirection, density)
    }
}

/** A question in the middle of the screen: `components/ui/confirm-dialog.tsx`. */
@Composable
fun SbDialog(
    title: String,
    confirm: String,
    onDismiss: () -> Unit,
    text: String? = null,
    danger: Boolean = false,
    content: (@Composable () -> Unit)? = null,
    onConfirm: () -> Unit,
) {
    val colors = Sb.colors
    SbModal(onDismiss) {
        val shape = RoundedCornerShape(if (Sb.isFin) 20.dp else 14.dp)
        Column(
            Modifier.widthIn(max = 384.dp).fillMaxWidth().background(colors.sheet, shape).border(1.dp, colors.text.copy(alpha = 0.1f), shape)
                .verticalScroll(rememberScrollState()).padding(20.dp).semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val middle = TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(title, Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold).merge(middle))
            if (text != null) Text(text, style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em).merge(middle), color = colors.muted)
            content?.invoke()
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(confirm, onConfirm, Modifier.fillMaxWidth(), if (danger) ButtonKind.Destroy else ButtonKind.Primary)
                SbButton(t("app.cancel"), onDismiss, Modifier.fillMaxWidth(), ButtonKind.Outline)
            }
        }
    }
}

/** `components/ui/modal-overlay.tsx`: a dimmed, blurred page with [content] in the middle. It fades in with the page. */
@Composable
fun SbModal(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FullWindow(onDismiss, blur = 4.dp) {
        Box(modifier.fillMaxSize().enter(Entrance(200, Motion.Ease)), Alignment.Center) {
            Box(Modifier.fillMaxSize().background(if (Sb.colors.isLight) Sb.colors.backdrop else Sb.colors.background.copy(alpha = 0.8f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
            Box(Modifier.imePadding().navigationBarsPadding().padding(16.dp).pointerInput(Unit) { detectTapGestures { } }) { content() }
        }
    }
}
