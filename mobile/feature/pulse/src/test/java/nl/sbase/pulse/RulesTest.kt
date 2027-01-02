package nl.sbase.pulse

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import nl.sbase.core.net.AppJson
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RulesTest {
    private val now = Instant.parse("2027-01-10T12:00:00Z")
    private val users = listOf(
        PulseUser(1, "bea", "bea@example.com", lastLoginAt = "2027-01-09T12:00:00Z", modules = listOf("pulse")), PulseUser(2, "adam"),
        PulseUser(3, "cas", lastLoginAt = "2027-01-10T11:58:00Z"),
    )

    @Before
    fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    @Test
    fun `who was there last comes first`() {
        assertEquals(listOf(3L, 1L, 2L), users.found("").map { it.userId })
        assertEquals(listOf(1L), users.found(" EXAMPLE").map { it.userId })
    }

    @Test
    fun `times in words`() {
        assertEquals("45 min", waitingTime(45))
        assertEquals("2 uur", waitingTime(120))
        assertEquals("6 uur en 38 min", waitingTime(398))
        assertEquals("2 minuten geleden", lastSeen("2027-01-10T11:58:00Z", now))
        assertEquals("nu", lastSeen("2027-01-10T11:59:30Z", now))
        assertEquals("1 minuut geleden", lastSeen("2027-01-10T11:58:45Z", now))
        assertEquals("5 uur geleden", lastSeen("2027-01-10T07:10:00Z", now))
        assertEquals("eergisteren", lastSeen("2027-01-08T12:00:00Z", now))
        assertEquals("vorige maand", lastSeen("2026-12-01T12:00:00Z", now))
        assertEquals("3 maanden geleden", lastSeen("2026-10-10T12:00:00Z", now))
        assertEquals("vorig jaar", lastSeen("2026-01-01T12:00:00Z", now))
        assertEquals("gisteren", lastSeen("2027-01-09T12:00:00Z", now))
        assertEquals("3 dagen geleden", lastSeen("2027-01-07 11:00:00", now))
        assertEquals("Nooit", lastSeen(null, now))
        assertEquals("3 d 2 u", uptime(3 * 86_400 + 2 * 3_600 + 5))
        assertEquals(90, Shutdown(nextShutdownAt = "2027-01-10T13:30:30Z").minutesLeft(now))
    }

    @Test
    fun `an address needs a name and a domain`() {
        assertNull(emailProblem(" a@example.com "))
        for (bad in listOf("", "a", "a@b", "a b@example.com")) assertNotNull(bad, emailProblem(bad))
    }

    @Test
    fun `changes show at once and the answer wins`() {
        val bea = users[0]
        assertEquals("nieuw@example.com", reduceUsers(users, PulseChanges.email(bea, " Nieuw@Example.com "))!![0].email)
        assertNull(reduceUsers(users, PulseChanges.email(bea, " "))!![0].email)
        assertEquals(true, reduceUsers(users, PulseChanges.paused(bea, true))!![0].paused)
        assertEquals(listOf("pulse", "lists"), reduceUsers(users, PulseChanges.modules(bea, bea.modules.toggled("lists")))!![0].modules)
        assertEquals(users.drop(1), reduceUsers(users, PulseChanges.servers(bea, listOf("s")))!!.drop(1))
        val answer = AppJson.parseToJsonElement("""{"userId":1,"username":"bea","isPaused":1,"modules":["todo"],"mcServers":[]}""")
        assertEquals(listOf("todo"), reduceUsers(users, PulseChanges.modules(bea, emptyList()).copy(answer = answer))!![0].modules)
    }
}
