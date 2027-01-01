package nl.sbase.minor

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.Store
import nl.sbase.core.store.doc
import nl.sbase.core.store.int
import nl.sbase.core.store.long
import nl.sbase.core.store.bool
import nl.sbase.core.store.string

/** What the phone keeps of the Minor Tracker. */
object MinorDocs {
    val sprints = doc<List<Sprint>>("/minor/sprints", MinorChanges.MODULE, reduce = ::reduceSprints)
    fun sprint(id: Long) = doc<SprintFull>("/minor/sprints/$id", MinorChanges.MODULE) { value, change -> reduceSprint(id, value, change) }
    val stories = doc<List<Story>>("/minor/stories", MinorChanges.MODULE, reduce = ::reduceStories)
    val vacations = doc<List<Vacation>>("/minor/vacations", MinorChanges.MODULE, reduce = ::reduceVacations)
    val types = doc<List<StoryType>>("/minor/story-types", MinorChanges.MODULE, reduce = ::reduceTypes)
    val peerHelp = doc<List<PeerHelp>>("/minor/peer-help", MinorChanges.MODULE, reduce = ::reducePeerHelp)
    val settings = doc<Settings>("/minor/settings", MinorChanges.MODULE, reduce = ::reduceSettings)
    /** Only until all sprints are on the phone; then [dashboardStats] works it out, with unsent changes. */
    val dashboard = doc<DashboardStats>("/minor/dashboard", MinorChanges.MODULE)

    val all: List<Doc<*>> = listOf(sprints, stories, vacations, types, peerHelp, settings, dashboard)

    suspend fun missingSprints(store: Store): List<Doc<*>> =
        store.peek(sprints).orEmpty().filterNot { Ids.isTemporary(it.id) }.map { sprint(it.id) }.filter { store.peek(it) == null }
}

private fun <T> JsonElement?.read(serializer: KSerializer<T>): T? =
    if (this == null) null else runCatching { AppJson.decodeFromJsonElement(serializer, this) }.getOrNull()

private fun <T> Change.answered(serializer: KSerializer<T>): T? = answer.read(serializer)
private fun <T> Change.arg(name: String, serializer: KSerializer<T>): T? = args?.get(name).read(serializer)

/** New rows come last until their real id is known, as they will afterwards. */
private fun rank(id: Long?) = when {
    id == null -> 0
    Ids.isTemporary(id) -> Long.MAX_VALUE / 2 - id / 2
    else -> id
}

private val SPRINT_ORDER = compareBy<Sprint>({ it.startDate }, { rank(it.id) })
private val IN_SPRINT = compareBy<Story>({ it.orderIndex }, { rank(it.id) })
private val STORY_ORDER = compareBy<Story>({ rank(it.sprintId) }, { it.orderIndex }, { rank(it.id) })
internal val FEEDBACK_ORDER = compareBy<Feedback>({ it.orderIndex }, { it.date }, { rank(it.id) })

private fun sprintOf(change: Change): Sprint? = when (change.kind) {
    MinorChanges.SPRINT_CREATE, MinorChanges.SPRINT_UPDATE -> change.answered(Sprint.serializer()) ?: change.arg("sprint", Sprint.serializer())
    MinorChanges.SPRINT_IMPORT -> importOf(change)?.head
    else -> null
}?.let { sprint -> change.newId?.let { sprint.copy(id = it) } ?: sprint }

private fun importOf(change: Change): SprintFull? = change.answered(SprintFull.serializer())
    ?: change.arg("result", SprintFull.serializer())

internal fun reduceSprints(value: List<Sprint>?, change: Change): List<Sprint>? {
    val sprints = value ?: return null
    if (change.kind == MinorChanges.SPRINT_DELETE) return sprints.filterNot { it.id == change.id("sprints") }
    val sprint = sprintOf(change) ?: return sprints
    return (sprints.filterNot { it.id == sprint.id } + sprint).sortedWith(SPRINT_ORDER)
}

