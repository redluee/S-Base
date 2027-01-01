package nl.sbase.resume

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.doc
import nl.sbase.core.store.string
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

const val MODULE = "resume"

object ResumeDocs {
    val profile = doc<Profile>("/resume/profile", MODULE) { value, change -> reduceProfile(value, change) }
    val experiences = doc<List<LibraryItem>>(Kind.Experience.path, MODULE) { value, change -> reduceLibrary(value, change, Kind.Experience) }
    val educations = doc<List<LibraryItem>>(Kind.Education.path, MODULE) { value, change -> reduceLibrary(value, change, Kind.Education) }
    val resumes = doc<List<Resume>>("/resume/resumes", MODULE) { value, change -> reduceResumes(value, change) }

    fun library(kind: Kind) = if (kind == Kind.Experience) experiences else educations
    fun resume(id: Long) = doc<ResumeFull>("/resume/resumes/$id", MODULE) { value, change -> reduceResume(value, change, id) }
}

object ResumeChanges {
    fun create(name: String, items: List<Selected>, id: Long = Ids.next()) = Change(
        MODULE, "resume.create", "POST", "/resume/resumes",
        body("name" to name.trim(), "selectAll" to true),
        args = body("items" to json(items), "at" to Dates.nowIso()), newId = id, label = t("resume.app.didCreate", "name" to name.trim()),
    )

    /** [fields] are those of [Resume]. Edits that were not sent yet go along in one request. */
    fun settings(resume: Resume, vararg fields: Pair<String, Any?>) = Change(
        MODULE, "resume.settings", "PUT", "/resume/resumes/${resume.id}", body(*fields),
        args = body("at" to Dates.nowIso()), merge = "settings", label = t("resume.app.didEdit", "name" to resume.name),
    )

    fun items(resume: Resume, items: List<Selected>) = Change(
        MODULE, "resume.items", "PUT", "/resume/resumes/${resume.id}/items",
        body("items" to items.map { mapOf("kind" to it.kind.wire, "refId" to it.refId, "descriptionOverride" to it.descriptionOverride) }),
        args = body("at" to Dates.nowIso()), merge = "items", label = t("resume.app.didEdit", "name" to resume.name),
    )

    fun duplicate(source: Resume, items: List<Selected>?, id: Long = Ids.next()) = Change(
        MODULE, "resume.duplicate", "POST", "/resume/resumes/${source.id}/duplicate",
        args = body("source" to json(source), "items" to json(items.orEmpty()), "at" to Dates.nowIso()), newId = id,
        label = t("resume.app.didDuplicate", "name" to source.name),
    )

    fun remove(resume: Resume) =
        Change(MODULE, "resume.remove", "DELETE", "/resume/resumes/${resume.id}", label = t("resume.app.didDelete", "name" to resume.name))

    fun profile(vararg fields: Pair<String, Any?>) =
        Change(MODULE, "profile.edit", "PUT", "/resume/profile", body(*fields), merge = "profile", label = t("resume.app.didProfile"))

    fun photo(file: LocalFile) = Change(
        MODULE, "profile.photo", "POST", "/resume/profile/photo", file = file, learn = mapOf(file.url to "photoPath"),
        label = t("resume.app.didPhoto"),
    )

    fun removePhoto() = Change(MODULE, "profile.removePhoto", "DELETE", "/resume/profile/photo", label = t("resume.app.didPhoto"))

    fun createItem(kind: Kind, item: LibraryItem) = Change(
        MODULE, "library.create", "POST", kind.path, itemBody(kind, item), newId = item.id,
        label = t("resume.app.didAdd", "name" to item.title(kind)),
    )

    fun editItem(kind: Kind, item: LibraryItem) = Change(
        MODULE, "library.edit", "PUT", "${kind.path}/${item.id}", itemBody(kind, item), label = t("resume.app.didEdit", "name" to item.title(kind)),
    )

    fun removeItem(kind: Kind, item: LibraryItem) =
        Change(MODULE, "library.remove", "DELETE", "${kind.path}/${item.id}", label = t("resume.app.didDelete", "name" to item.title(kind)))

    private fun itemBody(kind: Kind, item: LibraryItem): JsonObject {
        val own = if (kind == Kind.Experience) body("jobTitle" to item.jobTitle, "company" to item.company)
        else body("degree" to item.degree, "institution" to item.institution)
        return JsonObject(
            own + body(
                "place" to item.place, "description" to item.description, "startMonth" to item.startMonth, "startYear" to item.startYear,
                "endMonth" to item.endMonth.takeUnless { item.isCurrent }, "endYear" to item.endYear.takeUnless { item.isCurrent },
                "isCurrent" to item.isCurrent,
            ),
        )
    }
}

