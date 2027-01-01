package nl.sbase.minor

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import nl.sbase.core.ui.Dates

// Rules of backend/src/shared/minor.ts, modules/minor/minor-schedule.ts and minor-dashboard.ts, and
// frontend/src/app/minor/learning-outcomes.ts and export-validation.ts.

const val DEFAULT_SPRINT_DAYS = 14
const val MAX_SPRINT_DAYS = 365
const val MAX_VACATION_DAYS = 366
const val FEW_LEARNING_OUTCOMES = 3
const val TOTAL_REQUIRED_PASSES = 24
val SPRINT_NUMBERS = 1..8

enum class LearningOutcome(val number: Int, val short: String, val label: String, val text: String, val target: Int) {
    Impact(1, "Impact", "LU 1: Impact", "AI-impact op de beroepspraktijk analyseren en evalueren", 2),
    Solution(2, "Realisatie", "LU 2: Oplossing", "Praktijkgerichte AI oplossing ontwerpen, realiseren en presenteren", 4),
    Ethics(3, "Ethiek & regelgeving", "LU 3: Ethiek", "Ethiek en verantwoordelijk AI-gebruik beoordelen", 2),
    Tools(4, "Tools & technieken", "LU 4: Tools", "AI Tools en technieken gebruiken", 4),
    Independent(5, "Zelfstandig werken", "LU 5: Zelfsturing", "Zelfstandig en zelfsturend werken", 6),
}

val LEARNING_OUTCOMES = LearningOutcome.entries.map { it.number }

fun outcomeShort(number: Int) = LearningOutcome.entries.firstOrNull { it.number == number }?.short.orEmpty()

fun iso(day: LocalDate = Dates.today()): String = day.toString()

fun sprintStatus(start: String, end: String, today: String = iso(), current: SprintStatus? = null): SprintStatus = when {
    start > today -> SprintStatus.Planned
    end < today || current == SprintStatus.Completed -> SprintStatus.Completed
    else -> SprintStatus.Active
}

fun isFinished(sprint: SprintInfo, today: String = iso()) = sprint.status == SprintStatus.Completed || sprint.endDate < today

data class PassProgress(val total: Int, val allMinimumsMet: Boolean, val totalTargetMet: Boolean)

fun passProgress(passes: Map<Int, Int>): PassProgress {
    val total = passes.values.sum()
    return PassProgress(total, LearningOutcome.entries.all { (passes[it.number] ?: 0) >= it.target }, total >= TOTAL_REQUIRED_PASSES)
}

fun isProjectedPass(self: String?, teacher: String?) = teacher == "V" || (teacher != "O" && self == "V")

fun isPrognosisPass(self: String?, teacher: String?, finished: Boolean, covered: Boolean): Boolean = when {
    isProjectedPass(self, teacher) -> true
    finished || !covered -> false
    else -> teacher != "O" && self != "NV"
}

/** V, O or - as it appears in the official logbook. */
fun outcomeLevel(self: String?, teacher: String?): String = when {
    isProjectedPass(self, teacher) -> "V"
    teacher == "O" || self == "NV" -> "O"
    else -> NOT_RATED
}

private fun storyLine(story: Story) = "• " + story.storyNumber?.takeIf { it.isNotEmpty() }?.let { "[$it] " }.orEmpty() + story.title
private fun evidenceLines(story: Story) = story.evidence.map { "   - Bewijs (${it.type}): ${it.title} (${it.url})" }
private fun doneHeading(outcome: Int) = "Voltooide stories voor LU $outcome:"
private const val OPEN_HEADING = "In uitvoering:"

fun draftArgumentation(outcome: Int, stories: List<Story>): String? {
    val linked = stories.filter { outcome in it.learningOutcomes }
    if (linked.isEmpty()) return null
    val (done, open) = linked.partition { it.status == StoryStatus.Done }
    return listOfNotNull(
        done.takeIf { it.isNotEmpty() }?.let { list -> (listOf(doneHeading(outcome)) + list.flatMap { listOf(storyLine(it)) + evidenceLines(it) }).joinToString("\n") },
        open.takeIf { it.isNotEmpty() }?.let { list -> (listOf(OPEN_HEADING) + list.map(::storyLine)).joinToString("\n") },
    ).joinToString("\n\n")
}