internal fun reduceSprint(id: Long, value: SprintFull?, change: Change): SprintFull? {
    if (change.kind == MinorChanges.SPRINT_IMPORT) {
        val result = importOf(change) ?: return value
        return if (result.id == id || change.newId == id) result.copy(id = id) else value
    }
    if (change.kind == MinorChanges.SPRINT_CREATE && change.newId == id) return sprintOf(change)?.let(::emptySprint)
    val sprint = value ?: return null
    val mine = change.id("sprints") == id
    return when (change.kind) {
        MinorChanges.SPRINT_UPDATE -> if (mine) sprintOf(change)?.let(sprint::with) ?: sprint else sprint
        MinorChanges.SPRINT_DELETE -> if (mine) null else sprint
        MinorChanges.STORY_CREATE, MinorChanges.STORY_UPDATE -> {
            val known = sprint.stories.firstOrNull { it.id == (change.newId ?: change.id("stories")) }
            val story = storyAfter(known, change, sprint.stories) ?: return sprint
            val others = sprint.stories.filterNot { it.id == story.id }
            if (story.sprintId != id) return sprint.copy(stories = others)
            val added = if (known?.status == StoryStatus.Done) story.learningOutcomes - known.learningOutcomes.toSet() else story.learningOutcomes
            sprint.copy(
                stories = (others + story).sortedWith(IN_SPRINT),
                selfEvaluations = if (story.status == StoryStatus.Done) sprint.selfEvaluations.marked(added) else sprint.selfEvaluations,
            )
        }
        MinorChanges.STORY_DELETE, MinorChanges.CRITERION_TOGGLE -> sprint.copy(stories = sprint.stories.after(change))
        MinorChanges.STORY_REORDER -> if (mine) sprint.copy(stories = sprint.stories.ordered(change).sortedWith(IN_SPRINT)) else sprint
        MinorChanges.EVALUATION_SAVE -> if (!mine) sprint else {
            val saved = change.answered(ListSerializer(SelfEvaluation.serializer()))
                ?: change.body?.get("evaluations").read(ListSerializer(SelfEvaluation.serializer())).orEmpty()
            sprint.copy(selfEvaluations = saved.fold(sprint.selfEvaluations) { all, item -> all.with(item) })
        }
        MinorChanges.EVALUATION_AUTO -> if (!mine) sprint else
            sprint.copy(selfEvaluations = change.answered(ListSerializer(SelfEvaluation.serializer())) ?: autoEvaluations(sprint))
        MinorChanges.ASSESSMENT_SAVE -> if (!mine) sprint else {
            val saved = change.answered(ListSerializer(TeacherAssessment.serializer()))
                ?: change.body?.get("assessments").read(ListSerializer(TeacherAssessment.serializer())).orEmpty()
            sprint.copy(teacherAssessments = saved.fold(sprint.teacherAssessments) { all, item -> all.with(item) })
        }
        MinorChanges.REFLECTION_SAVE -> if (!mine) sprint else {
            val before = sprint.reflection ?: Reflection(0, iso())
            val body = change.body ?: return sprint
            sprint.copy(
                reflection = change.answered(Reflection.serializer()) ?: before.copy(
                    date = body.string("date") ?: before.date, whatLearned = body.string("whatLearned") ?: before.whatLearned,
                    whatRetained = body.string("whatRetained") ?: before.whatRetained, whatChange = body.string("whatChange") ?: before.whatChange,
                ),
            )
        }
        MinorChanges.FEEDBACK_CREATE, MinorChanges.FEEDBACK_UPDATE -> {
            val target = change.newId ?: change.id("feedback") ?: return sprint
            val before = sprint.feedback.firstOrNull { it.id == target } ?: if (mine && change.newId != null) Feedback(target) else return sprint
            val after = change.answered(Feedback.serializer()) ?: change.body?.let {
                before.copy(
                    date = it.string("date").orEmpty(), fromWhom = it.string("fromWhom").orEmpty(), feedback = it.string("feedback").orEmpty(),
                    action = it.string("action").orEmpty(),
                )
            } ?: before
            sprint.copy(feedback = (sprint.feedback.filterNot { it.id == target } + after.copy(id = target)).sortedWith(FEEDBACK_ORDER))
        }
        MinorChanges.FEEDBACK_DELETE -> sprint.copy(feedback = sprint.feedback.filterNot { it.id == change.id("feedback") })
        else -> sprint
    }
}

internal fun List<SelfEvaluation>.with(item: SelfEvaluation): List<SelfEvaluation> {
    val before = firstOrNull { it.learningOutcome == item.learningOutcome }
    val after = item.copy(id = item.id.takeIf { it > 0 } ?: before?.id ?: 0, argumentation = item.argumentation ?: before?.argumentation)
    return (filterNot { it.learningOutcome == item.learningOutcome } + after).sortedBy { it.learningOutcome }
}

