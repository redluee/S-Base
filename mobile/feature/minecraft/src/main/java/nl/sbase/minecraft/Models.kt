package nl.sbase.minecraft

import kotlinx.serialization.Serializable

const val MODULE = "minecraft"

@Serializable
data class McServer(
    val serverId: Long = 0,
    val slug: String,
    val displayName: String = "",
    val engine: String = "vanilla",
    val mcVersion: String = "",
    val serverDir: String = "",
    val javaArgs: String? = null,
    val templateId: Long? = null,
    val online: Boolean = false,
    val hasMap: Boolean = false,
)

@Serializable
data class ServerStatus(val online: Boolean = false, val playerCount: Int = 0)

@Serializable
data class ConsoleLines(val lines: List<String> = emptyList())

@Serializable
data class Player(
    val playerUuid: String,
    val playerName: String = "",
    val lastSeen: String? = null,
    val totalPlaytime: Long? = null,
) {
    val ref get() = PlayerRef(playerUuid, playerName.ifEmpty { playerUuid })
}

@Serializable
data class BannedPlayer(val uuid: String = "", val name: String = "", val reason: String? = null) {
    val ref get() = PlayerRef(uuid.ifEmpty { name }, name.ifEmpty { uuid })
}

data class PlayerRef(val uuid: String, val name: String)

@Serializable
data class Players(
    val online: List<Player> = emptyList(),
    val history: List<Player> = emptyList(),
    val banned: List<BannedPlayer> = emptyList(),
) {
    /** People who played before, without those who are online or banned. */
    fun earlier(): List<Player> = history.filter { player ->
        online.none { it.playerUuid == player.playerUuid } && banned.none {
            it.uuid == player.playerUuid || player.playerName.isNotEmpty() && it.name.equals(player.playerName, ignoreCase = true)
        }
    }.take(15)
}

@Serializable
data class MapStatus(val hasMap: Boolean = false, val webExists: Boolean = false)

@Serializable
data class McFile(val name: String, val size: Long = 0, val modified: String? = null)

@Serializable
data class Template(
    val templateId: Long,
    val name: String = "",
    val engine: String = "vanilla",
    val mcVersion: String = "",
    val javaArgs: String? = null,
    val propertiesJson: String? = null,
    val notes: String? = null,
)

@Serializable
data class Inspection(
    val isValid: Boolean = false,
    val serverDir: String = "",
    val folderName: String = "",
    val hasProperties: Boolean = false,
    val hasWorld: Boolean = false,
    val eulaAccepted: Boolean = false,
    val hasJar: Boolean = false,
    val detectedEngine: String = "vanilla",
    val detectedVersion: String? = null,
    val detectedDisplayName: String? = null,
    val error: String? = null,
)

@Serializable
data class Found(val folderName: String = "", val serverDir: String = "", val suggestedSlug: String = "", val inspection: Inspection = Inspection())