fun noStoriesArgumentation(outcome: Int) = "Geen stories gekoppeld aan LU $outcome in deze sprint."

/** Whether [text] holds nothing but generated lines, so it may be replaced. */
fun isDrafted(outcome: Int, text: String, stories: List<Story>): Boolean {
    val known = setOf("", noStoriesArgumentation(outcome), doneHeading(outcome), OPEN_HEADING) +
        stories.flatMap { listOf(storyLine(it)) + evidenceLines(it) }
    return text.split("\n").all { it.trimEnd() in known }
}

private fun isCoveredBy(stories: List<Story>, outcome: Int) = stories.any { it.status == StoryStatus.Done && outcome in it.learningOutcomes }

/** All self evaluations filled from the stories; what was written by hand stays. */
fun autoEvaluations(sprint: SprintFull): List<SelfEvaluation> = LEARNING_OUTCOMES.map { outcome ->
    val draft = draftArgumentation(outcome, sprint.stories) ?: noStoriesArgumentation(outcome)
    val level = if (isCoveredBy(sprint.stories, outcome)) "V" else NOT_RATED
    val existing = sprint.selfEvaluations.firstOrNull { it.learningOutcome == outcome } ?: return@map SelfEvaluation(0, outcome, level, draft)
    existing.copy(
        level = if (existing.level == NOT_RATED) level else existing.level,
        argumentation = if (isDrafted(outcome, existing.argumentation.orEmpty(), sprint.stories)) draft else existing.argumentation,
    )
}

/** One learning outcome filled from the stories, below what is there already. */
fun filledEvaluation(outcome: Int, stories: List<Story>, existing: SelfEvaluation): SelfEvaluation {
    val draft = draftArgumentation(outcome, stories) ?: noStoriesArgumentation(outcome)
    val text = existing.argumentation.orEmpty().trim()
    return existing.copy(
        level = if (isCoveredBy(stories, outcome)) "V" else existing.level,
        argumentation = when {
            text.isEmpty() || text == noStoriesArgumentation(outcome) -> draft
            draft in text -> text
            else -> "$text\n\n$draft"
        },
    )
}

fun withEvidence(text: String, evidence: Evidence): String =
    listOf(text.trim(), "- Bewijs (${evidence.type}): ${evidence.title} (${evidence.url})").filter { it.isNotEmpty() }.joinToString("\n")

fun nextSprintNumber(sprints: List<SprintInfo>): Int =
    (sprints.mapNotNull { sprint -> Regex("\\d+").find(sprint.sprintNumber)?.value?.toIntOrNull() }.maxOrNull() ?: 0) + 1

/** The day after the last sprint, or today. */
fun defaultStart(sprints: List<SprintInfo>): LocalDate =
    sprints.mapNotNull { Dates.day(it.endDate) }.maxOrNull()?.plusDays(1) ?: Dates.today()

@Serializable
data class SprintDates(
    val startDate: String,
    val endDate: String,
    val durationDays: Int,
    val extendedDays: Int,
    val extensionReason: String?,
    val showAndGrowDate: String,
)

