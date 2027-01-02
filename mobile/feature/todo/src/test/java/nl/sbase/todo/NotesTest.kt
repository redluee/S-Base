package nl.sbase.todo

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesTest {
    @Test fun linesWithAMarkBecomeOneList() {
        assertEquals(
            listOf(
                NoteBlock(NoteBlock.Kind.Text, listOf("Kort:")), NoteBlock(NoteBlock.Kind.Bullets, listOf("een", "twee")),
                NoteBlock(NoteBlock.Kind.Numbers, listOf("eerst", "dan")), NoteBlock(NoteBlock.Kind.Text, listOf("klaar")),
            ),
            noteBlocks("Kort:\n\n- een\n* twee\n\n1. eerst\n2) dan\n  klaar"),
        )
    }
}

class SlideTest {
    @Test fun aDraggedRowTakesTheSlotItsMiddleIsIn() {
        val middles = listOf(20f, 60f, 100f, 140f)
        assertEquals(1, slotFor(middles, 1, 90f))
        assertEquals(2, slotFor(middles, 1, 101f))
        assertEquals(0, slotFor(middles, 3, 5f))
    }

    @Test fun rowsInBetweenMakeRoom() {
        assertEquals(listOf(0, 0, -40, -40), (0..3).map { shiftFor(it, from = 1, to = 3, height = 40) })
        assertEquals(listOf(40, 40, 0, 0), (0..3).map { shiftFor(it, from = 2, to = 0, height = 40) })
    }
}
