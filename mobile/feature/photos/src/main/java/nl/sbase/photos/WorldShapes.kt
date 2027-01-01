package nl.sbase.photos

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** One polygon or line with the box around it, so what is off screen can be skipped. */
class MapShape(val path: Path, val bounds: Rect)

/** The world at one level of detail, good up to [maxScale]. */
class MapLevel(val maxScale: Float, val land: List<MapShape>, val borders: List<MapShape>)

/** Reads `assets/photos/world.bin`, which `tools/world.mjs` writes. */
object WorldShapes {
    @Volatile
    private var levels: List<MapLevel>? = null

    suspend fun load(context: Context): List<MapLevel> = levels ?: withContext(Dispatchers.Default) {
        val reader = Reader(context.assets.open("photos/world.bin").use { it.readBytes() })
        val land = List(reader.next()) { List(reader.next()) { reader.line() } }
        val borders = List(reader.next()) { reader.line() }
        // Steps of half a pixel at the largest scale of the level.
        listOf(3f, 14f, Float.MAX_VALUE).map { scale ->
            val step = if (scale == Float.MAX_VALUE) 0f else 1.4f / scale
            MapLevel(
                scale,
                land.mapNotNull { rings -> shape(rings.mapNotNull { simplify(it, step, closed = true) }, true) },
                borders.mapNotNull { line -> simplify(line, step, closed = false)?.let { shape(listOf(it), false) } },
            )
        }.also { levels = it }
    }

    private fun simplify(line: FloatArray, step: Float, closed: Boolean): FloatArray? {
        if (step == 0f) return line
        val kept = ArrayList<Float>(line.size / 2)
        var index = 0
        while (index < line.size) {
            val last = index == line.size - 2
            val near = kept.size >= 2 && abs(line[index] - kept[kept.size - 2]) < step && abs(line[index + 1] - kept[kept.size - 1]) < step
            if (!near || last) {
                kept += line[index]
                kept += line[index + 1]
            }
            index += 2
        }
        return kept.toFloatArray().takeIf { it.size >= if (closed) 8 else 4 }
    }

    private fun shape(lines: List<FloatArray>, closed: Boolean): MapShape? {
        if (lines.isEmpty()) return null
        val path = Path().apply { fillType = PathFillType.EvenOdd }
        var (left, top, right, bottom) = listOf(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (line in lines) {
            path.moveTo(line[0], line[1])
            for (index in line.indices step 2) {
                val (x, y) = line[index] to line[index + 1]
                if (index > 0) path.lineTo(x, y)
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
            if (closed) path.close()
        }
        return MapShape(path, Rect(left, top, right, bottom))
    }

    private class Reader(private val bytes: ByteArray) {
        private var at = 0

        fun next(): Int {
            var value = 0
            var shift = 0
            while (true) {
                val byte = bytes[at++].toInt()
                value = value or ((byte and 127) shl shift)
                if (byte >= 0) break
                shift += 7
            }
            return if (value and 1 == 1) -(value ushr 1) - 1 else value ushr 1
        }

        fun line(): FloatArray {
            val line = FloatArray(next() * 2)
            var x = 0
            var y = 0
            for (index in line.indices step 2) {
                x += next()
                y += next()
                line[index] = x / 1000f
                line[index + 1] = y / 1000f
            }
            return line
        }
    }
}