/** Days of vacation make a sprint longer. Null when the length is not allowed. */
fun sprintDates(start: LocalDate, duration: Int, vacations: List<Vacation>): SprintDates? {
    if (duration !in 1..MAX_SPRINT_DAYS) return null
    val periods = vacations.sortedBy { it.startDate }.mapNotNull { vacation ->
        val from = Dates.day(vacation.startDate) ?: return@mapNotNull null
        val to = Dates.day(vacation.endDate) ?: return@mapNotNull null
        Triple(vacation.name, from, to)
    }
    val free = mutableSetOf<LocalDate>()
    val reasons = linkedSetOf<String>()
    var end = start.plusDays(duration - 1L)
    do {
        val before = free.size
        for ((name, from, to) in periods) {
            var day = maxOf(start, from)
            val last = minOf(end, to)
            if (day <= last) reasons += name
            while (day <= last) {
                free += day
                day = day.plusDays(1)
            }
        }
        end = start.plusDays(duration + free.size - 1L)
    } while (free.size > before)

    var show = end
    while (show.dayOfWeek != DayOfWeek.WEDNESDAY) show = show.minusDays(1)
    if (show < start) {
        show = start
        while (show.dayOfWeek != DayOfWeek.WEDNESDAY) show = show.plusDays(1)
    }
    return SprintDates(iso(start), iso(end), duration, free.size, reasons.joinToString(", ").ifEmpty { null }, iso(show))
}

/** The key of what is wrong with a vacation, or null. */
fun vacationProblem(name: String, start: LocalDate?, end: LocalDate?): String? = when {
    name.isBlank() -> "minor.vacationNameRequired"
    start == null || end == null -> "minor.vacationDatesRequired"
    end < start -> "minor.vacationEndBeforeStart"
    ChronoUnit.DAYS.between(start, end) >= MAX_VACATION_DAYS -> "minor.vacationTooLong"
    else -> null
}

fun coveredOutcomes(stories: List<Story>): Set<Int> = stories.flatMap { it.learningOutcomes }.filter { it in LEARNING_OUTCOMES }.toSet()

fun warningsFor(stories: List<Story>): Warnings {
    val covered = coveredOutcomes(stories)
    return Warnings(covered.size < FEW_LEARNING_OUTCOMES, 5 !in covered, covered.size)
}

fun pickActiveSprint(sprints: List<Sprint>, today: String = iso()): Sprint? {
    val running = sprints.filter { it.startDate <= today && it.endDate >= today }
    (running.firstOrNull { it.status == SprintStatus.Active } ?: running.firstOrNull())?.let { return it }
    val upcoming = sprints.filter { it.startDate > today }
    (upcoming.firstOrNull { it.status == SprintStatus.Active } ?: upcoming.firstOrNull())?.let { return it }
    return sprints.lastOrNull { it.status == SprintStatus.Active } ?: sprints.lastOrNull()
}

/** What the server answers on `/minor/dashboard`, worked out from the sprints on the phone. */
fun dashboardStats(sprints: List<Sprint>, details: Map<Long, SprintFull>, peerHelp: List<PeerHelp>, today: String = iso()): DashboardStats {
    val active = pickActiveSprint(sprints, today)
    val official = LEARNING_OUTCOMES.associateWith { 0 }.toMutableMap()
    val projected = official.toMutableMap()
    for (sprint in sprints) {
        val detail = details[sprint.id] ?: continue
        val finished = isFinished(sprint, today)
        val covered = if (finished) emptySet() else coveredOutcomes(detail.stories)
        for (outcome in LEARNING_OUTCOMES) {
            val teacher = detail.teacherAssessments.firstOrNull { it.learningOutcome == outcome }?.assessment
            val self = detail.selfEvaluations.firstOrNull { it.learningOutcome == outcome }?.level
            if (teacher == "V") official[outcome] = official.getValue(outcome) + 1
            if (isPrognosisPass(self, teacher, finished, outcome in covered)) projected[outcome] = projected.getValue(outcome) + 1
        }
    }
    return DashboardStats(
        activeSprint = active,
        nextShowAndGrowDate = active?.showAndGrowDate,
        daysUntilShowAndGrow = active?.showAndGrowDate?.let(Dates::day)?.let { ChronoUnit.DAYS.between(Dates.day(today), it).toInt() },
        officialPasses = official,
        projectedPasses = projected,
        totalSprints = sprints.size,
        activeSprintWarnings = active?.let { warningsFor(details[it.id]?.stories.orEmpty()) },
        recentPeerHelp = peerHelp.take(5),
    )
}

