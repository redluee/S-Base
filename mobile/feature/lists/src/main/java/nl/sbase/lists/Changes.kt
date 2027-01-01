package nl.sbase.lists

import java.util.UUID
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.doc
import nl.sbase.core.ui.Dates

object ListsDocs {
    const val MODULE = "lists"

    /** Everything of the module in one answer. */
    val snapshot = doc<ListsSnapshot>("/lists", MODULE, reduce = ::reduceLists)
}

/** Everything that can be written. Ids are made here, so every write can be repeated and needs no temporary id. */
object ListsChanges {
    fun newId() = UUID.randomUUID().toString()

    private fun now() = body("now" to Dates.nowIso())

    /**
     * Creates the row or changes the given fields. Writes to one row are sent as one while they wait, unless [alone],
     * for what can be undone.
     */
    fun put(entity: String, id: String, fields: JsonObject, label: String = "", alone: Boolean = false) = Change(
        ListsDocs.MODULE, "$entity.put", "PUT", "/lists/$entity/$id", fields, args = now(),
        merge = if (alone) null else "$entity:$id", label = label,
    )

    fun remove(entity: String, id: String, label: String = "") =
        Change(ListsDocs.MODULE, "$entity.delete", "DELETE", "/lists/$entity/$id", label = label)

    fun restore(entity: String, id: String, bundle: Bundle, label: String = "") = Change(
        ListsDocs.MODULE, "$entity.restore", "POST", "/lists/$entity/$id/restore",
        args = buildJsonObject { put("bundle", AppJson.encodeToJsonElement(Bundle.serializer(), bundle)) }, label = label,
    )

    fun check(runId: String, itemId: String, day: String, checked: Boolean, label: String = "") = Change(
        ListsDocs.MODULE, "runs.check", "PUT", "/lists/runs/$runId/checks",
        body("itemId" to itemId, "day" to day, "checked" to checked), label = label,
    )

    /** The server reads the page of the link. That may fail for good, for example for a shop that blocks it. */
    fun preview(entity: String, id: String, label: String = "") = Change(
        ListsDocs.MODULE, "$entity.preview", "POST", "/lists/$entity/$id/preview", label = label,
        settledBy = listOf("lists.previewFailed", "lists.previewNeedsUrl", "lists.itemNotFound", "lists.optionNotFound"),
    )

    fun image(entity: String, id: String, file: LocalFile, label: String = "") = Change(
        ListsDocs.MODULE, "$entity.image", "POST", "/lists/$entity/$id/image", file = file,
        learn = mapOf(file.url to "imageUrl"), label = label,
    )

    fun removeImage(entity: String, id: String, label: String = "") =
        Change(ListsDocs.MODULE, "$entity.imageRemove", "DELETE", "/lists/$entity/$id/image", label = label)
}
