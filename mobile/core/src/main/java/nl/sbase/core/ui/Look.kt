package nl.sbase.core.ui

import android.content.ComponentCallbacks
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import nl.sbase.core.app.Modules
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Store
import nl.sbase.core.store.doc
import nl.sbase.core.store.string
import nl.sbase.core.text.t

@Serializable
enum class ThemeChoice {
    @SerialName("dark") Dark,
    @SerialName("light") Light,
    @SerialName("system") System;

    val key get() = name.lowercase()
}

/** What the user chose, as `backend/src/shared/appearance.ts`. [accents] holds `#rrggbb` per module, and for [Look.APP]. */
@Serializable
data class Appearance(val theme: ThemeChoice = ThemeChoice.Dark, val accents: Map<String, String> = emptyMap())

/**
 * The look of the whole app. It is kept on the phone apart from the documents, so the first frame already has it, and
 * follows the document of the server after that. Reading it in composition redraws what used it.
 */
object Look {
    /** Everything outside a module, and every module without a colour of its own. */
    const val APP = "app"
    const val BRAND = "#00e3a4"
    private const val MODULE = "appearance"

    val PRESETS = listOf(
        "#00e3a4", "#85d269", "#adc94a", "#d6ba14", "#f7a921", "#fea06e", "#ff6b5e", "#fe97b0", "#fb8fde", "#da9efe", "#9d8cff", "#5b9dff",
        "#1dcef8", "#c4c8cf",
    )

    val document = doc<Appearance>("/appearance", MODULE) { value, change -> reduced(value, change) }

    var appearance by mutableStateOf(Appearance())
        private set
    private var systemIsLight by mutableStateOf(false)
    val isLight: Boolean get() = when (appearance.theme) {
        ThemeChoice.Dark -> false
        ThemeChoice.Light -> true
        ThemeChoice.System -> systemIsLight
    }

    /** The same for who is not drawing: the choice, and whether that is light now. */
    val changes: StateFlow<Pair<Appearance, Boolean>> get() = shown
    private val shown = MutableStateFlow(Appearance() to false)
    private var saved: SharedPreferences? = null

    /** Call it once, before anything is drawn. */
    fun start(context: Context) {
        val preferences = context.getSharedPreferences("look", Context.MODE_PRIVATE)
        saved = preferences
        preferences.getString("appearance", null)?.let { text ->
            runCatching { AppJson.decodeFromString(Appearance.serializer(), text) }.onSuccess { appearance = it }
        }
        fun read(configuration: Configuration) {
            systemIsLight = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
            shown.value = appearance to isLight
        }
        read(context.resources.configuration)
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = read(newConfig)
            @Deprecated("Part of the interface") override fun onLowMemory() = Unit
        })
    }

    internal fun follow(store: Store, scope: CoroutineScope) {
        scope.launch { store.watch(document).collect { state -> state.data?.let(::show) } }
    }

    fun show(next: Appearance) {
        if (next == appearance) return
        appearance = next
        shown.value = next to isLight
        saved?.edit()?.putString("appearance", AppJson.encodeToString(Appearance.serializer(), next))?.apply()
    }

    /** For who logs out: the theme belongs to the phone as well, the colours do not. */
    fun forget() = show(Appearance(appearance.theme))

    fun themeChange(theme: ThemeChoice) = change("theme", JsonObject(mapOf("theme" to JsonPrimitive(theme.key))))

    /** A null goes back to the standard colour. */
    fun accentChange(accents: Map<String, String?>) =
        change("accents." + accents.keys.sorted().joinToString(","), JsonObject(mapOf("accents" to JsonObject(accents.mapValues { JsonPrimitive(it.value) }))))

    private fun change(merge: String, body: JsonObject) =
        Change(MODULE, "appearance.change", "PATCH", "/appearance", body, merge = merge, label = t("appearance.settings"))

    internal fun reduced(value: Appearance?, change: Change): Appearance? {
        if (change.kind != "appearance.change") return value
        change.answer?.let { answer -> runCatching { return AppJson.decodeFromJsonElement<Appearance>(answer) } }
        val current = value ?: Appearance()
        val accents = current.accents.toMutableMap()
        (change.body?.get("accents") as? JsonObject)?.forEach { (target, color) ->
            val picked = if (color is JsonNull) null else (color as? JsonPrimitive)?.contentOrNull
            if (picked == null) accents -= target else accents[target] = picked
        }
        val theme = change.body?.string("theme")?.let { key -> ThemeChoice.entries.firstOrNull { it.key == key } }
        return Appearance(theme ?: current.theme, accents)
    }

    private val readable = ConcurrentHashMap<Pair<String, Boolean>, String>()
    private fun readableHex(color: String, light: Boolean) = readable.getOrPut(color to light) { Accents.readable(color, light) }

    /** The colour of the controls inside a module, or outside all of them for null. */
    fun accent(target: String?, light: Boolean = isLight): Color =
        hex(readableHex(appearance.accents[target] ?: appearance.accents[APP] ?: BRAND, light))

    /** The sign of S-Base has a tint of its own until the user picks a colour for the whole app. */
    fun mark(): Color = if (APP in appearance.accents || isLight) accent(null) else Color(0xFF00BFA5)

    fun picked(target: String): String = appearance.accents[target] ?: Modules.byId(target)?.identity ?: BRAND

    /** The colour that stands for a module in charts, lines and text. */
    fun identity(module: String, light: Boolean = isLight): Color = hex(readableHex(picked(module), light))

    /** The colour of the badge of a module, and of the glyph on it. */
    fun badge(module: String, light: Boolean = isLight): Pair<Color, Color> {
        val color = picked(module).let { if (light) it else readableHex(it, false) }
        return hex(color) to Accents.inkOn(color)
    }
}