enum class SprintTab(val text: String) {
    Planning("Planning"), Feedback("Feedback"), Evaluation("Evaluatie"), Reflection("Reflectie")
}

/** Something that is missing in a sprint that gets exported, and the tab where it can be fixed. */
data class ExportIssue(val text: String, val tab: SprintTab)

fun exportIssues(sprint: SprintFull, today: String = iso()): List<ExportIssue> = buildList {
    if (sprint.stories.isEmpty()) {
        add(ExportIssue("Geen user stories aanwezig in deze sprint", SprintTab.Planning))
    } else {
        val open = sprint.stories.count { it.status != StoryStatus.Done }
        if (open > 0) add(ExportIssue("Niet alle stories zijn voltooid ($open story/stories staan nog niet op status done)", SprintTab.Planning))
    }
    if (sprint.feedback.none { it.feedback.isNotBlank() && it.fromWhom.isNotBlank() }) {
        add(ExportIssue("Minimaal 1 feedbackpunt van een medeleerling ontbreekt", SprintTab.Feedback))
    }
    val missing = LEARNING_OUTCOMES.filter { outcome ->
        val evaluation = sprint.selfEvaluations.firstOrNull { it.learningOutcome == outcome }
        evaluation == null || evaluation.level == NOT_RATED || evaluation.argumentation.isNullOrBlank()
    }
    if (missing.isNotEmpty()) {
        add(ExportIssue("Niet alle zelfevaluatievelden (niveau en toelichting) zijn ingevuld voor LU ${missing.joinToString(", ")}", SprintTab.Evaluation))
    }
    val reflection = sprint.reflection
    if (isFinished(sprint, today) && listOf(reflection?.whatLearned, reflection?.whatRetained, reflection?.whatChange).any { it.isNullOrBlank() }) {
        add(ExportIssue("Sprintreflectie is nog niet volledig ingevuld (wat geleerd, wat vasthouden, wat veranderen)", SprintTab.Reflection))
    }
}

/** Types that every user has, until changed: backend/src/modules/minor/minor-helpers.ts. */
val DEFAULT_STORY_TYPES = listOf(
    StoryType(-1, "US", "User Story", "Standaard functionele user story", "#10b981", true, listOf(
        "Definition of Done gehaald", "Getest volgens acceptatiecriteria", "Code en documentatie gedocumenteerd met bewijslast",
    ).map(::DefaultCriterion)),
    StoryType(-2, "RS", "Research Story", "Onderzoek en analyse story", "#f97316", true, listOf(
        "Onderzoeksvraag en methodiek helder gedefinieerd", "Resultaten en conclusies onderbouwd met bronnen", "Aanbevelingen of vervolgstappen geformuleerd",
    ).map(::DefaultCriterion)),
    StoryType(-3, "LS", "Learning Story", "Persoonlijk leertraject story", "#a855f7", true, listOf(
        "Leerdoelen en leeractiviteiten geëxpliceerd", "Reflectie op opgedane kennis en vaardigheden", "Bewijsstukken gekoppeld aan leeruitkomsten",
    ).map(::DefaultCriterion)),
)

fun storyType(code: String, types: List<StoryType>): StoryType {
    val wanted = code.trim().uppercase().ifEmpty { "US" }
    return types.firstOrNull { it.code.uppercase() == wanted } ?: StoryType(0, wanted, wanted)
}

private val IMAGE = Regex("\\.(png|jpe?g|gif|webp|svg|avif|heic|heif|bmp|ico)$")

fun isImageUrl(url: String?): Boolean {
    val clean = url?.trim()?.lowercase() ?: return false
    return clean.startsWith("data:image/") || IMAGE.containsMatchIn(clean.split('?', '#').first())
}

/** An address without a scheme is a web address. */
fun externalHref(url: String?): String {
    val clean = url.orEmpty().trim()
    return if (clean.isEmpty() || Regex("^([a-zA-Z][a-zA-Z0-9+.-]*:|/|#)").containsMatchIn(clean)) clean else "https://$clean"
}
