package nl.sbase.photos

import kotlin.math.roundToInt

/** Ported from `shared/justify.ts`. Sizes are in dp. */
const val GRID_GAP = 4f

data class Tile(val asset: Asset, val width: Float)
data class TileRow(val key: String, val height: Float, val tiles: List<Tile>)

fun ratioOf(asset: Asset): Float =
    if (asset.width <= 0 || asset.height <= 0) 4f / 3 else (asset.width.toFloat() / asset.height).coerceIn(0.5f, 3f)

fun targetRowHeight(width: Float): Float = if (width < 600) 118f else (width * 0.14f).coerceIn(130f, 180f).roundToInt().toFloat()

/** Rows that fill the width exactly, each photo in its own shape. The last row is not stretched. */
fun justify(assets: List<Asset>, width: Float, target: Float, gap: Float = GRID_GAP): List<TileRow> {
    if (width <= 0) return emptyList()
    val rows = ArrayList<TileRow>()
    var pending = ArrayList<Asset>()
    var ratios = 0f
    fun height() = (width - gap * (pending.size - 1)) / ratios
    fun push(height: Float) {
        rows += TileRow(pending.first().id, height, pending.map { Tile(it, ratioOf(it) * height) })
        pending = ArrayList()
        ratios = 0f
    }
    for (asset in assets) {
        pending += asset
        ratios += ratioOf(asset)
        if (height() <= target) push(height())
    }
    if (pending.isNotEmpty()) push(minOf(target, height()))
    return rows
}

/** How many rows [count] photos of an unknown shape are likely to take. */
fun expectedRows(count: Int, width: Float, target: Float, gap: Float = GRID_GAP): Int {
    if (count <= 0 || width <= 0) return 0
    val ratio = 7f / 6
    var inRow = 1
    while ((width - gap * (inRow - 1)) / (ratio * inRow) > target) inRow++
    return (count + inRow - 1) / inRow
}
