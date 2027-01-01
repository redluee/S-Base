package nl.sbase.lists

import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReducerTest {
    private val list = SList("l", Kind.CHECKLIST, name = "Lijst")
    private val start = ListsSnapshot(
        listOf(list), listOf(ListGroup("g", "l", "Groep")), listOf(ListItem("i", "l", "g", "Ding"), ListItem("j", "l", null, "Ander", position = 1.0)),
    )

    private fun ListsSnapshot.after(vararg changes: Change) = changes.fold(this) { data, change -> reduceLists(data, change)!! }

    @Test fun `a put makes a row and then changes only what it names`() {
        val made = start.after(
            ListsChanges.put(Entity.ITEMS, "n", body("listId" to "l", "title" to "Nieuw", "position" to 4.0)),
            ListsChanges.put(Entity.ITEMS, "n", body("note" to "hoi", "status" to Status.DONE)),
        ).items.first { it.id == "n" }
        assertEquals(listOf("Nieuw", "hoi", Status.DONE, 4.0), listOf(made.title, made.note, made.status, made.position))
        assertNotNull(made.doneAt)
        assertNull(start.after(ListsChanges.put(Entity.ITEMS, "i", body("groupId" to null))).items.first { it.id == "i" }.groupId)
    }

    @Test fun `removing a group frees its items and removing a list takes everything`() {
        val without = start.after(ListsChanges.remove(Entity.GROUPS, "g"))
        assertEquals(0, without.groups.size)
        assertNull(without.items.first { it.id == "i" }.groupId)
        val bundle = bundleOf(start, Entity.LISTS, "l")
        val gone = start.after(ListsChanges.remove(Entity.LISTS, "l"))
        assertEquals(ListsSnapshot(), gone)
        assertEquals(start, gone.after(ListsChanges.restore(Entity.LISTS, "l", bundle)))
    }

    @Test fun `one option is chosen at a time`() {
        val data = start.after(
            ListsChanges.put(Entity.OPTIONS, "a", body("itemId" to "i", "title" to "A", "position" to 0)),
            ListsChanges.put(Entity.OPTIONS, "b", body("itemId" to "i", "title" to "B", "position" to 1)),
            ListsChanges.put(Entity.OPTIONS, "a", body("verdict" to Verdict.CHOSEN)),
            ListsChanges.put(Entity.OPTIONS, "b", body("verdict" to Verdict.CHOSEN)),
        )
        assertEquals(listOf(Verdict.OPEN, Verdict.CHOSEN), data.items.first { it.id == "i" }.options.map { it.verdict })
    }

    @Test fun `a round is ticked, finished with a picture of the moment, and opened again`() {
        val run = start.after(
            ListsChanges.put(Entity.RUNS, "r", body("listId" to "l")), ListsChanges.check("r", "i", "", true), ListsChanges.check("r", "i", "", true),
        )
        assertEquals(listOf(ListCheck("i", "")), run.runs.single().checks)
        val done = run.after(ListsChanges.put(Entity.RUNS, "r", body("finished" to true)))
        assertEquals(Progress(1, 2), scoreOf(done.runs.single().snapshot))
        val again = done.after(ListsChanges.put(Entity.RUNS, "r", body("finished" to false))).runs.single()
        assertNull(again.finishedAt)
        assertNull(again.snapshot)
    }
}
