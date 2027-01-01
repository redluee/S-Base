package nl.sbase.minor

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import nl.sbase.core.net.Omit
import nl.sbase.core.net.body
import nl.sbase.core.store.int
import nl.sbase.core.store.string
import nl.sbase.core.ui.Dates

// The file format of backend/src/modules/minor/minor-transfer.ts and minor-import-parse.ts, and the reading of
// frontend/src/app/minor/sprints/sprint-import-data.ts.

private val PrettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

fun pretty(element: JsonElement): String = PrettyJson.encodeToString(JsonElement.serializer(), element)

private fun Any?.orOmit(): Any = if (this is String && isEmpty()) Omit else this ?: Omit

private fun criteriaJson(story: Story, type: String) =
    story.criteriaOf(type).map { mapOf("text" to it.text, "isCompleted" to it.isCompleted, "indent" to it.indent) }

private fun evidenceJson(story: Story) = story.evidence.map { mapOf("type" to it.type, "title" to it.title, "url" to it.url) }

/** One story, for the clipboard. */
fun storyJson(story: Story): JsonObject = body(
    "storyTypeCode" to story.storyTypeCode, "storyNumber" to story.storyNumber.orOmit(), "title" to story.title,
    "asA" to story.asA.orOmit(), "iWant" to story.iWant.orOmit(), "soThat" to story.soThat.orOmit(),
    "learningOutcomes" to story.learningOutcomes, "status" to story.status.key,
    "acceptanceCriteria" to criteriaJson(story, ACCEPTANCE), "qualityCriteria" to criteriaJson(story, QUALITY), "evidence" to evidenceJson(story),
)

/** The same as `GET /minor/sprints/:id/export`. */
fun sprintJson(sprint: SprintFull): JsonObject = body(
    "version" to 1, "sprintNumber" to sprint.sprintNumber, "name" to sprint.name, "startDate" to sprint.startDate, "endDate" to sprint.endDate,
    "durationDays" to sprint.durationDays, "showAndGrowDate" to sprint.showAndGrowDate, "extendedDays" to sprint.extendedDays,
    "extensionReason" to sprint.extensionReason, "status" to sprint.status.key,
    "stories" to sprint.stories.map { story ->
        body(
            "storyTypeCode" to story.storyTypeCode, "storyNumber" to story.storyNumber.orOmit(), "title" to story.title,
            "asA" to story.asA.orOmit(), "iWant" to story.iWant.orOmit(), "soThat" to story.soThat.orOmit(),
            "learningOutcomes" to story.learningOutcomes, "status" to story.status.key, "orderIndex" to story.orderIndex,
            "presentationData" to story.presentationData.orOmit(),
            "acceptanceCriteria" to criteriaJson(story, ACCEPTANCE), "qualityCriteria" to criteriaJson(story, QUALITY),
            "evidence" to evidenceJson(story),
        )
    },
    "feedback" to sprint.feedback.map {
        mapOf("date" to it.date, "fromWhom" to it.fromWhom, "feedback" to it.feedback, "action" to it.action, "orderIndex" to it.orderIndex)
    },
    "selfEvaluations" to sprint.selfEvaluations.map {
        mapOf("learningOutcome" to it.learningOutcome, "level" to it.level, "argumentation" to it.argumentation?.ifEmpty { null })
    },
    "teacherAssessments" to sprint.teacherAssessments.map {
        mapOf(
            "learningOutcome" to it.learningOutcome, "assessment" to it.assessment, "notes" to it.notes?.ifEmpty { null },
            "evaluatedAt" to it.evaluatedAt?.ifEmpty { null },
        )
    },
    "reflection" to sprint.reflection?.let {
        mapOf(
            "date" to it.date, "whatLearned" to it.whatLearned?.ifEmpty { null }, "whatRetained" to it.whatRetained?.ifEmpty { null },
            "whatChange" to it.whatChange?.ifEmpty { null },
        )
    },
)

/** A story to make: what the server needs, without ids. */
@Serializable
data class StoryInput(
    val type: String = "US",
    val number: String? = null,
    val title: String = "",
    val asA: String? = null,
    val iWant: String? = null,
    val soThat: String? = null,
    val learningOutcomes: List<Int> = emptyList(),
    val status: StoryStatus = StoryStatus.Todo,
    val orderIndex: Int? = null,
    val presentationData: JsonObject? = null,
    val acceptance: List<CriterionInput> = emptyList(),
    val quality: List<CriterionInput> = emptyList(),
    val evidence: List<EvidenceInput> = emptyList(),
)

