package nl.sbase.photos

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What a drag over the grid selects: everything between where it began and the finger, on top of what was selected. */
fun dragSelection(before: Set<String>, order: List<String>, from: Int, to: Int, adding: Boolean): Set<String> {
    if (order.isEmpty()) return before
    val range = order.subList(minOf(from, to).coerceIn(order.indices), maxOf(from, to).coerceIn(order.indices) + 1)
    return if (adding) before + range else before - range.toSet()
}

/** The photos picked in a grid. They are kept whole, so an action can carry them even when their list moved on. */
@Stable
class Selection {
    var picked by mutableStateOf<Map<String, Asset>>(emptyMap())
        private set
    val isActive get() = picked.isNotEmpty()
    val assets get() = picked.values.sortedWith(newestFirst)
    operator fun contains(id: String) = id in picked

    fun toggle(asset: Asset) {
        picked = if (asset.id in picked) picked - asset.id else picked + (asset.id to asset)
    }

    fun toggleAll(assets: List<Asset>) {
        picked = if (assets.all { it.id in picked }) picked - assets.map { it.id }.toSet() else picked + assets.associateBy { it.id }
    }

    /** [assets] are the photos on screen, in order. */
    fun drag(before: Map<String, Asset>, assets: List<Asset>, from: Int, to: Int, adding: Boolean) {
        val ids = dragSelection(before.keys, assets.map { it.id }, from, to, adding)
        val known = before + assets.associateBy { it.id }
        picked = ids.mapNotNull { id -> known[id]?.let { id to it } }.toMap()
    }

    fun clear() {
        picked = emptyMap()
    }
}