@JvmName("withAssessment")
internal fun List<TeacherAssessment>.with(item: TeacherAssessment): List<TeacherAssessment> {
    val before = firstOrNull { it.learningOutcome == item.learningOutcome }
    val after = item.copy(
        id = item.id.takeIf { it > 0 } ?: before?.id ?: 0, notes = item.notes ?: before?.notes,
        evaluatedAt = item.evaluatedAt ?: before?.evaluatedAt ?: if (item.id > 0) null else iso(),
    )
    return (filterNot { it.learningOutcome == item.learningOutcome } + after).sortedBy { it.learningOutcome }
}

/** A finished story makes its learning outcomes sufficient. */
internal fun List<SelfEvaluation>.marked(outcomes: List<Int>): List<SelfEvaluation> =
    outcomes.filter { it in LEARNING_OUTCOMES }.fold(this) { all, outcome ->
        all.with((all.firstOrNull { it.learningOutcome == outcome } ?: SelfEvaluation(0, outcome, NOT_RATED, "")).copy(level = "V"))
    }

/** The story of a create or update, or null when there is too little to show it. */
private fun storyAfter(known: Story?, change: Change, siblings: List<Story>): Story? {
    change.answered(Story.serializer())?.let { return it }
    val base = known ?: change.arg("story", Story.serializer()) ?: return null
    val body = change.body ?: return base
    if (change.kind == MinorChanges.STORY_CREATE) {
        val last = siblings.filter { it.sprintId == base.sprintId && it.id != base.id }.maxOfOrNull { it.orderIndex } ?: 0
        return base.copy(
            id = change.newId ?: base.id, sprintId = change.id("sprints") ?: base.sprintId,
            orderIndex = body.int("orderIndex") ?: if (base.sprintId == null) 0 else last + 1,
        )
    }
    fun text(name: String, before: String?) = if (name in body) body.string(name)?.trim()?.ifEmpty { null } else before
    return base.copy(
        sprintId = if ("sprintId" in body) body.long("sprintId") else base.sprintId,
        storyTypeCode = body.string("storyTypeCode")?.trim()?.uppercase() ?: base.storyTypeCode,
        storyNumber = text("storyNumber", base.storyNumber),
        title = body.string("title")?.trim() ?: base.title,
        asA = text("asA", base.asA), iWant = text("iWant", base.iWant), soThat = text("soThat", base.soThat),
        learningOutcomes = body["learningOutcomes"].read(ListSerializer(Int.serializerOf())) ?: base.learningOutcomes,
        status = StoryStatus.entries.firstOrNull { it.key == body.string("status") } ?: base.status,
        orderIndex = body.int("orderIndex") ?: base.orderIndex,
        presentationData = if ("presentationData" in body) body["presentationData"] as? JsonObject else base.presentationData,
        criteria = change.arg("criteria", ListSerializer(Criterion.serializer())) ?: base.criteria,
        evidence = change.arg("evidence", ListSerializer(Evidence.serializer())) ?: base.evidence,
    )
}

private fun Int.Companion.serializerOf(): KSerializer<Int> = kotlinx.serialization.serializer()

/** Changes that work the same on any list of stories. */
private fun List<Story>.after(change: Change): List<Story> = when (change.kind) {
    MinorChanges.STORY_DELETE -> filterNot { it.id == change.id("stories") }
    MinorChanges.CRITERION_TOGGLE -> {
        val id = change.id("criteria")
        val done = change.body?.bool("isCompleted") ?: false
        map { story ->
            if (story.criteria.none { it.id == id }) story
            else story.copy(criteria = story.criteria.map { if (it.id == id) it.copy(isCompleted = done) else it })
        }
    }
    else -> this
}

private fun List<Story>.ordered(change: Change): List<Story> {
    val sprint = change.id("sprints")
    val ids = change.body?.get("storyIds").read(ListSerializer(kotlinx.serialization.serializer<Long>())).orEmpty()
    return map { story ->
        val at = ids.indexOf(story.id)
        if (at < 0 || story.sprintId != sprint) story else story.copy(orderIndex = at + 1)
    }
}

