package nl.sbase.pulse

import java.util.UUID
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.Change
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Changes only an account that it makes itself. Accounts cannot be removed, so that one stays behind, paused. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTest {
    private val core by lazy { liveCore() }

    private suspend fun send(change: (PulseUser) -> Change, id: Long) {
        val user = core.store.peek(PulseDocs.users)!!.first { it.userId == id }
        core.store.submit(change(user))
        val shown = core.store.peek(PulseDocs.users)!!.first { it.userId == id }
        Outbox(core.api, core.store).flush()
        assertEquals(emptyList<String>(), core.store.pending.value.map { "${it.change.kind}: ${it.row.error}" })
        assertNull(core.store.refresh(PulseDocs.users))
        val saved = core.store.peek(PulseDocs.users)!!.first { it.userId == id }
        assertEquals(shown.copy(modules = shown.modules.sorted()), saved.copy(modules = saved.modules.sorted()))
    }

    @Test
    fun everything() = runBlocking {
        for (doc in listOf(PulseDocs.users, PulseDocs.modules, PulseDocs.glance, PulseDocs.stats, PulseDocs.shutdown, PulseDocs.update, PulseDocs.gameServers)) {
            assertNull(doc.path, core.store.refresh(doc))
        }
        assertTrue(core.store.peek(PulseDocs.modules)!!.any { it.moduleName == MODULE })
        val name = "test-" + UUID.randomUUID().toString().take(8)
        val api = PulseApi(core)
        val user = api.createUser(" $name ", "$name@example.com", UUID.randomUUID().toString())
        assertEquals(name, user.username)
        assertEquals(409, (runCatching { api.createUser(name, "x$name@example.com", "12345678") }.exceptionOrNull() as ApiException).status)
        send({ PulseChanges.modules(it, listOf("todo", "minecraft:monitor")) }, user.userId)
        send({ PulseChanges.modules(it, it.modules.toggled("todo")) }, user.userId)
        send({ PulseChanges.servers(it, emptyList()) }, user.userId)
        send({ PulseChanges.email(it, "Nieuw-$name@example.com") }, user.userId)
        send({ PulseChanges.email(it, null) }, user.userId)
        send({ PulseChanges.paused(it, true) }, user.userId)
        send({ PulseChanges.paused(it, false) }, user.userId)
        send({ PulseChanges.modules(it, emptyList()) }, user.userId)
        send({ PulseChanges.paused(it, true) }, user.userId)
    }
}
