package nl.sbase.lists

import kotlin.math.hypot

// The wall of lists: `home/use-columns.ts` and `home/grid-reorder-helpers.ts`.

data class TileRect(val id: String, val left: Float, val top: Float, val width: Float, val height: Float)

/** Where a list goes: after one or before another. */
data class Onto(val afterId: String?, val beforeId: String?)

/** [width] in dp. */
fun columnsFor(width: Float): Int = if (width >= 1100) 4 else if (width >= 700) 3 else 2

fun <T> distribute(rows: List<T>, columns: Int): List<List<T>> = List(columns) { at -> rows.filterIndexed { index, _ -> index % columns == at } }

/** The tile under the finger, or else the closest one within [near]. */
fun targetAt(rects: List<TileRect>, draggedId: String, x: Float, y: Float, near: Float = 80f): String? {
    val others = rects.filter { it.id != draggedId }
    others.firstOrNull { x >= it.left && x <= it.left + it.width && y >= it.top && y <= it.top + it.height }?.let { return it.id }
    return others.map { it.id to hypot(x - (it.left + it.width / 2), y - (it.top + it.height / 2)) }.filter { it.second < near }.minByOrNull { it.second }?.first
}

fun moveOnto(ids: List<String>, draggedId: String, targetId: String): Onto? {
    val from = ids.indexOf(draggedId)
    val to = ids.indexOf(targetId)
    return if (from < 0 || to < 0 || from == to) null else if (from < to) Onto(targetId, null) else Onto(null, targetId)
}
