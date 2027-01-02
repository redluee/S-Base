package nl.sbase.minecraft

import java.text.Normalizer
import java.util.Locale

/** Ported from `backend/src/shared/minecraft.ts`. */
const val SLUG_MAX = 32
private val SLUG = Regex("[a-z0-9\\-]{3,$SLUG_MAX}")

fun isValidSlug(slug: String) = SLUG.matches(slug)

fun toServerSlug(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").take(SLUG_MAX).removePrefix("-").removeSuffix("-")

fun cleanTypedSlug(typed: String): String = typed.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9-]"), "").take(SLUG_MAX)

/** The name and id of a server. The id follows the name until it is typed by hand; clearing it lets it follow again. */
data class Identity(val name: String = "", val slug: String = "", val ownSlug: Boolean = false) {
    val isValid get() = name.isNotBlank() && isValidSlug(slug)
    fun named(next: String) = copy(name = next, slug = if (ownSlug) slug else toServerSlug(next))
    fun slugged(typed: String) = copy(slug = cleanTypedSlug(typed), ownSlug = typed.isNotEmpty())
}

enum class Folder(val wire: String, val title: String, val extension: String) {
    Mods("mods", "Mods", "jar"), Datapacks("datapacks", "Datapacks", "zip"), Resourcepacks("resourcepacks", "Resourcepacks", "zip")
}

val UPLOAD_EXTENSIONS = setOf("jar", "zip")
fun isUploadable(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in UPLOAD_EXTENSIONS

fun playtime(seconds: Long?): String {
    val minutes = (seconds ?: 0) / 60
    return when {
        minutes < 1 -> "< 1 min"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60}u ${minutes % 60}m"
    }
}

fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(Locale.forLanguageTag("nl-NL"), bytes / 1024.0)
    else -> "%.2f MB".format(Locale.forLanguageTag("nl-NL"), bytes / (1024.0 * 1024))
}

/** [short] is the name in a row of tabs. */
enum class Section(val title: String, val short: String) {
    General("General & Network", "General"), Gameplay("Gameplay & Rules", "Gameplay"),
    World("World & Generation", "World & Generation"), Performance("Performance & Memory", "Performance")
}

sealed interface Input {
    data class Text(val max: Int) : Input
    data class Number(val min: Int, val max: Int) : Input
    data class Choice(val options: List<Pair<String, String>>) : Input
    /** [inverted] shows the switch the other way around: "offline mode" is `online-mode=false`. */
    data class Flag(val inverted: Boolean = false) : Input
}

/**
 * A line of `server.properties` that has its own field. [standard] is what the server does when the line is missing.
 * [live] ones work while the server runs. [inWizard] are asked for a new server too.
 */
class Property(
    val key: String,
    val label: String,
    val section: Section,
    val input: Input,
    val standard: String,
    val hint: String? = null,
    val placeholder: String? = null,
    val live: Boolean = false,
    val inWizard: Boolean = true,
    /** The old spelling of the key, read when the new one is missing. */
    val alias: String? = null,
) {
    fun valueIn(properties: Map<String, String>): String =
        (properties[key] ?: alias?.let(properties::get)).let { if (it == null || it.isEmpty() && input is Input.Choice) standard else it }

    /** The allowed range when [value] is outside it. An empty field means the standard value. */
    fun brokenLimit(value: String): Input.Number? = (input as? Input.Number)?.takeIf { limits ->
        value.isNotEmpty() && (!value.all { it in '0'..'9' } || (value.toLongOrNull() ?: Long.MAX_VALUE) !in limits.min..limits.max)
    }
}

const val DEFAULT_MOTD = "A Minecraft Server"
fun defaultMotd(name: String) = "$DEFAULT_MOTD: $name"

