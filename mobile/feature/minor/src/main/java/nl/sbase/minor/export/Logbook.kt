package nl.sbase.minor.export

import nl.sbase.minor.ACCEPTANCE
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.QUALITY
import nl.sbase.minor.SPRINT_NUMBERS
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.draftArgumentation
import nl.sbase.minor.noStoriesArgumentation
import nl.sbase.minor.outcomeLevel

// What the PDF and the Excel file have in common: frontend/src/app/minor/excel/lu.ts and the texts of both.

internal const val PLANNING_AGENT_URL = "https://gemini.google.com/gem/e1643241e823?usp=sharing"
internal const val NO_PORTFOLIO = "vul hier je portfolio site url in"
internal const val STORY_TEMPLATE = "Als < > ,wil ik < > ,zodat < >"

private fun numberIn(text: String): Int? = Regex("\\d+").find(text)?.value?.toIntOrNull()

fun sprintWithNumber(sprints: List<SprintFull>, number: Int): SprintFull? =
    sprints.firstOrNull { numberIn(it.sprintNumber) == number }
        ?: sprints.firstOrNull { numberIn(it.sprintNumber) == null && numberIn(it.name) == number }

fun levelOf(sprint: SprintFull?, outcome: Int): String = if (sprint == null) NOT_RATED else outcomeLevel(
    sprint.selfEvaluations.firstOrNull { it.learningOutcome == outcome }?.level,
    sprint.teacherAssessments.firstOrNull { it.learningOutcome == outcome }?.assessment,
)

fun argumentationOf(sprint: SprintFull?, outcome: Int): String {
    if (sprint == null) return ""
    val stored = sprint.selfEvaluations.firstOrNull { it.learningOutcome == outcome }?.argumentation?.trim().orEmpty()
    if (stored.isNotEmpty() && stored != noStoriesArgumentation(outcome)) return stored
    return draftArgumentation(outcome, sprint.stories) ?: stored
}

/** Level per learning outcome (1 to 5) for every place of a sprint (1 to 8). */
internal fun levelGrid(sprints: List<SprintFull>): Map<Int, Map<Int, String>> = SPRINT_NUMBERS.associateWith { number ->
    val sprint = sprintWithNumber(sprints, number)
    LearningOutcome.entries.associate { it.number to levelOf(sprint, it.number) }
}

internal fun describe(story: Story?): String {
    fun part(value: String?) = value?.ifEmpty { null } ?: "< >"
    return when {
        story == null -> STORY_TEMPLATE
        listOf(story.asA, story.iWant, story.soThat).any { !it.isNullOrEmpty() } -> "Als ${part(story.asA)} ,wil ik ${part(story.iWant)} ,zodat ${part(story.soThat)}"
        story.title.isNotEmpty() -> story.title
        else -> STORY_TEMPLATE
    }
}

private fun numbered(story: Story?, type: String) = story?.criteriaOf(type).orEmpty()
    .mapIndexed { index, item -> "${index + 1}. ${item.text}" }.joinToString("\n").ifEmpty { "1. \n2. \n3. " }

internal fun acceptance(story: Story?) = numbered(story, ACCEPTANCE)
internal fun quality(story: Story?) = numbered(story, QUALITY)
