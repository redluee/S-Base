package nl.sbase.lists

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridTest {
    private val rects = listOf(TileRect("a", 0f, 0f, 100f, 100f), TileRect("b", 110f, 0f, 100f, 150f), TileRect("c", 0f, 110f, 100f, 100f))

    @Test fun `the tile under the finger counts, but not the dragged one`() {
        assertEquals("b", targetAt(rects, "a", 150f, 50f))
        assertEquals("a", targetAt(rects, "b", 50f, 50f))
        assertNull(targetAt(rects, "a", 50f, 50f))
    }

    @Test fun `a tile close by counts across a gap`() {
        assertEquals("c", targetAt(rects, "a", 105f, 160f))
        assertNull(targetAt(rects, "a", 600f, 600f))
    }

    @Test fun `a list goes after the target when it moves forward and before it when it moves back`() {
        val ids = listOf("a", "b", "c")
        assertEquals(Onto("c", null), moveOnto(ids, "a", "c"))
        assertEquals(Onto(null, "a"), moveOnto(ids, "c", "a"))
        assertNull(moveOnto(ids, "a", "a"))
    }

    @Test fun `lists go round the columns`() {
        assertEquals(listOf(listOf(1, 3, 5), listOf(2, 4)), distribute(listOf(1, 2, 3, 4, 5), 2))
        assertEquals(listOf(2, 3, 4), listOf(411f, 700f, 1100f).map(::columnsFor))
    }
}