val PROPERTIES: List<Property> = listOf(
    Property("motd", "Message of the Day (MOTD)", Section.General, Input.Text(128), DEFAULT_MOTD),
    Property("server-port", "Server Port", Section.General, Input.Number(1, 65535), "25565"),
    Property("max-players", "Max Players", Section.General, Input.Number(1, 99999), "20"),
    Property("online-mode", "Offline Mode", Section.General, Input.Flag(inverted = true), "true", "Allow cracked / unauthenticated clients (online-mode=false)"),
    Property("white-list", "Whitelist", Section.General, Input.Flag(), "false", "Restrict server access to whitelisted players", live = true),
    Property("enforce-whitelist", "Enforce Whitelist", Section.General, Input.Flag(), "false", "Kick non-whitelisted players when whitelist is reloaded", inWizard = false),
    Property("hide-online-players", "Hide Online Players", Section.General, Input.Flag(), "false", "Do not display player names in server list status", inWizard = false),
    Property(
        "gamemode", "Game Mode", Section.Gameplay,
        Input.Choice(listOf("survival" to "Survival", "creative" to "Creative", "adventure" to "Adventure", "spectator" to "Spectator")), "survival", live = true,
    ),
    Property(
        "difficulty", "Difficulty", Section.Gameplay,
        Input.Choice(listOf("peaceful" to "Peaceful", "easy" to "Easy", "normal" to "Normal", "hard" to "Hard")), "easy", live = true,
    ),
    Property("hardcore", "Hardcore Mode", Section.Gameplay, Input.Flag(), "false", "One life only; players cannot respawn in survival"),
    Property("pvp", "PvP Combat", Section.Gameplay, Input.Flag(), "true", "Enable player vs player combat"),
    Property("allow-flight", "Allow Flight", Section.Gameplay, Input.Flag(), "false", "Allow players to fly in survival mode if enabled by mods/abilities"),
    Property("enable-command-block", "Enable Command Blocks", Section.Gameplay, Input.Flag(), "false", "Allow execution of command blocks"),
    Property("force-gamemode", "Force Gamemode", Section.Gameplay, Input.Flag(), "false", "Force players to join in the default game mode", inWizard = false),
    Property(
        "do-fire-tick", "Fire Tick", Section.Gameplay, Input.Flag(), "true", "Allow fire to spread and naturally extinguish (gamerule doFireTick)",
        live = true, alias = "doFireTick",
    ),
    Property("level-name", "World Name", Section.World, Input.Text(64), "world"),
    Property("level-seed", "World Seed", Section.World, Input.Text(64), "", placeholder = "Random"),
    Property(
        "level-type", "World Type", Section.World,
        Input.Choice(
            listOf(
                "minecraft:normal" to "Default (normal)", "minecraft:flat" to "Flat", "minecraft:large_biomes" to "Large Biomes",
                "minecraft:amplified" to "Amplified", "minecraft:single_biome_surface" to "Single Biome",
            ),
        ),
        "minecraft:normal",
    ),
    Property(
        "spawn-protection", "Spawn Protection (blocks)", Section.World, Input.Number(0, 1000), "16",
        "Radius in blocks around spawn where non-ops cannot place or break blocks", inWizard = false,
    ),
    Property("generate-structures", "Generate Structures", Section.World, Input.Flag(), "true", "Generate structures (villages, dungeons, temples, etc.)"),
    Property("allow-nether", "Allow Nether", Section.World, Input.Flag(), "true", "Enable portals and the Nether dimension"),
    Property("spawn-monsters", "Spawn Monsters", Section.World, Input.Flag(), "true", "Allow hostile monsters to spawn naturally"),
    Property("spawn-animals", "Spawn Animals", Section.World, Input.Flag(), "true", "Allow passive animals to spawn naturally"),
    Property("spawn-npcs", "Spawn NPCs (Villagers)", Section.World, Input.Flag(), "true", "Allow NPC villagers to spawn in villages", inWizard = false),
    Property("view-distance", "View Distance (chunks)", Section.Performance, Input.Number(3, 32), "10"),
    Property("simulation-distance", "Simulation Distance (chunks)", Section.Performance, Input.Number(3, 32), "10"),
    Property(
        "player-idle-timeout", "Player Idle Timeout (min)", Section.Performance, Input.Number(0, 1440), "0",
        "Kick idle players after X minutes (0 = disabled)", live = true, inWizard = false,
    ),
    Property("entity-broadcast-range-percentage", "Entity Broadcast Range (%)", Section.Performance, Input.Number(10, 500), "100", inWizard = false),
)

/** Lines the web has no field for, but that are not "custom" either. */
private val OTHER_KNOWN = setOf("server-ip", "enable-status", "doFireTick", "max-world-size", "sync-chunk-writes", "network-compression-threshold")
private val KNOWN = PROPERTIES.map { it.key }.toSet() + OTHER_KNOWN
fun customKeys(properties: Map<String, String>): List<String> = properties.keys.filterNot { it in KNOWN }

val WIZARD_PROPERTIES = PROPERTIES.filter { it.inWizard }

/** What the wizard starts with. A message that only names the template is left out: the server has its own name. */
fun wizardStart(templateName: String? = null, template: Map<String, String> = emptyMap()): Map<String, String> = WIZARD_PROPERTIES.associate { property ->
    val own = (template[property.key]?.ifEmpty { null } ?: property.alias?.let(template::get)).orEmpty()
    property.key to when {
        property.key == "motd" -> own.takeUnless { templateName != null && it == defaultMotd(templateName) }.orEmpty()
        own.isNotEmpty() -> own
        property.key == "difficulty" -> "normal"
        else -> property.standard
    }
}

/** What the wizard sends. Empty fields get their standard value; the seed is only for a server, not for a template. */
fun wizardResult(values: Map<String, String>, name: String, withSeed: Boolean): Map<String, String> = buildMap {
    for (property in WIZARD_PROPERTIES) {
        if (property.key == "level-seed" && !withSeed) continue
        val value = values[property.key].orEmpty()
        put(property.key, if (property.key == "motd") value.ifBlank { defaultMotd(name) } else value.ifEmpty { property.standard })
    }
}
