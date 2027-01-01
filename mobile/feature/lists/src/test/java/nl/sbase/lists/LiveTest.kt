package nl.sbase.lists

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.sbase.core.app.Core
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Notices
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Sends every kind of change to a real server and compares what the app showed with what the server made of it. */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    private lateinit var core: Core
    private lateinit var act: ListsActions
    private val made = mutableListOf<String>()

    /** Times differ by the moment a change arrives, and addresses of files that were still on the phone by nature. */
    private fun ListsSnapshot.mine() = ListsSnapshot(
        lists.filter { it.id in made }.sortedBy { it.id }, groups.filter { it.listId in made }.sortedBy { it.id },
        items.filter { it.listId in made }.sortedBy { it.id }
            .map { item -> item.copy(createdAt = "", doneAt = item.doneAt?.let { "x" }, imageUrl = item.imageUrl?.let { "x" }, options = item.options.sortedBy { it.id }.map { it.copy(imageUrl = it.imageUrl?.let { "x" }) }) },
        runs.filter { it.listId in made }.sortedBy { it.id }
            .map { run -> run.copy(startedAt = "", finishedAt = run.finishedAt?.let { "x" }, checks = run.checks.sortedBy { it.itemId + it.day }) },
    )

    private suspend fun now() = core.store.peek(ListsDocs.snapshot)!!
    private suspend fun settle() = repeat(20) { delay(10) }
    private suspend fun list(name: String) = now().lists.last { it.name == name }

    private suspend fun sync(step: String) {
        settle()
        val shown = now().mine()
        withTimeout(60_000) { Outbox(core.api, core.store).flush() }
        val left = core.store.pending.first()
        assertTrue("$step: ${left.map { it.change.kind + " " + it.row.error }}", left.isEmpty())
        core.store.refresh(ListsDocs.snapshot)
        assertEquals(step, shown, now().mine())
    }

    private fun create(name: String, kind: String, style: String? = null): String {
        val id = ListsChanges.newId()
        made += id
        act.createList(id, name, kind, style, "teal", "gift")
        return id
    }

    @Test fun `every change`() = runBlocking {
        core = liveCore()
        act = ListsActions(core, Notices())
        core.store.refresh(ListsDocs.snapshot)
        val before = now()
        try {
            val wishes = create("Test wensen", Kind.WISHLIST)
            act.createGroup(wishes, "Ene")
            act.createGroup(wishes, "Andere")
            settle()
            val (one, two) = now().groups.filter { it.listId == wishes }.sortedBy { it.position }
            act.createItems(wishes, parseLines(list("Test wensen"), listOf("Lamp €10", "Tent 30,- - 80,-", "Boek")), one.id)
            act.patch(Entity.GROUPS, two.id, "name" to "Derde")
            act.move(Entity.GROUPS, two.id, null, one.id)
            sync("wishes")
            val items = now().items.filter { it.listId == wishes }.sortedBy { it.position }
            val lamp = items[0].id
            act.moveItem(items[2].id, null, sectioned = false, null, lamp)
            act.setGroup(lamp, two.id)
            act.setGroup(items[1].id, null)
            act.createOption(lamp, parseWishInput("Groen €12,50"))
            act.createOption(lamp, parseWishInput("Rood"))
            settle()
            val options = now().items.first { it.id == lamp }.options
            assertEquals(2, options.size)
            act.patch(Entity.OPTIONS, options[1].id, "priceCents" to 900L, "note" to "mooi", "url" to "https://example.com/a")
            act.patch(Entity.OPTIONS, options[0].id, "verdict" to Verdict.CHOSEN)
            act.patch(Entity.OPTIONS, options[1].id, "verdict" to Verdict.CHOSEN)
            act.patch(Entity.ITEMS, lamp, "priceCents" to 100L, "priceMaxCents" to 200L, "note" to "# Kop", "url" to "https://example.com/")
            act.setStatus(lamp, Status.DONE)
            sync("options")
            act.reopen(lamp)
            act.remove(Entity.OPTIONS, options[0].id)
            act.setImage(Entity.ITEMS, lamp, photo("i"))
            act.setImage(Entity.OPTIONS, options[1].id, photo("o"))
            sync("images")
            assertTrue(now().items.first { it.id == lamp }.imageUrl!!.startsWith("/"))
            act.removeImage(Entity.ITEMS, lamp)
            sync("image away")
            assertNull(now().items.first { it.id == lamp }.imageUrl)
            val bundle = bundleOf(now(), Entity.ITEMS, lamp)
            act.remove(Entity.ITEMS, lamp)
            sync("item away")
            core.store.submit(ListsChanges.restore(Entity.ITEMS, lamp, bundle))
            sync("item back")
            val group = bundleOf(now(), Entity.GROUPS, two.id)
            act.remove(Entity.GROUPS, two.id)
            sync("group away")
            core.store.submit(ListsChanges.restore(Entity.GROUPS, two.id, group))
            act.setGroup(lamp, two.id)
            sync("group back")

            val check = create("Test ronde", Kind.CHECKLIST)
            act.createGroup(check, "Dagelijks", Schedule.DAILY)
            settle()
            val daily = now().groups.first { it.listId == check }.id
            act.createItems(check, listOf(ItemInput("Los")))
            act.createItems(check, listOf(ItemInput("Eerst"), ItemInput("Daarna")), daily)
            settle()
            val steps = now().items.filter { it.listId == check }
            // Two quick ticks start one round.
            act.check(check, steps[0].id, true)
            act.check(check, steps[1].id, true)
            settle()
            val run = now().runs.single { it.listId == check }
            act.patch(Entity.RUNS, run.id, "title" to "Week", "note" to "Ging goed")
            act.check(check, steps[0].id, false)
            act.moveItem(steps[0].id, daily, sectioned = true, steps[1].id, steps[2].id)
            sync("round")
            act.finishRun(run.id)
            sync("finished")
            assertEquals(Progress(1, 3), scoreOf(now().runs.single { it.id == run.id }.snapshot))
            core.store.submit(ListsChanges.put(Entity.RUNS, run.id, nl.sbase.core.net.body("finished" to false)))
            sync("opened again")
            act.newRun(check)
            act.patch(Entity.GROUPS, daily, "schedule" to Schedule.weekdays[(Dates.today().dayOfWeek.value) % 7])
            sync("new round")
            assertEquals(2, now().runs.count { it.listId == check })

            val books = create("Test boeken", Kind.COLLECTION, Style.STAGES)
            act.createItems(books, listOf(ItemInput("Boek", author = "Schrijver")), status = Status.BUSY)
            settle()
            val book = now().items.first { it.listId == books }.id
            act.patch(Entity.ITEMS, book, "page" to 12)
            act.patch(Entity.LISTS, books, "name" to "Test lezen", "color" to "pink", "icon" to "book")
            act.move(Entity.LISTS, books, null, wishes)
            sync("collection")
            act.setStatus(book, Status.DONE)
            sync("book read")

            // A page that cannot be read must not stop what comes after it.
            val links = create("Test links", Kind.COLLECTION, Style.LINKS)
            act.createItems(links, listOf(ItemInput("http://127.0.0.1.nip.invalid/x", "http://127.0.0.1.nip.invalid/x")))
            settle()
            act.patch(Entity.LISTS, links, "name" to "Test bewaard")
            assertTrue(core.store.pending.first().any { it.change.kind == "items.preview" })
            sync("preview")

            val whole = bundleOf(now(), Entity.LISTS, check)
            act.remove(Entity.LISTS, check)
            sync("list away")
            core.store.submit(ListsChanges.restore(Entity.LISTS, check, whole))
            sync("list back")
            assertNotNull(now().lists.firstOrNull { it.id == check })
        } finally {
            for (id in made) if (now().lists.any { it.id == id }) core.store.submit(ListsChanges.remove(Entity.LISTS, id))
            Outbox(core.api, core.store).flush()
            core.store.refresh(ListsDocs.snapshot)
        }
        assertEquals(before.lists.map { it.id }.toSet(), now().lists.map { it.id }.toSet())
    }

    private fun photo(name: String): LocalFile {
        val picture = android.graphics.Bitmap.createBitmap(40, 30, android.graphics.Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().also { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val token = java.util.UUID.randomUUID().toString()
        java.io.File(core.store.uploads, token).writeBytes(bytes)
        return LocalFile(token, "$name.png", "image/png")
    }
}
