package nl.sbase.core.text

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Every user-facing text. `assets/lang/web.json` is generated from the web app (`bun run scripts/mobile-lang.ts`),
 * so both show the same words; texts that only exist here live in `assets/lang/<module>.json`.
 */
object Lang {
    @Volatile
    private var texts: Map<String, String> = emptyMap()

    fun load(context: Context) {
        if (texts.isNotEmpty()) return
        val all = HashMap<String, String>(4096)
        val files = context.assets.list("lang").orEmpty().sortedByDescending { it == "web.json" }
        for (file in files) {
            val text = context.assets.open("lang/$file").bufferedReader().use { it.readText() }
            for ((key, value) in Json.parseToJsonElement(text) as JsonObject) {
                value.jsonPrimitive.contentOrNull?.let { all[key] = it }
            }
        }
        texts = all
    }

    fun has(key: String): Boolean = key in texts

    fun get(key: String, params: Array<out Pair<String, Any?>>): String {
        var text = texts[key] ?: return key
        for ((name, value) in params) text = text.replace("{$name}", value.toString())
        return text
    }
}

fun t(key: String, vararg params: Pair<String, Any?>): String = Lang.get(key, params)
