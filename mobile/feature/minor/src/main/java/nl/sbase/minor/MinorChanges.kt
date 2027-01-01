package nl.sbase.minor

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.Omit
import nl.sbase.core.net.body
import nl.sbase.core.net.encode
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t

/** Everything the user can do in the Minor Tracker, as changes for `Store.submit`. */
object MinorChanges {
    const val MODULE = "minor"

    const val SPRINT_CREATE = "sprint.create"
    const val SPRINT_UPDATE = "sprint.update"
    const val SPRINT_DELETE = "sprint.delete"
    const val SPRINT_IMPORT = "sprint.import"
    const val STORY_CREATE = "story.create"
    const val STORY_UPDATE = "story.update"
    const val STORY_DELETE = "story.delete"
    const val STORY_REORDER = "story.reorder"
    const val CRITERION_TOGGLE = "criterion.toggle"
    const val EVALUATION_SAVE = "evaluation.save"
    const val EVALUATION_AUTO = "evaluation.auto"
    const val ASSESSMENT_SAVE = "assessment.save"
    const val REFLECTION_SAVE = "reflection.save"
    const val FEEDBACK_CREATE = "feedback.create"
    const val FEEDBACK_UPDATE = "feedback.update"
    const val FEEDBACK_DELETE = "feedback.delete"
    const val VACATION_CREATE = "vacation.create"
    const val VACATION_UPDATE = "vacation.update"
    const val VACATION_DELETE = "vacation.delete"
    const val TYPE_CREATE = "storyType.create"
    const val TYPE_UPDATE = "storyType.update"
    const val TYPE_DELETE = "storyType.delete"
    const val PEER_CREATE = "peerHelp.create"
    const val PEER_UPDATE = "peerHelp.update"
    const val PEER_DELETE = "peerHelp.delete"
    const val SETTINGS_SAVE = "settings.save"
    const val UPLOAD = "upload"

    private fun change(
        kind: String,
        method: String,
        path: String,
        label: String,
        body: JsonObject? = null,
        args: JsonObject? = null,
        newId: Long? = null,
        learn: Map<String, String> = emptyMap(),
        merge: String? = null,
        gone: String? = null,
        file: LocalFile? = null,
    ) = Change(
        MODULE, kind, method, "/minor$path", body, args, newId, learn = learn, merge = merge, file = file,
        settledBy = listOfNotNull(gone), label = label,
    )

    private fun adding(name: String) = t("minor.change.create", "name" to name)
    private fun editing(name: String) = t("minor.change.update", "name" to name)
    private fun removing(name: String) = t("minor.change.delete", "name" to name)

    /** [sprint] holds the dates that follow from the start, the length and the vacations. */
    fun createSprint(sprint: Sprint): Change {
        val id = Ids.next()
        return change(
            SPRINT_CREATE, "POST", "/sprints", adding(sprint.name), sprintBody(sprint),
            body("sprint" to Sprint.serializer().encode(sprint.copy(id = id))), newId = id,
        )
    }

    fun updateSprint(sprint: Sprint) = change(
        SPRINT_UPDATE, "PUT", "/sprints/${sprint.id}", editing(sprint.name), sprintBody(sprint),
        body("sprint" to Sprint.serializer().encode(sprint)),
    )

    private fun sprintBody(sprint: Sprint) = body(
        "sprintNumber" to sprint.sprintNumber, "name" to sprint.name, "startDate" to sprint.startDate, "durationDays" to sprint.durationDays,
    )

    fun deleteSprint(sprint: SprintInfo) =
        change(SPRINT_DELETE, "DELETE", "/sprints/${sprint.id}", removing(sprint.name), gone = "minor.sprintNotFound")

    /** A new sprint from [file], with a [number] and [name] that are still free. */
    fun importNew(file: ImportSprint, number: String, name: String, vacations: List<Vacation>): Change {
        val id = Ids.next()
        val result = imported(readSprint(file, number, name, null, vacations), emptySprint(Sprint(id)), id)
        return change(
            SPRINT_IMPORT, "POST", "/sprints/import", adding(name), fields(file, number, name),
            body("result" to SprintFull.serializer().encode(result)), newId = id, learn = learnIds(result),
        )
    }