@Serializable
data class CriterionInput(val text: String = "", val isCompleted: Boolean = false, val indent: Int = 0)
@Serializable
data class EvidenceInput(val type: String = "link", val title: String = "", val url: String = "")

private fun JsonObject.first(vararg names: String): JsonElement? = names.firstNotNullOfOrNull { name -> this[name]?.takeIf { it != JsonNull } }

private fun JsonElement?.asText(): String = when (this) {
    null, JsonNull -> ""
    is JsonPrimitive -> if (isString) content.trim() else content.removeSuffix(".0")
    else -> ""
}

private fun JsonElement?.isTrue(): Boolean = when (this) {
    null, JsonNull -> false
    is JsonPrimitive -> if (isString) content.isNotEmpty() else content != "false" && doubleOrNull != 0.0
    else -> true
}

private fun JsonElement?.objects(): List<JsonObject> = (this as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

private fun outcomes(raw: JsonElement?): List<Int> =
    (if (raw is JsonArray) raw else listOfNotNull(raw)).mapNotNull { it.asText().toDoubleOrNull()?.toInt() }.filter { it in 1..5 }

private fun criterion(item: JsonElement): CriterionInput? = when (item) {
    is JsonObject -> CriterionInput(item.first("text", "title").asText(), item["isCompleted"].isTrue(), if (item["indent"].isTrue()) 1 else 0)
    is JsonPrimitive -> if (item.isString) CriterionInput(item.content.trim()) else null
    else -> null
}?.takeIf { it.text.isNotEmpty() }

private fun criteria(raw: JsonElement?) = (raw as? JsonArray)?.mapNotNull(::criterion).orEmpty()

/** Null when this is no story with a title. */
fun readStory(raw: JsonElement?): StoryInput? {
    val data = raw as? JsonObject ?: return null
    val title = data.first("title", "name").asText().ifEmpty { return null }
    val (quality, acceptance) = data["criteria"].objects().partition { it.string("type") == QUALITY }
    fun text(vararg names: String) = data.first(*names)?.asText()
    return StoryInput(
        type = (text("storyTypeCode", "type", "storyType") ?: "US").uppercase().ifEmpty { "US" },
        number = text("storyNumber")?.ifEmpty { null },
        title = title,
        asA = text("asA", "as_a", "role")?.ifEmpty { null },
        iWant = text("iWant", "i_want", "want")?.ifEmpty { null },
        soThat = text("soThat", "so_that", "purpose")?.ifEmpty { null },
        learningOutcomes = outcomes(data.first("learningOutcomes", "learning_outcomes", "lus", "lu")),
        status = StoryStatus.entries.firstOrNull { it.key == data["status"].asText() } ?: StoryStatus.Todo,
        orderIndex = data["orderIndex"].number()?.toInt(),
        presentationData = data["presentationData"] as? JsonObject,
        acceptance = criteria(data.first("acceptanceCriteria", "acceptance_criteria")) + acceptance.mapNotNull(::criterion),
        quality = criteria(data.first("qualityCriteria", "quality_criteria")) + quality.mapNotNull(::criterion),
        evidence = data.first("evidence", "evidenceList").objects().mapNotNull { item ->
            val type = item["type"].asText()
            EvidenceInput(type.takeIf { it in EVIDENCE_TYPES } ?: "link", item["title"].asText(), item["url"].asText())
                .takeIf { it.title.isNotEmpty() && it.url.isNotEmpty() }
        },
    )
}

sealed interface ImportFile {
    data object Invalid : ImportFile
    data object SingleStory : ImportFile
    data class Sprints(val sprints: List<ImportSprint>) : ImportFile
}

/** A sprint of a file: [data] as it was, for the server, and what the app shows of it. */
data class ImportSprint(val data: JsonObject, val number: String, val name: String) {
    val sprint get() = data["sprint"] as? JsonObject ?: data
}

private val SPRINT_KEYS = listOf(
    "sprintNumber", "name", "startDate", "endDate", "stories", "feedback", "selfEvaluations", "teacherAssessments", "reflection",
)

/** One exported sprint, or the list that the archive export writes. */
fun readImportFile(text: String): ImportFile {
    val parsed = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return ImportFile.Invalid
    val items = parsed as? JsonArray ?: listOf(parsed)
    if (items.isEmpty() || items.any { it !is JsonObject }) return ImportFile.Invalid
    val objects = items.filterIsInstance<JsonObject>()
    if (objects.any { it["storyTypeCode"].isTrue() && !it["stories"].isTrue() && !it["sprintNumber"].isTrue() }) return ImportFile.SingleStory
    return ImportFile.Sprints(objects.map { data ->
        val sprint = data["sprint"] as? JsonObject ?: data
        val number = sprint["sprintNumber"].asText()
        ImportSprint(data, number, sprint["name"].asText().ifEmpty { number })
    })
}

/** The key of why the server would refuse this sprint, or null. */
fun importProblem(file: ImportSprint): String? = when {
    SPRINT_KEYS.none { file.sprint[it].let { value -> value != null && value != JsonNull } } -> "minor.importNoSprint"
    listOf("startDate", "endDate", "showAndGrowDate").any { file.sprint[it].isTrue() && Dates.day(file.sprint[it].asText()) == null } -> "minor.invalidDate"
    (file.sprint["durationDays"].number() ?: 1.0).let { it > MAX_SPRINT_DAYS || it % 1.0 != 0.0 } -> "minor.invalidDuration"
    else -> null
}

/** What an import adds or replaces, with everything the server would work out. */
data class SprintInput(
    val head: Sprint,
    val stories: List<StoryInput>,
    val feedback: List<Feedback>,
    val evaluations: List<SelfEvaluation>,
    val assessments: List<TeacherAssessment>,
    val reflection: Reflection?,
)

/** [existing] is the sprint to overwrite, or null for a new one. */
fun readSprint(file: ImportSprint, number: String, name: String, existing: Sprint?, vacations: List<Vacation>, today: LocalDate = Dates.today()): SprintInput {
    val data = file.sprint
    fun day(field: String) = data[field].asText().ifEmpty { null }?.let(Dates::day)
    fun text(from: JsonObject, field: String) = from[field].asText()
    val start = day("startDate") ?: existing?.startDate?.let(Dates::day) ?: today
    val duration = data["durationDays"].number()?.toInt()?.takeIf { it > 0 } ?: existing?.durationDays ?: DEFAULT_SPRINT_DAYS
    val dates = sprintDates(start, duration, vacations) ?: sprintDates(start, DEFAULT_SPRINT_DAYS, vacations)!!
    val end = day("endDate")?.let(::iso) ?: dates.endDate
    val reason = data["extensionReason"]
    return SprintInput(
        head = Sprint(
            id = existing?.id ?: 0, sprintNumber = number, name = name, startDate = iso(start), endDate = end, durationDays = duration,
            showAndGrowDate = day("showAndGrowDate")?.let(::iso) ?: dates.showAndGrowDate,
            extendedDays = data["extendedDays"].number()?.toInt() ?: dates.extendedDays,
            extensionReason = if (reason == null) dates.extensionReason else data.string("extensionReason"),
            status = sprintStatus(iso(start), end, iso(today)),
        ),
        stories = (data["stories"] as? JsonArray).orEmpty().mapIndexedNotNull { index, raw ->
            readStory(raw)?.let { it.copy(orderIndex = it.orderIndex ?: (index + 1)) }
        },
        feedback = (data["feedback"] as? JsonArray).orEmpty().mapIndexedNotNull { index, raw ->
            val item = raw as? JsonObject ?: return@mapIndexedNotNull null
            val from = item.first("fromWhom", "from_whom").asText()
            val entry = Feedback(0, text(item, "date").ifEmpty { iso(today) }, from, text(item, "feedback"), text(item, "action"), item.int("orderIndex") ?: (index + 1))
            entry.takeIf { from.isNotEmpty() && (it.feedback.isNotEmpty() || it.action.isNotEmpty()) }
        },
        evaluations = data["selfEvaluations"].objects().mapNotNull { item ->
            val outcome = item["learningOutcome"].number()?.toInt()?.takeIf { it in 1..5 } ?: return@mapNotNull null
            SelfEvaluation(0, outcome, item.string("level")?.takeIf { it in SELF_LEVELS } ?: NOT_RATED, item.string("argumentation").orEmpty())
        },
        assessments = data["teacherAssessments"].objects().mapNotNull { item ->
            val outcome = item["learningOutcome"].number()?.toInt()?.takeIf { it in 1..5 } ?: return@mapNotNull null
            TeacherAssessment(
                0, outcome, item.string("assessment")?.takeIf { it in TEACHER_LEVELS } ?: NOT_RATED, item.string("notes").orEmpty(),
                item.string("evaluatedAt")?.ifEmpty { null },
            )
        },
        reflection = (data["reflection"] as? JsonObject)?.let {
            Reflection(
                0, it.string("date")?.ifEmpty { null } ?: iso(today), it.string("whatLearned").orEmpty(), it.string("whatRetained").orEmpty(),
                it.string("whatChange").orEmpty(),
            )
        },
    )
}
