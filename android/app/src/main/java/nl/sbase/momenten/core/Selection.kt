package nl.sbase.momenten.core

/** Multi-select rules of the photo picker. [ids] is the grid order. */
object Selection {
    /**
     * Drag selection: everything between where the drag started and where the finger is now gets [select],
     * on top of what was selected before the drag. Items that cannot be selected are passed over.
     */
    fun drag(
        ids: List<Long>,
        before: Set<Long>,
        anchor: Int,
        current: Int,
        select: Boolean,
        selectable: (Long) -> Boolean,
    ): Set<Long> {
        if (anchor !in ids.indices || current !in ids.indices) return before
        val range = ids.subList(minOf(anchor, current), maxOf(anchor, current) + 1).filter(selectable)
        return if (select) before + range else before - range.toSet()
    }

    /** A day header selects the whole day, or clears it when everything was already selected. */
    fun day(day: List<Long>, before: Set<Long>, selectable: (Long) -> Boolean): Set<Long> {
        val usable = day.filter(selectable)
        if (usable.isEmpty()) return before
        return if (before.containsAll(usable)) before - usable.toSet() else before + usable
    }
}
