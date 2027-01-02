package nl.sbase.core.ui

import nl.sbase.core.app.Modules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as `frontend/src/components/motion/sheet-drag.test.ts`. */
class SheetTest {
    @Test fun `a long drag closes`() {
        assertTrue(closesSheet(120f, 0f, 800f))
        assertFalse(closesSheet(119f, 0f, 800f))
    }

    @Test fun `a small sheet needs a quarter of its height`() {
        assertTrue(closesSheet(50f, 0f, 200f))
        assertFalse(closesSheet(49f, 0f, 200f))
    }

    @Test fun `a flick closes, but not a twitch`() {
        assertTrue(closesSheet(30f, 800f, 800f))
        assertFalse(closesSheet(10f, 800f, 800f))
    }

    @Test fun `a drag upwards never closes`() = assertFalse(closesSheet(-200f, 2_000f, 800f))

    @Test fun `a route tells its module`() {
        assertEquals("workout", Modules.forPath("/workouts/t/{id}")?.id)
        assertEquals("minecraft", Modules.forPath("/games/minecraft?tab=1")?.id)
        assertNull(Modules.forPath("/dashboard"))
        assertNull(Modules.forPath("/todos"))
    }
}
