package nl.sbase.minor

import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.string
import nl.sbase.minor.present.SlideLink
import nl.sbase.minor.present.draftOf
import nl.sbase.minor.present.presentationData
import nl.sbase.minor.present.slideOf
import nl.sbase.minor.ui.StoryFilter
import nl.sbase.minor.ui.grouped
import nl.sbase.minor.ui.newStory
import nl.sbase.minor.ui.withType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private fun dates(start: String, days: Int, vararg vacations: Vacation) = sprintDates(LocalDate.parse(start), days, vacations.toList())

    @Test fun `dates of a sprint`() {
        assertEquals(SprintDates("2026-09-07", "2026-09-20", 14, 0, null, "2026-09-16"), dates("2026-09-07", 14))
        assertEquals("2026-09-27" to "2026-09-23", dates("2026-09-07", 21)!!.let { it.endDate to it.showAndGrowDate })
        assertEquals(SprintDates("2026-10-12", "2026-11-01", 14, 7, "Herfstvakantie", "2026-10-28"), dates("2026-10-12", 14, Sample.vacations[0]))
        assertNull(dates("2026-09-07", 0))
        assertNull(dates("2026-09-07", 366))
        assertEquals("2026-09-09", dates("2026-09-07", 1)!!.showAndGrowDate)
    }

    @Test fun `a second vacation can fall in the days that the first one adds`() {
        val one = dates("2026-09-07", 14, Vacation(1, "A", "2026-09-18", "2026-09-20"), Vacation(2, "B", "2026-09-22", "2026-09-22"), Vacation(3, "C", "2026-09-19", "2026-09-20"))!!
        assertEquals(4, one.extendedDays)
        assertEquals("2026-09-24", one.endDate)
        assertEquals("A, C, B", one.extensionReason)
    }

    @Test fun `problems of a vacation`() {
        val day = LocalDate.parse("2026-10-19")
        assertEquals("minor.vacationNameRequired", vacationProblem(" ", day, day))
        assertEquals("minor.vacationDatesRequired", vacationProblem("A", day, null))
        assertEquals("minor.vacationEndBeforeStart", vacationProblem("A", day, day.minusDays(1)))
        assertEquals("minor.vacationTooLong", vacationProblem("A", day, day.plusDays(366)))
        assertNull(vacationProblem("A", day, day))
    }

    @Test fun passes() {
        val targets = LearningOutcome.entries.associate { it.number to it.target }
        assertEquals(PassProgress(24, true, true), passProgress(targets + (5 to 12)))
        assertEquals(PassProgress(18, true, false), passProgress(targets))
        assertEquals(PassProgress(24, false, true), passProgress(mapOf(1 to 0, 2 to 10, 3 to 2, 4 to 4, 5 to 8)))
        assertTrue(isProjectedPass("V", "-"))
        assertFalse(isProjectedPass("V", "O"))
        assertTrue(isPrognosisPass("-", "-", finished = false, covered = true))
        assertFalse(isPrognosisPass("-", "-", finished = true, covered = true))
        assertFalse(isPrognosisPass("NV", "-", finished = false, covered = true))
        assertFalse(isPrognosisPass("-", "O", finished = false, covered = true))
        assertEquals(listOf("V", "V", "O", "O", "-"), listOf(outcomeLevel("-", "V"), outcomeLevel("V", "-"), outcomeLevel("V", "O"), outcomeLevel("NV", "-"), outcomeLevel("-", "-")))
    }

    @Test fun `status follows the calendar`() {
        assertEquals(SprintStatus.Planned, sprintStatus("2026-10-02", "2026-10-09", "2026-10-01"))
        assertEquals(SprintStatus.Active, sprintStatus("2026-10-01", "2026-10-09", "2026-10-01"))
        assertEquals(SprintStatus.Completed, sprintStatus("2026-10-01", "2026-10-09", "2026-10-10"))
        assertEquals(SprintStatus.Completed, sprintStatus("2026-10-01", "2026-10-09", "2026-10-05", SprintStatus.Completed))
    }

    @Test fun `argumentation from stories`() {
        val stories = listOf(Sample.chat, Sample.ethics.copy(learningOutcomes = listOf(1)))
        val draft = draftArgumentation(1, stories)!!
        assertEquals(
            "Voltooide stories voor LU 1:\n• [US 1.0] Chatbot die vragen over het rooster beantwoordt\n" +
                "   - Bewijs (github): Repository chatbot (https://github.com/example/chatbot)\n   - Bewijs (app): Live demo (https://demo.example.com/chat)\n\n" +
                "In uitvoering:\n• [RS 2.0] Onderzoek naar vooringenomenheid in het model",
            draft,
        )
        assertNull(draftArgumentation(5, stories))
        assertTrue(isDrafted(1, draft.replace("\n", "\r\n"), stories))
        assertFalse(isDrafted(1, "$draft\nEigen zin", stories))

        val sprint = Sample.details.getValue(2)
        val filled = autoEvaluations(sprint)
        assertEquals("Zie de chatbot en het onderzoek.", filled[0].argumentation)
        assertEquals("In uitvoering:\n• [RS 2.0] Onderzoek naar vooringenomenheid in het model", filled[2].argumentation)
        assertEquals("-", filled[2].level)

        val one = filledEvaluation(1, stories, SelfEvaluation(1, 1, "-", "Eigen zin"))
        assertEquals("Eigen zin\n\n$draft" to "V", one.argumentation to one.level)
        assertEquals(one, filledEvaluation(1, stories, one))
        assertEquals("- Bewijs (link): A (https://a.example)", withEvidence("", Evidence(1, "link", "A", "https://a.example")))
    }

    @Test fun dashboard() {
        val stats = dashboardStats(Sample.sprints, Sample.details, Sample.peerHelp, Sample.TODAY)
        assertEquals(2L, stats.activeSprint?.id)
        assertEquals(6, stats.daysUntilShowAndGrow)
        assertEquals(mapOf(1 to 1, 2 to 0, 3 to 0, 4 to 1, 5 to 0), stats.officialPasses)
        assertEquals(mapOf(1 to 2, 2 to 1, 3 to 1, 4 to 2, 5 to 2), stats.projectedPasses)
        assertEquals(Warnings(false, false, 5), stats.activeSprintWarnings)
        assertEquals(3L, pickActiveSprint(listOf(Sample.first, Sample.third), Sample.TODAY)?.id)
        assertEquals(1L, pickActiveSprint(listOf(Sample.first), Sample.TODAY)?.id)
    }

    @Test fun `what is missing before an export`() {
        assertEquals(emptyList<ExportIssue>(), exportIssues(Sample.details.getValue(2).copy(
            stories = listOf(Sample.chat), selfEvaluations = LEARNING_OUTCOMES.map { SelfEvaluation(0, it, "V", "x") },
        ), Sample.TODAY))
        val issues = exportIssues(emptySprint(Sample.first), Sample.TODAY)
        assertEquals(listOf(SprintTab.Planning, SprintTab.Feedback, SprintTab.Evaluation, SprintTab.Reflection), issues.map { it.tab })
        assertTrue(exportIssues(Sample.details.getValue(2), Sample.TODAY).any { it.text.contains("(2 story/stories") })
    }

    @Test fun addresses() {
        assertEquals("https://example.com/a", externalHref(" example.com/a "))
        assertEquals("/api/uploads/a.pdf", externalHref("/api/uploads/a.pdf"))
        assertEquals("mailto:a@example.com", externalHref("mailto:a@example.com"))
        assertTrue(isImageUrl("https://example.com/a.WEBP?size=2"))
        assertFalse(isImageUrl("https://example.com/page"))
        assertEquals(9, nextSprintNumber(listOf(Sprint(1, "2b"), Sprint(2, "8"), Sprint(3, "x"))))
    }

    @Test fun `a slide shows what there is`() {
        val demo = slideOf(Sample.chat)
        assertEquals("demo" to true, demo.layout to demo.steps)
        assertEquals(listOf(SlideLink("Demo op staging", "https://demo.example.com/chat")), demo.websites)
        val plain = slideOf(Sample.chat.copy(presentationData = null))
        assertEquals(listOf(SlideLink("Live demo", "https://demo.example.com/chat")), plain.websites)
        assertEquals(5, plain.bullets.size)
        assertEquals("bullets", slideOf(Sample.learn).layout)
        val files = body("images" to listOf(mapOf("url" to "/api/uploads/a.pdf", "caption" to "Verslag"), mapOf("url" to "/api/uploads/b.png"), mapOf("url" to "local-file://c")))
        val mixed = slideOf(Sample.learn.copy(presentationData = files))
        assertEquals("media", mixed.layout)
        assertEquals(listOf("/api/uploads/b.png", "local-file://c"), mixed.images.map { it.url })
        assertEquals(listOf(SlideLink("Verslag", "/api/uploads/a.pdf")), mixed.documents)
    }

    @Test fun `editing a slide keeps what the editor does not know`() {
        val before = body("summary" to "Kort", "demoUrl" to "https://old.example", "bullets" to listOf("Old"))
        val after = presentationData(before, draftOf(before).copy(bullets = listOf(" New ", ""), websites = emptyList()))
        assertEquals("Kort", after.string("summary"))
        assertEquals(listOf("\"New\""), (after["bullets"] as JsonArray).map { it.toString() })
        assertNull(after["demoUrl"])
        for (data in listOf(JsonObject(emptyMap()), before, Sample.chat.presentationData!!)) {
            val saved = presentationData(data, draftOf(data))
            assertEquals(saved, presentationData(saved, draftOf(saved)))
        }
    }

    @Test fun `files with sprints and stories`() {
        assertEquals(ImportFile.Invalid, readImportFile("{nee"))
        assertEquals(ImportFile.Invalid, readImportFile("[]"))
        assertEquals(ImportFile.SingleStory, readImportFile(pretty(storyJson(Sample.chat))))
        val file = readImportFile(pretty(JsonArray(Sample.details.values.map(::sprintJson)))) as ImportFile.Sprints
        assertEquals(listOf("1", "2", "3"), file.sprints.map { it.number })
        assertNull(importProblem(file.sprints[1]))
        assertEquals("minor.importNoSprint", importProblem(ImportSprint(body("x" to 1), "", "")))
        val read = readSprint(file.sprints[1], "2", "Sprint 2", null, Sample.vacations, LocalDate.parse(Sample.TODAY))
        assertEquals(Sample.second.copy(id = 0), read.head)
        assertEquals(Sample.details.getValue(2).stories.map { it.toInput() }, read.stories)
        assertEquals(Sample.details.getValue(2).feedback.map { it.copy(id = 0) }, read.feedback)

        val loose = readStory(AppJson.parseToJsonElement("""{"name":" Los ","type":"rs","as_a":"x","lus":["1",2,9],"quality_criteria":["a",{"title":"b","indent":3}],"evidenceList":[{"title":"t"},{"title":"t","url":"u","type":"raar"}]}"""))!!
        assertEquals(StoryInput("RS", null, "Los", "x", learningOutcomes = listOf(1, 2), quality = listOf(CriterionInput("a"), CriterionInput("b", indent = 1)), evidence = listOf(EvidenceInput("link", "t", "u"))), loose)
        assertNull(readStory(AppJson.parseToJsonElement("""{"storyNumber":"1"}""")))
    }

    @Test fun `a new story follows its type`() {
        val story = newStory(2, Sample.types)
        assertEquals("US 3.0", story.number)
        val technical = story.withType("TS", Sample.types)
        assertEquals("TS 3.0" to listOf("Draait op staging", "Met rollback"), technical.number to technical.quality.map { it.text })
        val own = story.copy(quality = listOf(CriterionInput("Eigen"))).withType("RS", Sample.types)
        assertEquals(listOf("Eigen"), own.quality.map { it.text })
    }

    @Test fun `finding stories`() {
        fun ids(filter: StoryFilter) = Sample.stories.filter(filter::matches).map { it.id }
        assertEquals(listOf(12L), ids(StoryFilter("vijftig")))
        assertEquals(listOf(20L), ids(StoryFilter(sprint = 0)))
        assertEquals(listOf(1L, 11L), ids(StoryFilter(type = "us", status = StoryStatus.Done, outcome = 1)))
        assertEquals(listOf(null, 2L, 1L), grouped(Sample.stories, Sample.sprints).map { it.first?.id })
    }
}
