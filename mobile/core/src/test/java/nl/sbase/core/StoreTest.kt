package nl.sbase.core

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.core.store.doc
import nl.sbase.core.store.string
import nl.sbase.core.text.Lang
import nl.sbase.testkit.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Serializable
data class Row(val id: Long, val title: String, val parent: Long? = null, val photo: String? = null)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreTest {
    private val server = FakeServer()
    private val core = testCore(server)
    private val outbox = Outbox(core.api, core.store)
    private val store = core.store
    private val rows = doc<List<Row>>("/rows", "todo") { rows, change ->
        val body = change.body
        when (change.kind) {
            "add" -> rows.orEmpty() + Row(change.newId!!, body?.string("title").orEmpty(), body?.string("parent")?.toLongOrNull(), body?.string("photo"))
            "rename" -> rows?.map { if (it.id == change.id("rows")) it.copy(title = body!!.string("title")!!) else it }
            "remove" -> rows?.filter { it.id != change.id("rows") }
            else -> rows
        }
    }

    private fun add(title: String, id: Long = Ids.next(), parent: Long? = null) =
        Change("todo", "add", "POST", "/rows", body("title" to title, "parent" to parent), newId = id)

    private fun rename(id: Long, title: String, merge: String? = null) =
        Change("todo", "rename", "PATCH", "/rows/$id", body("title" to title), merge = merge)

    @Before
    fun open() = runBlocking {
        Lang.load(core.context)
        store.open(core.session.owner)
    }

    @After
    fun close() = server.close()

    private fun offline() { server.answer = { json("{}", 503) } }