    /** Puts [file] into [sprint]: over what is there, or next to it. */
    fun importInto(sprint: SprintFull, file: ImportSprint, overwrite: Boolean, vacations: List<Vacation>): Change {
        val input = readSprint(file, file.number.ifEmpty { sprint.sprintNumber }, file.name.takeIf { it != file.number }.orEmpty().ifEmpty { sprint.name }, sprint.head, vacations)
        val result = if (overwrite) {
            imported(input, sprint.copy(stories = emptyList(), feedback = emptyList()), sprint.id)
        } else {
            imported(input.copy(head = sprint.head), sprint, sprint.id)
        }
        return change(
            SPRINT_IMPORT, "POST", "/sprints/${sprint.id}/import", t("minor.change.import", "name" to sprint.name),
            JsonObject(file.data + body("overwrite" to overwrite)), body("result" to SprintFull.serializer().encode(result)), learn = learnIds(result),
        )
    }

    private fun fields(file: ImportSprint, number: String, name: String) =
        JsonObject(file.data - "targetSprintId" + body("customSprintNumber" to number, "customName" to name))

    /** Places in the answer where the real ids are, for everything that [result] gave a temporary one. */
    private fun learnIds(result: SprintFull): Map<String, String> = buildMap {
        fun learn(id: Long, field: String) {
            if (Ids.isTemporary(id)) put(id.toString(), field)
        }
        result.stories.forEachIndexed { at, story ->
            learn(story.id, "stories.$at.id")
            story.criteria.forEachIndexed { index, item -> learn(item.id, "stories.$at.criteria.$index.id") }
            story.evidence.forEachIndexed { index, item -> learn(item.id, "stories.$at.evidence.$index.id") }
        }
        result.feedback.forEachIndexed { at, item -> learn(item.id, "feedback.$at.id") }
    }

    fun createStory(sprintId: Long?, input: StoryInput): Change {
        val story = input.toStory(Ids.next(), sprintId)
        return change(
            STORY_CREATE, "POST", if (sprintId == null) "/stories" else "/sprints/$sprintId/stories", adding(story.title),
            JsonObject(storyBody(input) + body("orderIndex" to (input.orderIndex ?: Omit), "presentationData" to (input.presentationData ?: Omit)) +
                if (sprintId == null) body("sprintId" to null) else emptyMap()),
            body("story" to Story.serializer().encode(story)), newId = story.id,
            learn = childIds(story.criteria, story.evidence),
        )
    }

    /** All fields of the story form. */
    fun saveStory(story: Story, input: StoryInput): Change {
        // The server answers with criteria in the order of their place, not of their type.
        val next = input.toStory(story.id, story.sprintId).let { it.copy(criteria = it.criteria.sortedBy(Criterion::orderIndex)) }
        return change(
            STORY_UPDATE, "PUT", "/stories/${story.id}", editing(next.title), storyBody(input),
            body(
                "story" to Story.serializer().encode(story),
                "criteria" to ListSerializer(Criterion.serializer()).encode(next.criteria),
                "evidence" to ListSerializer(Evidence.serializer()).encode(next.evidence),
            ),
            learn = childIds(next.criteria, next.evidence),
        )
    }

    /** [fields]: status, presentationData, sprintId, orderIndex. */
    private fun patchStory(story: Story, merge: String?, vararg fields: Pair<String, Any?>) = change(
        STORY_UPDATE, "PUT", "/stories/${story.id}", editing(story.title), body(*fields),
        body("story" to Story.serializer().encode(story)), merge = merge,
    )

    fun setStatus(story: Story, status: StoryStatus) = patchStory(story, "status:${story.id}", "status" to status.key)
    fun setPresentation(story: Story, data: JsonObject) = patchStory(story, "slide:${story.id}", "presentationData" to data)

    /** To another sprint, or to the concepts. It comes after the stories that are there. */
    fun moveStory(story: Story, sprintId: Long?, others: List<Story>) = patchStory(
        story, null, "sprintId" to sprintId, "orderIndex" to if (sprintId == null) 0 else (others.maxOfOrNull { it.orderIndex } ?: 0) + 1,
    )

    fun deleteStory(story: Story) = change(STORY_DELETE, "DELETE", "/stories/${story.id}", removing(story.title), gone = "minor.storyNotFound")

    fun reorderStories(sprintId: Long, ids: List<Long>) = change(
        STORY_REORDER, "PUT", "/sprints/$sprintId/stories/reorder", t("minor.change.order"), body("storyIds" to ids), merge = "order:$sprintId",
    )

    fun toggleCriterion(criterion: Criterion, done: Boolean) = change(
        CRITERION_TOGGLE, "PATCH", "/criteria/${criterion.id}/toggle", editing(criterion.text), body("isCompleted" to done),
        merge = "criterion:${criterion.id}", gone = "minor.criterionNotFound",
    )

    private fun outcome(number: Int) = editing("LU $number")

