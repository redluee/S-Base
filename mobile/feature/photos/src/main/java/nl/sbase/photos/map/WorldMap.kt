package nl.sbase.photos.map

import nl.sbase.core.ui.Look
import nl.sbase.photos.tw
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.AssetImage
import nl.sbase.photos.Cluster
import nl.sbase.photos.MapLevel
import nl.sbase.photos.MapView
import nl.sbase.photos.Pin
import nl.sbase.photos.Place
import nl.sbase.photos.WorldShapes
import nl.sbase.photos.clampView
import nl.sbase.photos.clusterPins
import nl.sbase.photos.fitView
import nl.sbase.photos.project
import nl.sbase.photos.zoomMap

/** `oklch(0.13 0 0)`, which is not among the colours of the app. */
private val sea: Color get() = if (Look.isLight) Color(0xFFD2DDE5) else Color(0xFF080808)

/** The world, drawn by the app itself: no map service ever learns where the photos were taken. */
@Composable
fun WorldMap(places: List<Place>, selected: String?, onSelect: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val levels by produceState<List<MapLevel>?>(null) { value = WorldShapes.load(context) }
    val byId = remember(places) { places.associateBy { it.id } }
    val pins = remember(places) { places.filter { it.id != null && it.lat != null && it.lon != null }.map { Pin(it.id!!, project(it.lat!!, it.lon!!), it.count) } }
    var size by remember { mutableStateOf(Size.Zero) }
    var view by remember { mutableStateOf<MapView?>(null) }
    val settle = remember { Animatable(0f) }
    // Scales are per pixel, so the same zoom shows the same detail on every screen.
    val largest = with(density) { 110.dp.toPx() }

    fun home(points: List<Offset> = pins.map { it.at }) = fitView(points, size, with(density) { 64.dp.toPx() }, with(density) { 14.dp.toPx() })
    LaunchedEffect(size, pins.isNotEmpty()) { if (size != Size.Zero && (view == null || pins.isNotEmpty())) view = home() }

    fun moveTo(target: MapView) {
        val from = view ?: return
        scope.launch {
            settle.snapTo(0f)
            settle.animateTo(1f, tween(300, easing = Motion.EaseOut)) {
                // Zooming feels even when the scale grows by the same factor every moment.
                val scale = exp(ln(from.scale) + (ln(target.scale) - ln(from.scale)) * value)
                val middle = Offset(size.width / 2, size.height / 2)
                val at = from.toWorld(middle) + (target.toWorld(middle) - from.toWorld(middle)) * value
                view = clampView(MapView(scale, middle.x - at.x * scale, middle.y - at.y * scale), size, largest)
            }
        }
    }
    val move by rememberUpdatedState(::moveTo)

    Box(
        modifier.clipToBounds().background(sea).onSizeChanged { size = it.toSize() }.semantics { contentDescription = t("photos.map") }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { at -> view?.let { move(zoomMap(it, 2.5f, at, size, largest)) } }) { onSelect(emptyList()) }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    scope.launch { settle.stop() }
                    val tracker = VelocityTracker()
                    var travelled = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        travelled += pan.getDistance()
                        if (travelled < viewConfiguration.touchSlop && zoom == 1f) continue
                        val middle = event.calculateCentroid(useCurrent = false)
                        view = view?.let { now ->
                            val zoomed = if (zoom == 1f) now else zoomMap(now, zoom, middle, size, largest)
                            clampView(zoomed.copy(x = zoomed.x + pan.x, y = zoomed.y + pan.y), size, largest)
                        }
                        if (event.changes.size == 1) tracker.addPointerInputChange(event.changes.first()) else tracker.resetTracking()
                        event.changes.forEach { it.consume() }
                    }
                    val speed = tracker.calculateVelocity()
                    if (travelled > viewConfiguration.touchSlop && maxOf(kotlin.math.abs(speed.x), kotlin.math.abs(speed.y)) > 300) {
                        view?.let { move(clampView(it.copy(x = it.x + speed.x * 0.16f, y = it.y + speed.y * 0.16f), size, largest)) }
                    }
                }
            },
    ) {
        val now = view
        val shapes = levels
        val land = Sb.colors.surface
        val border = tw.white.copy(alpha = 0.15f)
        if (now != null && shapes != null) Canvas(Modifier.fillMaxSize()) {
            val level = shapes.first { now.scale <= it.maxScale }
            val corner = now.toWorld(Offset.Zero)
            val shown = Rect(corner, Size(this.size.width / now.scale, this.size.height / now.scale))
            withTransform({
                translate(now.x, now.y)
                scale(now.scale, now.scale, Offset.Zero)
            }) {
                for (shape in level.land) if (shape.bounds.overlaps(shown)) drawPath(shape.path, land)
                val line = Stroke(1.dp.toPx() / now.scale)
                for (shape in level.borders) if (shape.bounds.inflate(0.01f).overlaps(shown)) drawPath(shape.path, border, style = line)
            }
        }
        if (now != null) {
            val clusters = remember(pins, now.scale) { clusterPins(pins, now.scale, with(density) { 56.dp.toPx() }) }
            for (cluster in clusters.reversed()) key(cluster.key) {
                val at = now.toScreen(cluster.at)
                if (at.x in -100f..size.width + 100 && at.y in -100f..size.height + 100) PinMark(cluster, byId[cluster.key], selected != null && selected in cluster.ids, at) {
                    haptics.tick()
                    val inside = pins.filter { it.id in cluster.ids }
                    val spread = inside.maxOf { a -> inside.maxOf { b -> (a.at - b.at).getDistance() } }
                    onSelect(cluster.ids)
                    if (spread > 0f) moveTo(fitView(inside.map { it.at }, size, with(density) { 90.dp.toPx() }, largest * 0.8f))
                }
            }
        }
        if (shapes == null) Text(t("photos.loading"), Modifier.align(Alignment.Center), style = Sb.type.text, color = Sb.colors.muted)
        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            val middle = Offset(size.width / 2, size.height / 2)
            MapButton(Lucide.Plus, t("photos.map.zoomIn")) { view?.let { moveTo(zoomMap(it, 2f, middle, size, largest)) } }
            MapButton(Lucide.Minus, t("photos.map.zoomOut")) { view?.let { moveTo(zoomMap(it, 0.5f, middle, size, largest)) } }
        }
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(Sb.colors.surface).border(1.dp, tw.white.copy(alpha = 0.1f), shape).tap(shape = shape, scale = 1f, onTap = onTap).semantics { contentDescription = label }, Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = tw.white) }
}

@Composable
private fun PinMark(cluster: Cluster, place: Place?, selected: Boolean, at: Offset, onTap: () -> Unit) = Box(
    Modifier.offset { IntOffset((at.x - 26.dp.toPx()).roundToInt(), (at.y - 26.dp.toPx()).roundToInt()) }.size(52.dp)
        .semantics { contentDescription = t("photos.map.pin", "place" to place?.name.orEmpty(), "count" to cluster.count) }
        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onTap),
) {
    Box(Modifier.fillMaxSize().clip(CircleShape).background(Sb.colors.raised).border(2.dp, if (selected) Sb.colors.accent else tw.white, CircleShape).padding(2.dp).clip(CircleShape)) {
        place?.cover?.let { AssetImage(it, Modifier.fillMaxSize()) }
    }
    Box(
        Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset(8.dp, (-4).dp).height(20.dp).widthIn(min = 24.dp).clip(CircleShape).background(tw.white).padding(horizontal = 6.dp),
        Alignment.Center,
    ) { Text(cluster.count.toString(), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = tw.zinc950, maxLines = 1) }
}