internal fun reduceStories(value: List<Story>?, change: Change): List<Story>? {
    val stories = value ?: return null
    return when (change.kind) {
        MinorChanges.STORY_CREATE, MinorChanges.STORY_UPDATE -> {
            val story = storyAfter(stories.firstOrNull { it.id == (change.newId ?: change.id("stories")) }, change, stories) ?: return stories
            (stories.filterNot { it.id == story.id } + story).sortedWith(STORY_ORDER)
        }
        MinorChanges.STORY_REORDER -> stories.ordered(change).sortedWith(STORY_ORDER)
        MinorChanges.SPRINT_DELETE -> {
            val sprint = change.id("sprints")
            stories.map { if (it.sprintId == sprint) it.copy(sprintId = null) else it }.sortedWith(STORY_ORDER)
        }
        MinorChanges.SPRINT_IMPORT -> {
            val result = importOf(change) ?: return stories
            val sprint = change.newId ?: result.id
            (stories.filterNot { it.sprintId == sprint } + result.stories.map { it.copy(sprintId = sprint) }).sortedWith(STORY_ORDER)
        }
        else -> stories.after(change)
    }
}

internal fun reduceVacations(value: List<Vacation>?, change: Change): List<Vacation>? {
    val vacations = value ?: return null
    return when (change.kind) {
        MinorChanges.VACATION_CREATE, MinorChanges.VACATION_UPDATE -> {
            val id = change.newId ?: change.id("vacations") ?: return vacations
            val body = change.body ?: return vacations
            val item = Vacation(id, body.string("name").orEmpty().trim(), body.string("startDate").orEmpty(), body.string("endDate").orEmpty())
            (vacations.filterNot { it.id == id } + item).sortedWith(compareBy({ it.startDate }, { rank(it.id) }))
        }
        MinorChanges.VACATION_DELETE -> vacations.filterNot { it.id == change.id("vacations") }
        else -> vacations
    }
}

internal fun reduceTypes(value: List<StoryType>?, change: Change): List<StoryType>? {
    val types = value ?: return null
    return when (change.kind) {
        MinorChanges.TYPE_CREATE, MinorChanges.TYPE_UPDATE -> {
            val target = change.id("story-types")
            val before = types.firstOrNull { it.id == (target ?: change.newId) }
            val body = change.body ?: return types
            val type = change.answered(StoryType.serializer()) ?: StoryType(
                id = change.newId ?: target ?: return types,
                code = if (before?.isDefault == true) before.code else body.string("code").orEmpty().trim().uppercase(),
                name = body.string("name").orEmpty().trim(),
                description = body.string("description")?.trim()?.ifEmpty { null },
                color = body.string("color") ?: before?.color ?: "brand",
                isDefault = before?.isDefault ?: false,
                defaultQualityCriteria = body["defaultQualityCriteria"].read(ListSerializer(DefaultCriterion.serializer())).orEmpty()
                    .map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() },
            )
            if (before == null) types.filterNot { it.id == type.id } + type else types.map { if (it.id == before.id) type else it }
        }
        MinorChanges.TYPE_DELETE -> {
            val standard = DEFAULT_STORY_TYPES.firstOrNull { it.code == change.args?.string("code") }
            types.mapNotNull { if (it.id == change.id("story-types")) standard else it }
        }
        else -> types
    }
}

internal fun reducePeerHelp(value: List<PeerHelp>?, change: Change): List<PeerHelp>? {
    val entries = value ?: return null
    return when (change.kind) {
        MinorChanges.PEER_CREATE, MinorChanges.PEER_UPDATE -> {
            val id = change.newId ?: change.id("peer-help") ?: return entries
            val body = change.body ?: return entries
            val item = PeerHelp(
                id, body.long("sprintId"), body.string("date").orEmpty(), body.string("peerName").orEmpty().trim(),
                body.string("description").orEmpty().trim(), body.string("links")?.trim()?.ifEmpty { null },
            )
            (entries.filterNot { it.id == id } + item).sortedWith(compareByDescending<PeerHelp> { it.date }.thenByDescending { rank(it.id) })
        }
        MinorChanges.PEER_DELETE -> entries.filterNot { it.id == change.id("peer-help") }
        MinorChanges.SPRINT_DELETE -> entries.map { if (it.sprintId == change.id("sprints")) it.copy(sprintId = null) else it }
        else -> entries
    }
}

internal fun reduceSettings(value: Settings?, change: Change): Settings? {
    if (change.kind != MinorChanges.SETTINGS_SAVE) return value
    val before = value ?: Settings()
    val body = change.body ?: return before
    fun text(name: String, old: String?) = if (name in body) body.string(name)?.trim()?.ifEmpty { null } else old
    return Settings(text("portfolioUrl", before.portfolioUrl), text("lastName", before.lastName))
}
