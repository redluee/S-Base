package nl.sbase.photos

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** Ported from `map/map-view.ts`. Screen position = world position × scale + offset. */
data class MapView(val scale: Float, val x: Float, val y: Float) {
    fun toScreen(point: Offset) = Offset(point.x * scale + x, point.y * scale + y)
    fun toWorld(point: Offset) = Offset((point.x - x) / scale, (point.y - y) / scale)
}

data class Pin(val id: String, val at: Offset, val count: Int)
data class Cluster(val key: String, val at: Offset, val count: Int, val ids: List<String>)

/** Side of the square world the map is projected into. */
const val WORLD = 1000f
const val MAX_MAP_SCALE = 300f

private fun minScale(size: Size) = maxOf(size.width, size.height) / WORLD
private fun clampAxis(offset: Float, length: Float, world: Float) =
    if (world <= length) (length - world) / 2 else offset.coerceIn(length - world, 0f)

/** Keeps the world filling the screen. */
fun clampView(view: MapView, size: Size, maxScale: Float = MAX_MAP_SCALE): MapView {
    val scale = view.scale.coerceIn(minScale(size), maxOf(maxScale, minScale(size)))
    return MapView(scale, clampAxis(view.x, size.width, WORLD * scale), clampAxis(view.y, size.height, WORLD * scale))
}

fun zoomMap(view: MapView, factor: Float, at: Offset, size: Size, maxScale: Float = MAX_MAP_SCALE): MapView {
    val scale = (view.scale * factor).coerceIn(minScale(size), maxOf(maxScale, minScale(size)))
    val ratio = scale / view.scale
    return clampView(MapView(scale, at.x - (at.x - view.x) * ratio, at.y - (at.y - view.y) * ratio), size, maxScale)
}

/** Shows every point with room for its pin; [maxScale] stops a single point from filling the screen. */
fun fitView(points: List<Offset>, size: Size, padding: Float, maxScale: Float): MapView {
    if (points.isEmpty()) return clampView(MapView(0f, 0f, 0f), size)
    val (left, right) = points.minOf { it.x } to points.maxOf { it.x }
    val (top, bottom) = points.minOf { it.y } to points.maxOf { it.y }
    fun room(length: Float, span: Float) = if (span > 0) maxOf(1f, length - padding * 2) / span else maxScale
    val scale = maxOf(minScale(size), minOf(maxScale, room(size.width, right - left), room(size.height, bottom - top)))
    return clampView(MapView(scale, size.width / 2 - (left + right) / 2 * scale, size.height / 2 - (top + bottom) / 2 * scale), size, Float.MAX_VALUE)
}

/** Joins pins that would overlap at this scale; the pin with most photos gives the group its place. */
fun clusterPins(pins: List<Pin>, scale: Float, radius: Float): List<Cluster> {
    val clusters = mutableListOf<Cluster>()
    for (pin in pins.sortedWith(compareByDescending<Pin> { it.count }.thenBy { it.id })) {
        val near = clusters.indexOfFirst { (it.at - pin.at).getDistance() * scale < radius }
        if (near < 0) clusters += Cluster(pin.id, pin.at, pin.count, listOf(pin.id))
        else clusters[near] = clusters[near].let { it.copy(count = it.count + pin.count, ids = it.ids + pin.id) }
    }
    return clusters
}

fun project(lat: Double, lon: Double): Offset {
    val angle = lat.coerceIn(-85.05112878, 85.05112878) * PI / 180
    return Offset(((lon + 180) / 360 * WORLD).toFloat(), ((1 - ln(tan(angle) + 1 / cos(angle)) / PI) / 2 * WORLD).toFloat())
}

/** Latitude and longitude of a place in the world square. */
fun unproject(point: Offset): Pair<Double, Double> =
    atan(sinh(PI * (1 - 2 * point.y.toDouble() / WORLD))) * 180 / PI to point.x.toDouble() / WORLD * 360 - 180