    fun saveEvaluation(sprintId: Long, item: SelfEvaluation) = change(
        EVALUATION_SAVE, "PUT", "/sprints/$sprintId/self-evaluations", outcome(item.learningOutcome),
        body("evaluations" to listOf(mapOf("learningOutcome" to item.learningOutcome, "level" to item.level, "argumentation" to item.argumentation.orEmpty()))),
        merge = "evaluation:$sprintId:${item.learningOutcome}",
    )

    fun fillEvaluations(sprint: SprintFull) =
        change(EVALUATION_AUTO, "POST", "/sprints/${sprint.id}/self-evaluations/auto", editing(t("Zelfevaluatie & Docentbeoordeling")))

    fun saveAssessment(sprintId: Long, item: TeacherAssessment) = change(
        ASSESSMENT_SAVE, "PUT", "/sprints/$sprintId/teacher-assessments", outcome(item.learningOutcome),
        body("assessments" to listOf(mapOf("learningOutcome" to item.learningOutcome, "assessment" to item.assessment, "notes" to item.notes.orEmpty()))),
        merge = "assessment:$sprintId:${item.learningOutcome}",
    )

    /** [fields]: date, whatLearned, whatRetained, whatChange. */
    fun saveReflection(sprintId: Long, vararg fields: Pair<String, String>) = change(
        REFLECTION_SAVE, "PUT", "/sprints/$sprintId/reflection", editing(t("Sprintreflectie")), body(*fields), merge = "reflection:$sprintId",
    )

    private fun feedbackBody(item: Feedback) =
        body("date" to item.date, "fromWhom" to item.fromWhom, "feedback" to item.feedback, "action" to item.action)

    fun createFeedback(sprintId: Long, item: Feedback) =
        change(FEEDBACK_CREATE, "POST", "/sprints/$sprintId/feedback", adding(item.fromWhom), feedbackBody(item), newId = Ids.next())

    fun updateFeedback(item: Feedback) = change(FEEDBACK_UPDATE, "PUT", "/feedback/${item.id}", editing(item.fromWhom), feedbackBody(item))
    fun deleteFeedback(item: Feedback) =
        change(FEEDBACK_DELETE, "DELETE", "/feedback/${item.id}", removing(item.fromWhom), gone = "minor.feedbackNotFound")

    private fun vacationBody(item: Vacation) = body("name" to item.name, "startDate" to item.startDate, "endDate" to item.endDate)

    fun createVacation(item: Vacation) = change(VACATION_CREATE, "POST", "/vacations", adding(item.name), vacationBody(item), newId = Ids.next())
    fun updateVacation(item: Vacation) = change(VACATION_UPDATE, "PUT", "/vacations/${item.id}", editing(item.name), vacationBody(item))
    fun deleteVacation(item: Vacation) =
        change(VACATION_DELETE, "DELETE", "/vacations/${item.id}", removing(item.name), gone = "minor.vacationNotFound")

    private fun typeBody(type: StoryType) = body(
        "code" to type.code, "name" to type.name, "description" to type.description, "color" to type.color,
        "defaultQualityCriteria" to type.defaultQualityCriteria.map { mapOf("text" to it.text, "indent" to it.indent) },
    )

    fun createType(type: StoryType) = change(TYPE_CREATE, "POST", "/story-types", adding(type.name), typeBody(type), newId = Ids.next())

    /** A standard type gets a row, and so an id, when it is changed for the first time. */
    fun updateType(type: StoryType) = change(
        TYPE_UPDATE, "PUT", "/story-types/${type.id}", editing(type.name), typeBody(type),
        newId = if (isStandardId(type.id)) Ids.next() else null,
    )

    /** A standard type goes back to how it was. */
    fun deleteType(type: StoryType) =
        change(TYPE_DELETE, "DELETE", "/story-types/${type.id}", removing(type.name), args = body("code" to type.code), gone = "minor.storyTypeNotFound")

    private fun peerBody(item: PeerHelp) = body(
        "sprintId" to item.sprintId, "date" to item.date, "peerName" to item.peerName, "description" to item.description, "links" to item.links,
    )

    fun createPeerHelp(item: PeerHelp) = change(PEER_CREATE, "POST", "/peer-help", adding(item.peerName), peerBody(item), newId = Ids.next())
    fun updatePeerHelp(item: PeerHelp) = change(PEER_UPDATE, "PUT", "/peer-help/${item.id}", editing(item.peerName), peerBody(item))
    fun deletePeerHelp(item: PeerHelp) =
        change(PEER_DELETE, "DELETE", "/peer-help/${item.id}", removing(item.peerName), gone = "minor.peerHelpNotFound")

    /** [fields]: portfolioUrl, lastName. */
    fun saveSettings(vararg fields: Pair<String, String?>) =
        change(SETTINGS_SAVE, "PUT", "/settings", editing(t("Exportgegevens")), body(*fields), merge = "settings")

