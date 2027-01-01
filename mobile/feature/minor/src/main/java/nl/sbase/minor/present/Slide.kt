package nl.sbase.minor.present

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.net.body
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.bool
import nl.sbase.core.store.string
import nl.sbase.minor.Story
import nl.sbase.minor.isImageUrl

// frontend/src/app/minor/presentation/use-slide-story-content.ts and presentation-editor-utils.ts.

internal val LAYOUTS = listOf(
    "auto" to "Automatisch (aanbevolen)", "split" to "Split (Tekst & Media)", "media" to "Media Galerij", "bullets" to "Punten Focus", "demo" to "Live Demo Focus",
)

@Serializable
internal data class SlideLink(val title: String = "", val url: String = "")

private fun JsonObject.objects(name: String): List<JsonObject>? = (this[name] as? JsonArray)?.filterIsInstance<JsonObject>()
private fun JsonObject.links(): List<JsonObject> = objects("websites") ?: objects("links") ?: emptyList()
private fun JsonObject.trimmed(name: String) = string(name)?.trim().orEmpty()
private fun JsonObject.lines(name: String) = (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

/** A file that was not sent yet has no name to go by; it was added as a picture. */
private fun isPicture(url: String) = isImageUrl(url) || url.startsWith(LocalFile.PREFIX)

private fun List<SlideLink>.distinctUrls() = filter { it.url.isNotBlank() }.map { it.copy(url = it.url.trim()) }.distinctBy { it.url.lowercase() }

/** What a story shows on its slide. */
internal data class Slide(
    val layout: String,
    val steps: Boolean,
    val bullets: List<String>,
    val websites: List<SlideLink>,
    val documents: List<SlideLink>,
    val images: List<SlideLink>,
    val notes: String,
)

internal fun isPresented(story: Story) = story.presentationData?.bool("enabled") != false

private val LIVE_WORDS = listOf("live", "demo", "staging", "website", "app")

internal fun slideOf(story: Story): Slide {
    val data = story.presentationData ?: JsonObject(emptyMap())
    val rawImages = data.objects("images").orEmpty()
    fun named(item: JsonObject, vararg names: String) = SlideLink(
        names.firstNotNullOfOrNull { name -> item.string(name)?.ifEmpty { null } }?.trim()?.ifEmpty { null } ?: item.trimmed("url"), item.trimmed("url"),
    )
    val websites = data.links().map { named(it, "title", "name") }.distinctUrls().ifEmpty {
        val demo = data.trimmed("demoUrl")
        if (demo.isNotEmpty()) listOf(SlideLink(data.trimmed("demoTitle").ifEmpty { "Live Applicatie" }, demo)) else story.evidence
            .filter { item -> item.type == "app" || (item.type == "link" && LIVE_WORDS.any { it in item.title.lowercase() }) }
            .map { SlideLink(it.title.trim(), it.url) }.distinctUrls()
    }
    val documents = (data.objects("documents").orEmpty().map { named(it, "title") } +
        rawImages.filterNot { isPicture(it.trimmed("url")) }.map { named(it, "caption") }).distinctUrls()
    val images = if (rawImages.isEmpty()) story.evidence.filter { isImageUrl(it.url) }.map { SlideLink(it.title, it.url) }
    else rawImages.filter { isPicture(it.trimmed("url")) }.map { SlideLink(it.trimmed("caption"), it.trimmed("url")) }
    val own = data.lines("bullets")
    val bullets = if (own.isNotEmpty()) own.filter { it.isNotBlank() } else story.criteria.map { it.text.trim() }.filter { it.isNotEmpty() }.take(5)
    val wanted = data.string("layout") ?: "auto"
    val layout = when {
        wanted != "auto" -> wanted
        images.size >= 2 -> "media"
        images.size == 1 -> "split"
        websites.size == 1 && documents.isEmpty() -> "demo"
        websites.isNotEmpty() -> "split"
        documents.size >= 2 -> "media"
        documents.size == 1 -> "split"
        else -> "bullets"
    }
    return Slide(layout, data.string("listStyle") == "steps", bullets, websites, documents, images, data.trimmed("notes"))
}

/** The fields of the slide editor. */
@Serializable
internal data class SlideDraft(
    val enabled: Boolean = true,
    val layout: String = "auto",
    val steps: Boolean = false,
    val bullets: List<String> = emptyList(),
    val websites: List<SlideLink> = emptyList(),
    val documents: List<SlideLink> = emptyList(),
    val images: List<SlideLink> = emptyList(),
    val notes: String = "",
)

internal fun draftOf(source: JsonObject?): SlideDraft {
    val data = source ?: JsonObject(emptyMap())
    val images = data.objects("images").orEmpty().map { SlideLink(it.string("caption").orEmpty(), it.trimmed("url")) }.filter { it.url.isNotEmpty() }
    val documents = data.objects("documents").orEmpty().map { SlideLink(it.string("title").orEmpty(), it.trimmed("url")) }.filter { it.url.isNotEmpty() }
    return SlideDraft(
        enabled = data.bool("enabled") != false,
        layout = data.string("layout") ?: "auto",
        steps = data.string("listStyle") == "steps",
        bullets = data.lines("bullets"),
        websites = data.links().map { SlideLink(it.string("title")?.ifEmpty { null } ?: it.string("name").orEmpty(), it.trimmed("url")) }.distinctUrls()
            .ifEmpty { listOf(SlideLink(data.trimmed("demoTitle"), data.trimmed("demoUrl"))).distinctUrls() },
        documents = documents + images.filter { image -> !isPicture(image.url) && documents.none { it.url == image.url } },
        images = images.filter { isPicture(it.url) },
        notes = data.string("notes").orEmpty(),
    )
}

/** [source] with the fields of [draft]; what the editor does not know stays. */
internal fun presentationData(source: JsonObject?, draft: SlideDraft): JsonObject {
    fun List<SlideLink>.clean() = map { SlideLink(it.title.trim(), it.url.trim()) }.filter { it.url.isNotEmpty() }
    val websites = draft.websites.clean().map { it.copy(title = it.title.ifEmpty { it.url }) }
    val (images, files) = draft.images.clean().partition { isPicture(it.url) }
    val documents = (draft.documents.clean() + files).map { mapOf("title" to it.title.ifEmpty { it.url }, "url" to it.url) }
    val links = websites.map { mapOf("title" to it.title, "url" to it.url) }
    val next = body(
        "enabled" to draft.enabled, "layout" to draft.layout, "listStyle" to if (draft.steps) "steps" else "bullets",
        "bullets" to draft.bullets.map { it.trim() }.filter { it.isNotEmpty() }, "websites" to links, "links" to links, "documents" to documents,
        "images" to images.map { if (it.title.isEmpty()) mapOf("url" to it.url) else mapOf("url" to it.url, "caption" to it.title) },
    )
    val kept = source.orEmpty().filterValues { it !is JsonNull } - setOf("demoUrl", "demoTitle", "notes")
    val demo = websites.firstOrNull()?.let { body("demoUrl" to it.url, "demoTitle" to it.title) }.orEmpty()
    val notes = draft.notes.trim().ifEmpty { null }?.let { body("notes" to it) }.orEmpty()
    return JsonObject(kept + next + demo + notes)
}
