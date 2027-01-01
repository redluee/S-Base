package nl.sbase.dashboard

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

// Port of `backend/src/shared/dashboard.ts` and `frontend/src/app/dashboard/tile-layout.ts`.

@Immutable
@Serializable
data class DashboardLayout(
    val order: List<String> = emptyList(),
    val sizes: Map<String, String> = emptyMap(),
    val collapsed: List<String> = emptyList(),
    val chartOnly: List<String> = emptyList(),
)

/** [Compact] is a contracted tile: only its header, in the rows below the open tiles. */
enum class TileSize(val key: String) { Compact("compact"), Small("small"), Wide("wide"), Large("large") }

@Immutable
data class PlacedTile(
    val id: String,
    val size: TileSize,
    /** Sizes the user can step to from here, if any. */
    val smaller: TileSize? = null,
    val larger: TileSize? = null,
    /** Extra span on the four-column grid, given to the last tiles so the grid ends in a straight line. */
    val fourColumns: Int? = null,
    val fourRows: Int? = null,
) {
    val isCompact get() = size == TileSize.Compact

    fun columns(grid: Int) = (if (grid == 4) fourColumns else null) ?: if (size == TileSize.Small || isCompact) 1 else 2
    fun rows(grid: Int) = (if (grid == 4) fourRows else null) ?: if (size == TileSize.Large) 2 else 1
}

/** How much a money tile shows: everything, its chart without any figure, or only its header. */
enum class Visibility(val key: String) { All("all"), Chart("chart"), None("none") }

/** Modules whose tile gains most from extra width, best first. */
private val WIDE_FIRST = listOf(
    "finance", "movies", "photos", "workout", "lists", "cashflow", "minecraft", "pulse", "minor", "recipes", "resume", "todo", "lyric_quotes", "you",
)

/**
 * How many pairs of small tiles go with [rest] tiles next to the hero. A wide tile and a pair of small tiles are both two
 * columns, so an even number of those slots always closes every four-column row.
 */
private fun smallPairs(rest: Int): Int {
    val minimumWide = if (rest >= 6) 2 else if (rest > 0) 1 else 0
    return (rest / 2 downTo 0).firstOrNull { (rest - it) % 2 == 0 && rest - it * 2 >= minimumWide } ?: 0
}

/** Default size per module, for the modules a user may open in their default order. */
internal fun defaultSizes(ids: List<String>): Map<String, TileSize> {
    if (ids.size <= 2) return ids.associateWith { TileSize.Large }
    val rest = ids.drop(1)
    val wide = rest.sortedBy { WIDE_FIRST.indexOf(it) }.take(rest.size - smallPairs(rest.size) * 2).toSet()
    return mapOf(ids[0] to TileSize.Large) + rest.associateWith { if (it in wide) TileSize.Wide else TileSize.Small }
}

private class Stack {
    val blocks = mutableListOf<List<Int>>()
    var height = 0
}

/**
 * Orders and sizes the tiles as the user left them, without holes on two and on four columns. Small tiles are paired, so
 * every block is two columns wide: two columns have one stack, four have two. What sticks out at the end is evened out by
 * growing a tile.
 */
fun arrangeTiles(ids: List<String>, layout: DashboardLayout): List<PlacedTile> {
    val saved = layout.order.filter { it in ids }.distinct()
    val order = saved + ids.filter { it !in saved }
    val defaults = defaultSizes(ids)
    fun chosen(id: String) = TileSize.entries.firstOrNull { it.key == layout.sizes[id] && it != TileSize.Compact } ?: defaults.getValue(id)

    val waiting = order.filter { it !in layout.collapsed }.toMutableList()
    val tiles = mutableListOf<PlacedTile>()
    val stacks = listOf(Stack(), Stack())
    while (waiting.isNotEmpty()) {
        val id = waiting.removeAt(0)
        val size = chosen(id)
        val partner = if (size == TileSize.Small) waiting.firstOrNull { chosen(it) == TileSize.Small } else null
        val from = tiles.size
        if (partner != null) {
            waiting.remove(partner)
            tiles += openTile(id, size, size)
            tiles += openTile(partner, size, size)
        } else tiles += openTile(id, size, if (size == TileSize.Small) TileSize.Wide else size)
        val stack = if (stacks[1].height < stacks[0].height) stacks[1] else stacks[0]
        stack.blocks += (from until tiles.size).toList()
        stack.height += if (size == TileSize.Large) 2 else 1
    }

    val (short, tall) = if (stacks[0].height <= stacks[1].height) stacks[0] to stacks[1] else stacks[1] to stacks[0]
    val gap = tall.height - short.height
    val last = tall.blocks.lastOrNull()
    if (gap > 0 && last != null) {
        if ((if (tiles[last[0]].size == TileSize.Large) 2 else 1) == gap) {
            for (at in last) tiles[at] = tiles[at].copy(fourColumns = if (last.size == 1) 4 else 2)
        } else for (at in short.blocks.last()) {
            tiles[at] = tiles[at].copy(fourRows = if (tiles[at].size == TileSize.Large) 3 else 2)
        }
    }
    return tiles + order.filter { it in layout.collapsed }.map { PlacedTile(it, TileSize.Compact, larger = chosen(it)) }
}

