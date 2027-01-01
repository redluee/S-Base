package nl.sbase.minecraft

/** Java settings of a server: an amount of memory and a way to clean it up, or a line typed by hand. */
val AIKAR_FLAGS = listOf(
    "-XX:+UseG1GC", "-XX:+ParallelRefProcEnabled", "-XX:MaxGCPauseMillis=200", "-XX:+UnlockExperimentalVMOptions", "-XX:+DisableExplicitGC",
    "-XX:+AlwaysPreTouch", "-XX:G1NewSizePercent=30", "-XX:G1MaxNewSizePercent=40", "-XX:G1ReservePercent=20", "-XX:G1HeapWastePercent=5",
    "-XX:G1MixedGCCountTarget=4", "-XX:InitiatingHeapOccupancyPercent=15", "-XX:G1MixedGCLiveThresholdPercent=90",
    "-XX:G1RSetUpdatingPauseTimePercent=5", "-XX:SurvivorRatio=32", "-XX:+PerfDisableSharedMem", "-XX:MaxTenuringThreshold=1",
    "-Dusing.aikars.flags=https://mcflags.emc.gs", "-Daikars.new.flags=true",
)
val ZGC_FLAGS = listOf("-XX:+UseZGC", "-XX:+ZGenerational", "-XX:+AlwaysPreTouch")
const val DEFAULT_JAVA_ARGS = "-Xms2G -Xmx2G"
const val WIZARD_JAVA_ARGS = "-Xms1G -Xmx2G"

enum class Collector(val title: String, val text: String, val badge: String?, val flags: List<String>) {
    Aikar("Aikar's Flags (G1GC)", "Optimized for Minecraft tick consistency and low GC latency.", "Aanbevolen", AIKAR_FLAGS),
    Zgc("Generational ZGC", "Ultra-low latency garbage collection (<1ms) on Java 21+.", "Java 21+", ZGC_FLAGS),
    Standard("Standard JVM", "Standard JVM garbage collection without Minecraft-specific tuning.", null, emptyList()),
}

val MEMORY_SIZES = listOf(1, 2, 3, 4, 6, 8, 10, 12, 16)
val MEMORY_TAGS = mapOf(1 to "Minimaal", 2 to "Standaard", 4 to "Aanbevolen", 6 to "Mods", 8 to "Zwaar")

/** [custom] is set when the line does not fit the choices; it is then used as it is. */
data class JavaArgs(val gigabytes: Int = 4, val collector: Collector = Collector.Aikar, val extra: String = "", val custom: String? = null) {
    fun line(): String = custom?.trim()
        ?: (listOf("-Xms${gigabytes}G", "-Xmx${gigabytes}G") + collector.flags + listOf(extra.trim())).filter { it.isNotEmpty() }.joinToString(" ")

    companion object {
        private val MAX = Regex("-Xmx(\\d+[GMK]).*", RegexOption.IGNORE_CASE)

        fun parse(line: String?): JavaArgs {
            val trimmed = line?.trim().orEmpty()
            if (trimmed.isEmpty()) return JavaArgs()
            val tokens = trimmed.split(Regex("\\s+"))
            val memory = tokens.mapNotNull { MAX.matchEntire(it)?.groupValues?.get(1)?.uppercase() }.lastOrNull()
            val others = tokens.filterNot { it.startsWith("-Xms", true) || MAX.matches(it) }
            fun has(start: String) = tokens.any { it.startsWith(start, ignoreCase = true) }
            val collector = when {
                has("-XX:+UseZGC") -> Collector.Zgc
                has("-Dusing.aikars.flags") || has("-XX:G1NewSizePercent") || has("-XX:+UseG1GC") && has("-XX:+ParallelRefProcEnabled") -> Collector.Aikar
                others.any { it.startsWith("-XX:", true) } -> null
                else -> Collector.Standard
            }
            val size = MEMORY_SIZES.firstOrNull { "${it}G" == memory }
            if (collector == null || size == null) return JavaArgs(custom = trimmed)
            return JavaArgs(size, collector, others.filterNot { it in collector.flags }.joinToString(" "))
        }
    }
}

fun jarName(engine: String) = if (engine == "fabric") "fabric-server-launch.jar" else "server.jar"