    /** Submit this before the change that uses `file.url`. */
    fun upload(file: LocalFile) = change(UPLOAD, "POST", "/upload", adding(file.name), file = file)
}

/** Ids -1, -2 and -3 stand for standard story types that were never changed. */
fun isStandardId(id: Long) = id <= 0 && !Ids.isTemporary(id)

private fun childIds(criteria: List<Criterion>, evidence: List<Evidence>): Map<String, String> = buildMap {
    criteria.forEachIndexed { index, item -> put(item.id.toString(), "criteria.$index.id") }
    evidence.forEachIndexed { index, item -> put(item.id.toString(), "evidence.$index.id") }
}

private fun storyBody(input: StoryInput): JsonObject {
    fun list(items: List<CriterionInput>) = items.filter { it.text.isNotBlank() }
        .map { mapOf("text" to it.text.trim(), "isCompleted" to it.isCompleted, "indent" to it.indent) }
    return body(
        "storyTypeCode" to input.type, "storyNumber" to input.number, "title" to input.title, "asA" to input.asA, "iWant" to input.iWant,
        "soThat" to input.soThat, "learningOutcomes" to input.learningOutcomes, "status" to input.status.key,
        "acceptanceCriteria" to list(input.acceptance), "qualityCriteria" to list(input.quality),
        "evidence" to input.evidence.usable().map { mapOf("type" to it.type, "title" to it.title, "url" to it.url) },
    )
}

private fun List<EvidenceInput>.usable() =
    map { it.copy(title = it.title.trim(), url = it.url.trim()) }.filter { it.title.isNotEmpty() && it.url.isNotEmpty() }

/** The story as the server will make it, with temporary ids for its parts. */
fun StoryInput.toStory(id: Long, sprintId: Long?): Story {
    fun list(type: String, items: List<CriterionInput>) = items.filter { it.text.isNotBlank() }.mapIndexed { index, item ->
        Criterion(Ids.next(), type, index + 1, if (item.indent > 0) 1 else 0, item.text.trim(), item.isCompleted)
    }
    return Story(
        id, sprintId, type.trim().uppercase().ifEmpty { "US" }, number?.trim()?.ifEmpty { null }, title.trim(), asA?.trim()?.ifEmpty { null },
        iWant?.trim()?.ifEmpty { null }, soThat?.trim()?.ifEmpty { null }, learningOutcomes, status, orderIndex ?: 0, presentationData,
        list(ACCEPTANCE, acceptance) + list(QUALITY, quality),
        evidence.usable().map { Evidence(Ids.next(), it.type, it.title, it.url) },
    )
}

/** A story as input for the form, or for putting back what was deleted. */
fun Story.toInput() = StoryInput(
    storyTypeCode, storyNumber, title, asA, iWant, soThat, learningOutcomes, status, orderIndex, presentationData,
    criteriaOf(ACCEPTANCE).map { CriterionInput(it.text, it.isCompleted, it.indent) },
    criteriaOf(QUALITY).map { CriterionInput(it.text, it.isCompleted, it.indent) },
    evidence.map { EvidenceInput(it.type, it.title, it.url) },
)

fun emptySprint(head: Sprint) = SprintFull(0).with(head).copy(
    selfEvaluations = LEARNING_OUTCOMES.map { SelfEvaluation(0, it, NOT_RATED, "") },
    teacherAssessments = LEARNING_OUTCOMES.map { TeacherAssessment(0, it, NOT_RATED, "") },
    reflection = Reflection(0, iso(), "", "", ""),
)

/** [input] on top of [base], in the order in which the server answers. */
private fun imported(input: SprintInput, base: SprintFull, id: Long): SprintFull {
    val added = input.stories.map { story -> story.toStory(Ids.next(), id).let { it.copy(criteria = it.criteria.sortedBy(Criterion::orderIndex)) } }
    val marked = added.filter { it.status == StoryStatus.Done }.fold(base.selfEvaluations) { all, story -> all.marked(story.learningOutcomes) }
    return base.with(input.head.copy(id = id)).copy(
        stories = (base.stories + added).sortedBy { it.orderIndex },
        feedback = (base.feedback + input.feedback.map { it.copy(id = Ids.next()) }).sortedWith(FEEDBACK_ORDER),
        selfEvaluations = input.evaluations.fold(marked) { all, item -> all.with(item) },
        teacherAssessments = input.assessments.fold(base.teacherAssessments) { all, item -> all.with(item) },
        reflection = input.reflection ?: base.reflection,
    )
}