/** A single small tile is shown wide to fill its row, so growing it starts from what is on screen. */
private fun openTile(id: String, chosen: TileSize, size: TileSize) =
    PlacedTile(id, size, TileSize.entries.getOrNull(chosen.ordinal - 1), TileSize.entries.getOrNull(size.ordinal + 1))

/** A place on the grid, in columns and rows. Contracted tiles count their own rows, below the open ones. */
@Immutable
data class Cell(val column: Int, val row: Int, val columns: Int, val rows: Int)

/** Gives every open tile the first place where it fits, as the dense flow of a CSS grid does. */
fun placeTiles(tiles: List<PlacedTile>, grid: Int): Map<String, Cell> {
    val taken = HashSet<Int>()
    val cells = LinkedHashMap<String, Cell>()
    for (tile in tiles.filter { !it.isCompact }) {
        val columns = tile.columns(grid)
        val rows = tile.rows(grid)
        var at = 0
        while (at % grid + columns > grid || (0 until columns * rows).any { at + it / columns * grid + it % columns in taken }) at++
        for (cell in 0 until columns * rows) taken += at + cell / columns * grid + cell % columns
        cells[tile.id] = Cell(at % grid, at / grid, columns, rows)
    }
    tiles.filter { it.isCompact }.forEachIndexed { index, tile -> cells[tile.id] = Cell(index % grid, index / grid, 1, 1) }
    return cells
}

fun DashboardLayout.resize(id: String, size: TileSize): DashboardLayout {
    val others = collapsed - id
    return if (size == TileSize.Compact) copy(collapsed = others + id) else copy(collapsed = others, sizes = sizes + (id to size.key))
}

/** Opens a contracted tile at the size it had. */
fun DashboardLayout.reopen(id: String) = copy(collapsed = collapsed - id)

/** Moves a tile to the place of another one in the shown order. */
fun DashboardLayout.move(tiles: List<PlacedTile>, id: String, target: String): DashboardLayout {
    val shown = tiles.map { it.id }.toMutableList()
    val to = shown.indexOf(target)
    if (to < 0 || !shown.remove(id)) return this
    shown.add(to, id)
    return copy(order = shown + order.filter { it !in shown })
}

/** The tile that a step swaps with; open and contracted tiles each keep to their own part of the grid. */
fun neighbour(tiles: List<PlacedTile>, id: String, step: Int): String? {
    val at = tiles.indexOfFirst { it.id == id }
    return tiles.getOrNull(at + step)?.takeIf { it.isCompact == tiles[at].isCompact }?.id
}

fun DashboardLayout.visibilityOf(id: String) =
    if (id in collapsed) Visibility.None else if (id in chartOnly) Visibility.Chart else Visibility.All

fun DashboardLayout.show(id: String, visibility: Visibility): DashboardLayout {
    if (visibility == Visibility.None) return resize(id, TileSize.Compact)
    val others = chartOnly - id
    return reopen(id).copy(chartOnly = if (visibility == Visibility.Chart) others + id else others)
}

/** Back to the default order and sizes. What the money tiles show stays, so no amount turns up unasked. */
fun DashboardLayout.reset() = DashboardLayout(collapsed = collapsed.filter { it == "finance" || it == "cashflow" }, chartOnly = chartOnly)
