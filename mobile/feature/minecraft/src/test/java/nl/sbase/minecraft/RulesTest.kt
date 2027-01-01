package nl.sbase.minecraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private fun property(key: String) = PROPERTIES.first { it.key == key }

    @Test
    fun `the id follows the name until it is typed by hand`() {
        val first = Identity().named("Café Server 2!")
        assertEquals("cafe-server-2", first.slug)
        val own = first.slugged("Mijn Server")
        assertEquals("mijnserver", own.slug)
        assertEquals("mijnserver", own.named("Iets anders").slug)
        assertEquals("iets-anders", own.slugged("").named("Iets anders").slug)
        assertFalse(Identity().named("ab").isValid)
        assertTrue(Identity().named("abc").isValid)
        assertTrue(toServerSlug("x".repeat(80)).length <= SLUG_MAX)
    }

    @Test
    fun `times and sizes`() {
        assertEquals("< 1 min", playtime(null))
        assertEquals("25 min", playtime(1_500))
        assertEquals("12u 35m", playtime(45_300))
        assertEquals("512 B", fileSize(512))
        assertEquals("1,5 KB", fileSize(1536))
        assertEquals("2,11 MB", fileSize(2_211_840))
    }

    @Test
    fun `java settings survive a round trip`() {
        for (collector in Collector.entries) {
            val args = JavaArgs(6, collector, "-Dtest=1")
            assertEquals(args, JavaArgs.parse(args.line()))
        }
        assertEquals(JavaArgs(2, Collector.Standard), JavaArgs.parse(DEFAULT_JAVA_ARGS))
        assertEquals("-Xmx5G", JavaArgs.parse("-Xmx5G").custom)
        assertEquals("-Xmx4G -XX:+UseSerialGC", JavaArgs.parse("-Xmx4G -XX:+UseSerialGC").line())
    }

    @Test
    fun `a new server starts from its template`() {
        val start = wizardStart("Basis", mapOf("motd" to "A Minecraft Server: Basis", "difficulty" to "hard", "doFireTick" to "false"))
        assertEquals("", start["motd"])
        assertEquals("hard", start["difficulty"])
        assertEquals("false", start["do-fire-tick"])
        assertEquals("normal", wizardStart()["difficulty"])
        assertEquals("Hallo", wizardStart("Basis", mapOf("motd" to "Hallo"))["motd"])
        val result = wizardResult(start + ("max-players" to ""), "Nieuw", withSeed = true)
        assertEquals("A Minecraft Server: Nieuw", result["motd"])
        assertEquals("20", result["max-players"])
        assertTrue("level-seed" in result)
        assertFalse("level-seed" in wizardResult(start, "Nieuw", withSeed = false))
    }

    @Test
    fun `limits and standard values of lines`() {
        assertNull(property("server-port").brokenLimit(""))
        assertNull(property("server-port").brokenLimit("25565"))
        assertNotNull(property("server-port").brokenLimit("0"))
        assertNotNull(property("server-port").brokenLimit("-5"))
        assertNotNull(property("view-distance").brokenLimit("99999999999999999999"))
        assertEquals("false", property("do-fire-tick").valueIn(mapOf("doFireTick" to "false")))
        assertEquals("easy", property("difficulty").valueIn(mapOf("difficulty" to "")))
        assertEquals(listOf("max-tick-time"), customKeys(mapOf("motd" to "", "server-ip" to "", "max-tick-time" to "1")))
    }

    @Test
    fun `earlier players are those who are not online or banned`() {
        val players = Players(
            listOf(Player("a", "Een")), listOf(Player("a", "Een"), Player("b", "Twee"), Player("c", "Drie"), Player("d")), listOf(BannedPlayer("", "twee")),
        )
        assertEquals(listOf("c", "d"), players.earlier().map { it.playerUuid })
        assertEquals("d", players.earlier().last().ref.name)
    }

    @Test
    fun `only jar and zip files go to the server`() {
        assertTrue(isUploadable("Mod.JAR"))
        assertFalse(isUploadable("run.sh"))
        assertFalse(isUploadable("jar"))
    }
}
