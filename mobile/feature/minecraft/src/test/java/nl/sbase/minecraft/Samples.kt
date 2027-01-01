package nl.sbase.minecraft

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Doc
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

/** Robolectric starts without a connection; call this before making a core to have one. */
fun goOnline() {
    val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(ConnectivityManager::class.java)
    val capabilities = ShadowNetworkCapabilities.newInstance()
    shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)
}

/** Shows [value] at once, and lets the server answer the same. */
fun <T : Any> Core.given(server: Served, doc: Doc<T>, value: T) {
    server.answers["/api" + doc.path.substringBefore('?')] = AppJson.encodeToString(doc.serializer, value)
    runBlocking {
        store.open(session.owner)
        store.put(doc, value)
    }
}

class Served(private val fake: FakeServer) {
    val answers = mutableMapOf<String, String>()

    init {
        fake.answer = { request -> answers[request.url.encodedPath]?.let { json(it) } ?: json("{}", 503) }
    }
}

object Samples {
    val survival = McServer(
        1, "survival-2026", "Survival 2026", "fabric", "1.21.4", "/srv/minecraft/survival-2026", DEFAULT_JAVA_ARGS, online = true, hasMap = true,
    )
    val servers = listOf(
        survival, McServer(2, "creative", "Creatief bouwen", "vanilla", "1.20.6", "/srv/minecraft/creative"),
        McServer(3, "speedrun-12", "Speedrun 12", "fabric", "1.16.1", "/srv/minecraft/speedrun-12"),
    )
    val players = Players(
        listOf(Player("u1", "Blokkenbouwer"), Player("u2", "DiepeMijn")),
        listOf(Player("u1", "Blokkenbouwer"), Player("u3", "Kikker42", "2026-12-28T19:20:00Z", 45_300), Player("u4", "RodeSteen", "2026-11-02T11:05:00Z", 1_500)),
        listOf(BannedPlayer("u5", "Sloopkogel", "Huis opgeblazen")),
    )
    val console = ConsoleLines(
        listOf(
            "[18:02:11] [Server thread/INFO]: Starting minecraft server version 1.21.4", "[18:02:12] [Server thread/INFO]: Loading properties",
            "[18:02:19] [Worker-Main-2/INFO]: Preparing spawn area: 83%", "[18:02:21] [Server thread/INFO]: Done (8.412s)! For help, type \"help\"",
            "[18:04:02] [Server thread/INFO]: Blokkenbouwer joined the game", "[18:09:45] [Server thread/WARN]: Can't keep up! Running 2103ms behind",
            "[18:10:03] [Server thread/INFO]: <Blokkenbouwer> wie heeft er hout?", "[18:12:40] [Server thread/ERROR]: Could not save chunk 12, -4",
        ),
    )
    val properties = mapOf(
        "motd" to "Welkom op onze server", "server-port" to "25565", "max-players" to "12", "online-mode" to "true", "white-list" to "true",
        "gamemode" to "survival", "difficulty" to "hard", "pvp" to "false", "level-name" to "world", "view-distance" to "12", "max-tick-time" to "60000",
    )
    val mods = listOf(
        McFile("fabric-api-0.114.0+1.21.4.jar", 2_211_840, "2026-12-01T09:00:00Z"), McFile("lithium-0.14.3.jar", 734_000, "2026-12-01T09:00:00Z"),
        McFile("bluemap-5.5-fabric.jar", 7_912_345, "2026-12-14T20:31:00Z"),
    )
    val templates = listOf(
        Template(1, "Speedrun basis", "fabric", "1.16.1", DEFAULT_JAVA_ARGS, """{"motd":"A Minecraft Server: Speedrun basis","difficulty":"easy"}""", "Lege wereld met mods om te meten"),
        Template(2, "Familieserver", "vanilla", "1.21.4"),
    )
}