internal inline fun <reified T> json(value: T): JsonElement = AppJson.encodeToJsonElement(serializer<T>(), value)
private inline fun <reified T> read(element: JsonElement): T = AppJson.decodeFromJsonElement(serializer<T>(), element)
private inline fun <reified T> JsonObject?.part(name: String): T? = this?.get(name)?.let { read<T>(it) }

/** [value] with the fields of [changes] on top, in the types that [T] has. */
private inline fun <reified T> T.with(changes: JsonObject): T = read(JsonObject((json(this) as JsonObject) + changes))

internal fun reduceProfile(value: Profile?, change: Change): Profile? {
    if (!change.kind.startsWith("profile.")) return value
    change.answer?.takeIf { it is JsonObject }?.let { return read<Profile>(it) }
    val now = value ?: Profile()
    return when (change.kind) {
        "profile.edit" -> now.with(change.body ?: return value).let { it.copy(links = cleanLinks(it.links), sections = cleanSections(it.sections)) }
        "profile.photo" -> now.copy(photoPath = change.file?.url)
        "profile.removePhoto" -> now.copy(photoPath = null)
        else -> value
    }
}

internal fun reduceLibrary(value: List<LibraryItem>?, change: Change, kind: Kind): List<LibraryItem>? {
    if (!change.kind.startsWith("library.") || !change.path.startsWith(kind.path)) return value
    val rows = value ?: return if (change.kind == "library.create") reduceLibrary(emptyList(), change, kind) else null
    val id = change.newId ?: change.id("${kind.wire}s") ?: return value
    if (change.kind == "library.remove") return rows.filterNot { it.id == id }
    val old = rows.firstOrNull { it.id == id } ?: LibraryItem(id)
    if (change.kind == "library.edit" && old !in rows) return rows
    val answer = change.answer as? JsonObject
    val item = if (answer != null) read<LibraryItem>(answer) else old.with(change.body ?: return value)
    return sorted(rows.filterNot { it.id == id } + item.trimmed())
}

private fun LibraryItem.trimmed() = copy(
    jobTitle = jobTitle.trim(), company = company.trim(), degree = degree.trim(), institution = institution.trim(),
    place = place.trim(), description = description.trim(),
)

private fun Change.at() = args?.string("at").orEmpty()

private fun created(change: Change): Resume? {
    val id = change.newId ?: return null
    (change.answer as? JsonObject)?.let { return read<Resume>(it) }
    return when (change.kind) {
        "resume.create" -> Resume(id, change.body?.string("name").orEmpty(), createdAt = change.at(), updatedAt = change.at())
        "resume.duplicate" -> change.args.part<Resume>("source")?.let {
            it.copy(id = id, name = "${it.name} (kopie)".take(100), createdAt = change.at(), updatedAt = change.at())
        }
        else -> null
    }
}

private fun edited(resume: Resume, change: Change): Resume = when {
    change.kind == "resume.settings" && change.answer is JsonObject -> read<Resume>(change.answer!!)
    change.kind == "resume.settings" -> resume.with(change.body ?: JsonObject(emptyMap())).let {
        it.copy(name = it.name.trim().ifEmpty { resume.name }, updatedAt = change.at())
    }
    change.kind == "resume.items" -> resume.copy(updatedAt = change.at())
    else -> resume
}

internal fun reduceResumes(value: List<Resume>?, change: Change): List<Resume>? {
    if (!change.kind.startsWith("resume.")) return value
    val rows = value ?: emptyList()
    created(change)?.let { new -> return listOf(new) + rows.filterNot { it.id == new.id || it.id == change.newId } }
    val id = change.id("resumes") ?: return value
    if (value == null) return null
    if (change.kind == "resume.remove") return rows.filterNot { it.id == id }
    return rows.map { if (it.id == id) edited(it, change) else it }.sortedByDescending { it.updatedAt }
}

internal fun reduceResume(value: ResumeFull?, change: Change, id: Long): ResumeFull? {
    if (value != null && change.kind == "library.remove") {
        val kind = if (change.path.startsWith(Kind.Experience.path)) Kind.Experience else Kind.Education
        val gone = change.id("${kind.wire}s")
        return if (value.selected.none { it.kind == kind && it.refId == gone }) value
        else value.copy(selected = value.selected.filterNot { it.kind == kind && it.refId == gone })
    }
    if (change.newId == id) return created(change)?.let { ResumeFull(it, change.args.part<List<Selected>>("items").orEmpty()) }
    if (value == null || change.id("resumes") != id) return value
    return when (change.kind) {
        "resume.settings" -> value.copy(resume = edited(value.resume, change))
        "resume.items" -> value.copy(
            resume = edited(value.resume, change),
            selected = (change.body?.get("items"))?.let { read<List<Selected>>(it) } ?: value.selected,
        )
        else -> value
    }
}