    @Test
    fun `a screen that is there before the user gets the data of that user`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        store.open(null)
        val seen = mutableListOf<List<Row>?>()
        val job = launch { store.watch(rows).collect { seen += it.data } }
        withTimeout(5_000) { while (seen.isEmpty()) kotlinx.coroutines.delay(10) }
        store.open(core.session.owner)
        withTimeout(5_000) { while (seen.last()?.size != 1) kotlinx.coroutines.delay(10) }
        job.cancel()
    }

    @Test
    fun `offline changes show at once and real ids replace temporary ones`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        assertNull(store.refresh(rows))
        offline()
        val parent = Ids.next()
        store.submit(add("b", parent))
        store.submit(add("c", parent = parent))
        store.submit(rename(parent, "bb"))
        assertEquals(listOf("a", "bb", "c"), store.peek(rows)!!.map { it.title })
        assertEquals(Outbox.Result.Later, outbox.flush())
        assertEquals(3, store.pending.value.size)

        var next = 10
        server.answer = { if (it.method == "POST") json("""{"id":${next++}}""") else json("{}") }
        server.seen.clear()
        assertEquals(Outbox.Result.Done, outbox.flush())
        assertEquals("PATCH /rows/10", server.lines()[2])
        assertTrue(server.seen[1].body!!.utf8().contains(""""parent":10"""))
        assertEquals(listOf(Row(1, "a"), Row(10, "bb"), Row(11, "c", 10)), store.peek(rows))
        assertEquals(10L, store.currentId(parent))
        assertTrue(server.seen.all { it.headers["Idempotency-Key"] != null && it.headers["x-page-user"] == "1" })
    }

    @Test
    fun `a document made without a connection stays readable under its real id`() = runBlocking {
        fun row(id: Long) = doc<Row>("/rows/$id", "todo") { row, change ->
            if (change.kind == "add" && change.newId == id) Row(id, change.body!!.string("title")!!) else if (change.kind == "rename" && change.id("rows") == id) row?.copy(title = change.body!!.string("title")!!) else row
        }
        val id = Ids.next()
        store.submit(add("a", id))
        store.submit(rename(id, "b"))
        store.submit(rename(id, "c"))
        assertEquals("c", store.watchById(id, ::row).first { it.data != null }.data?.title)
        var renames = 0
        server.answer = { if (it.method == "POST") json("""{"id":10}""") else if (it.method == "PATCH" && renames++ == 0) json("{}") else json("{}", 503) }
        outbox.flush()
        assertEquals(1, store.pending.value.size)
        assertEquals(Row(10, "c"), store.peek(row(store.currentId(id))))
    }

    @Test
    fun `a lost answer is sent again with the same key`() = runBlocking {
        offline()
        store.submit(add("x"))
        outbox.flush()
        server.answer = { json("""{"id":5}""") }
        outbox.flush()
        assertEquals(1, server.seen.filter { it.method == "POST" }.map { it.headers["Idempotency-Key"] }.toSet().size)
    }

    @Test
    fun `typing merges into one change but never over another one`() = runBlocking {
        store.submit(rename(1, "a", "t1"))
        store.submit(rename(1, "ab", "t1"))
        assertEquals(1, store.pending.value.size)
        store.submit(Change("todo", "remove", "DELETE", "/rows/2"))
        store.submit(rename(1, "abc", "t1"))
        assertEquals(3, store.pending.value.size)
    }

    @Test
    fun `a refused change disappears from the data, takes its dependents along and can be retried`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        store.refresh(rows)
        server.answer = { json("""{"error":"common.invalidRequest"}""", 400) }
        val id = Ids.next()
        store.submit(add("bad", id))
        store.submit(rename(id, "worse"))
        store.submit(rename(1, "fine"))
        outbox.flush()
        assertEquals(listOf("a"), store.peek(rows)!!.map { it.title })
        assertEquals(3, store.pending.value.count { it.isRefused })
        store.discard(store.pending.value.first().row.seq)
        assertEquals(1, store.pending.value.size)
        server.answer = { json("{}") }
        store.retry(store.pending.value.first().row.seq)
        outbox.flush()
        assertEquals(listOf("fine"), store.peek(rows)!!.map { it.title })
    }

    @Test
    fun `a file is sent first and its address ends up in later changes`() = runBlocking {
        File(store.uploads, "abc-1").writeText("photo")
        val file = LocalFile("abc-1", "p.jpg", "image/jpeg")
        store.submit(Change("todo", "upload", "POST", "/rows/upload", file = file))
        store.submit(Change("todo", "add", "POST", "/rows", body("title" to "p", "photo" to file.url), newId = Ids.next()))
        assertEquals(file.url, store.peek(rows)!!.single().photo)
        server.answer = {
            if (it.url.encodedPath.endsWith("upload")) json("""{"filePath":"/api/uploads/x.jpg"}""") else json("""{"id":3}""")
        }
        outbox.flush()
        assertTrue(server.seen[1].body!!.utf8().contains("/api/uploads/x.jpg"))
    }

    @Test
    fun `deleting what is already gone is fine`() = runBlocking {
        server.answer = { json("""{"error":"common.notFound"}""", 404) }
        store.submit(Change("todo", "remove", "DELETE", "/rows/1"))
        assertEquals(Outbox.Result.Done, outbox.flush())
        assertTrue(store.pending.value.isEmpty())
    }

    @Test
    fun `unsent changes and answers survive a restart and stay with their user`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        store.refresh(rows)
        store.submit(rename(1, "b"))
        store.open("someone else")
        assertNull(store.peek(rows))
        assertTrue(store.pending.value.isEmpty())
        store.open(core.session.owner)
        assertEquals("b", store.peek(rows)!!.single().title)
        val key = store.pending.value.single().change.key
        assertTrue(store.withdraw(key))
        assertEquals("a", store.peek(rows)!!.single().title)
    }

    @Test
    fun `watch shows the stored answer and then the new one`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"new"}]""") }
        val state = withTimeout(5_000) { store.watch(rows).first { it.data != null } }
        assertEquals("new", state.data!!.single().title)
        assertFalse(state.isLoading)
    }

    @Test
    fun `a new row is never shown twice while it is accepted`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        store.refresh(rows)
        server.answer = { if (it.method == "POST") json("""{"id":10}""") else json("{}", 503) }
        val seen = java.util.concurrent.CopyOnWriteArrayList<List<Row>>()
        val watching = launch(kotlinx.coroutines.Dispatchers.Default) { store.watch(rows).collect { state -> state.data?.let(seen::add) } }
        repeat(20) {
            store.submit(add("b"))
            outbox.flush()
        }
        watching.cancel()
        assertTrue(seen.zipWithNext().all { (before, after) -> after.size >= before.size })
    }

    @Test
    fun `without a connection a change can still be taken back and typing keeps merging`() = runBlocking {
        server.close()
        val saved = store.submit(rename(1, "a", "t1"))
        assertEquals(Outbox.Result.Later, outbox.flush())
        store.submit(rename(1, "ab", "t1"))
        assertEquals(1, store.pending.value.size)
        assertTrue(store.withdraw(store.pending.value.single().change.key))
        assertFalse(store.withdraw(saved.key))
    }

    @Test
    fun `the real id can be that of the newest row in the answer`() = runBlocking {
        server.answer = { json("""[{"id":1,"title":"a"}]""") }
        store.refresh(rows)
        val id = Ids.next()
        store.submit(add("b", id).copy(idField = "rows.newest.id"))
        store.submit(rename(id, "bb"))
        val paths = mutableListOf<String>()
        server.answer = {
            paths += it.url.encodedPath
            json("""{"rows":[{"id":4},{"id":9},{"id":7}]}""")
        }
        outbox.flush()
        assertTrue(paths.toString(), paths.any { it.endsWith("/rows/9") })
    }
}
