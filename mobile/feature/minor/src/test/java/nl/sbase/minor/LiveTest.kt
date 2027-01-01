package nl.sbase.minor

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.core.store.bool
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Every document and every kind of change against a real backend; cleans up after itself. */
@RunWith(AndroidJUnit4::class)
class LiveTest {
    private val core by lazy { liveCore() }
    private val outbox by lazy { Outbox(core.api, core.store) }
    private val store get() = core.store

    private suspend fun submit(change: Change) = store.submit(change).newId ?: 0L
    private suspend fun sprints() = checkNotNull(store.peek(MinorDocs.sprints))
    private suspend fun stories() = checkNotNull(store.peek(MinorDocs.stories))
    private suspend fun full(id: Long) = checkNotNull(store.watchById(id, MinorDocs::sprint).first { !it.isLoading }.data) { "sprint $id, now ${store.currentId(id)}, is not on the phone" }

    private suspend fun fetch() {
        for (doc in MinorDocs.all) assertNull(doc.path, store.refresh(doc))
        for (sprint in sprints()) assertNull(store.refresh(MinorDocs.sprint(sprint.id)))
    }

    /** Ids of rows that always exist are not known before the server answers. */
    private fun SprintFull.comparable() = copy(
        stories = stories.ordered(),
        selfEvaluations = selfEvaluations.map { it.copy(id = 0) }, teacherAssessments = teacherAssessments.map { it.copy(id = 0) }, reflection = reflection?.copy(id = 0),
    )

    /** The server mixes the two kinds of criteria in an answer to a new story; on screen they are always apart. */
    private fun List<Story>.ordered() = map { story -> story.copy(criteria = story.criteria.sortedBy { it.type }) }

    private suspend fun state(): List<Any?> = listOf(
        sprints(), sprints().map { full(it.id).comparable() }, stories().ordered(), store.peek(MinorDocs.vacations), store.peek(MinorDocs.types), store.peek(MinorDocs.peerHelp),
        store.peek(MinorDocs.settings),
    )

    /** Sends what waits and checks that the phone already showed what the server made of it. */
    private suspend fun agree(what: String) {
        state()
        outbox.flush()
        assertTrue("$what: " + store.pending.value, store.pending.value.isEmpty())
        val shown = state()
        fetch()
        state().zip(shown).forEachIndexed { index, (server, phone) ->
            if (server == phone) return@forEachIndexed
            val (left, right) = listOf(server, phone).map { it.toString().split(Regex("(?<=[,(])")) }
            val at = left.indices.firstOrNull { left[it] != right.getOrNull(it) } ?: left.size
            val from = (at - 25).coerceAtLeast(0)
            throw AssertionError("$what, part $index\nserver ${left.drop(from).take(32).joinToString("")}\nphone  ${right.drop(from).take(32).joinToString("")}")
        }
    }

    private fun sprint(number: String, start: String, vacations: List<Vacation>) = sprintDates(nl.sbase.core.ui.Dates.day(start)!!, 14, vacations)!!.let {
        Sprint(0, number, "Live $number", it.startDate, it.endDate, it.durationDays, it.showAndGrowDate, it.extendedDays, it.extensionReason, sprintStatus(it.startDate, it.endDate))
    }

    @Test fun `everything works against the real backend`() = runBlocking {
        fetch()
        val settings = store.peek(MinorDocs.settings)
        try {
            val vacation = submit(MinorChanges.createVacation(Vacation(0, "Live vakantie", "2031-10-13", "2031-10-19")))
            agree("vacation")
            val vacations = store.peek(MinorDocs.vacations)!!
            val a = submit(MinorChanges.createSprint(sprint("91", "2031-10-06", vacations)))
            val b = submit(MinorChanges.createSprint(sprint("92", "2031-11-03", vacations)))
            val one = submit(MinorChanges.createStory(a, Sample.chat.toInput().copy(orderIndex = null)))
            val two = submit(MinorChanges.createStory(a, Sample.ethics.toInput().copy(orderIndex = null)))
            val loose = submit(MinorChanges.createStory(null, Sample.concept.toInput().copy(orderIndex = null, presentationData = null)))
            submit(MinorChanges.toggleCriterion(full(a).stories[1].criteria[1], true))
            submit(MinorChanges.createFeedback(a, Feedback(0, "2031-10-08", "Medestudent", "Mooi", "Doorgaan")))
            agree("made offline")
            assertEquals(7, full(a).extendedDays)
            assertEquals("2031-10-26", full(a).endDate)
            assertEquals("V", full(a).selfEvaluations.first { it.learningOutcome == 2 }.level)

            fun SprintFull.story(id: Long) = stories.first { it.id == store.currentId(id) }
            submit(MinorChanges.saveStory(full(a).story(one), full(a).story(one).toInput().copy(
                title = "Live aangepast", acceptance = listOf(CriterionInput("A"), CriterionInput("B", true, 1), CriterionInput("C")), quality = listOf(CriterionInput("Q"), CriterionInput("R")),
                learningOutcomes = listOf(1, 2, 4), evidence = listOf(EvidenceInput("github", "Nieuw", "https://github.com/example/x")),
            )))
            submit(MinorChanges.toggleCriterion(full(a).story(one).criteria.first { it.text == "R" }, true))
            submit(MinorChanges.setStatus(full(a).story(two), StoryStatus.Done))
            submit(MinorChanges.reorderStories(store.currentId(a), full(a).stories.map { it.id }.reversed()))
            agree("stories changed")
            assertEquals(listOf("R"), full(a).story(one).criteria.filter { it.type == QUALITY && it.isCompleted }.map { it.text })

            submit(MinorChanges.moveStory(stories().first { it.id == store.currentId(loose) }, store.currentId(a), full(a).stories))
            submit(MinorChanges.moveStory(full(a).story(one), store.currentId(b), full(b).stories))
            agree("moved")
            val gone = full(a).story(two)
            submit(MinorChanges.deleteStory(gone))
            agree("deleted")
            submit(MinorChanges.createStory(gone.sprintId, gone.toInput()))
            agree("taken back")

            val token = "live-minor-file"
            File(store.uploads, token).apply { parentFile?.mkdirs() }.writeText("%PDF-1.4 test")
            val file = LocalFile(token, "bewijs.pdf", "application/pdf", "file")
            submit(MinorChanges.upload(file))
            val target = full(b).story(one)
            submit(MinorChanges.saveStory(target, target.toInput().copy(evidence = listOf(EvidenceInput("document", "Bewijs", file.url)))))
            submit(MinorChanges.setPresentation(full(b).story(one), body("enabled" to false, "documents" to listOf(mapOf("title" to "Bewijs", "url" to file.url)))))
            agree("upload")
            assertTrue(full(b).story(one).evidence.single().url.startsWith("/api/uploads/"))
            assertEquals(false, full(b).story(one).presentationData?.bool("enabled"))

            val sprintId = store.currentId(a)
            submit(MinorChanges.saveEvaluation(sprintId, SelfEvaluation(0, 5, "NV", "Nog niet")))
            submit(MinorChanges.saveAssessment(sprintId, TeacherAssessment(0, 1, "V", "Goed gedaan", null)))
            submit(MinorChanges.saveReflection(sprintId, "date" to "2031-10-20", "whatLearned" to "Veel"))
            submit(MinorChanges.saveReflection(sprintId, "whatChange" to "Weinig"))
            agree("evaluations")
            submit(MinorChanges.fillEvaluations(full(a)))
            agree("filled")

            val feedback = full(a).feedback.single()
            submit(MinorChanges.updateFeedback(feedback.copy(fromWhom = "Docent")))
            submit(MinorChanges.createFeedback(sprintId, Feedback(0, "2031-10-07", "Ander", "Ja", "Nee")))
            agree("feedback")
            submit(MinorChanges.deleteFeedback(feedback))
            val dates = sprint("91b", "2031-10-07", vacations)
            submit(MinorChanges.updateSprint(dates.copy(id = sprintId, name = full(a).name)))
            agree("sprint changed")

            val exported = core.api.get<JsonElement>("/minor/sprints/$sprintId/export")
            assertEquals(pretty(exported), pretty(sprintJson(full(a))))
            val parsed = (readImportFile(pretty(exported)) as ImportFile.Sprints).sprints.single()
            val copy = submit(MinorChanges.importNew(parsed, "93", "Live kopie", vacations))
            agree("imported")
            submit(MinorChanges.importInto(full(copy), parsed, false, vacations))
            agree("added to")
            submit(MinorChanges.importInto(full(copy), parsed, true, vacations))
            agree("overwritten")
            submit(MinorChanges.deleteStory(full(copy).stories.first()))
            agree("imported rows can be used")

            val type = submit(MinorChanges.createType(StoryType(0, "LVT", "Live type", null, "#38bdf8", false, listOf(DefaultCriterion("Een"), DefaultCriterion("Twee", 1)))))
            submit(MinorChanges.updateType(store.peek(MinorDocs.types)!!.first { it.id == type }.copy(name = "Live type 2", description = "Uitleg")))
            val standard = store.peek(MinorDocs.types)!!.first { it.code == "LS" }
            submit(MinorChanges.updateType(standard.copy(name = "Live leren")))
            submit(MinorChanges.updateType(store.peek(MinorDocs.types)!!.first { it.code == "LS" }.copy(color = "#ec4899")))
            agree("story types")
            assertEquals(1, store.peek(MinorDocs.types)!!.count { it.code == "LS" })
            submit(MinorChanges.deleteType(store.peek(MinorDocs.types)!!.first { it.code == "LS" }))
            submit(MinorChanges.deleteType(store.peek(MinorDocs.types)!!.first { it.code == "LVT" }))
            agree("story types gone")

            val help = submit(MinorChanges.createPeerHelp(PeerHelp(0, sprintId, "2031-10-09", "Live klasgenoot", "Uitleg", "https://example.com")))
            submit(MinorChanges.updatePeerHelp(store.peek(MinorDocs.peerHelp)!!.first { it.id == help }.copy(description = "Meer uitleg", links = null)))
            submit(MinorChanges.saveSettings("lastName" to "Voorbeeld"))
            submit(MinorChanges.saveSettings("portfolioUrl" to "https://portfolio.example.com"))
            submit(MinorChanges.updateVacation(vacations.first { it.id == store.currentId(vacation) }.copy(name = "Live vrij", endDate = "2031-10-20")))
            agree("the rest")

            val stats = dashboardStats(sprints(), sprints().associate { it.id to full(it.id) }, store.peek(MinorDocs.peerHelp)!!)
            val answer = checkNotNull(store.peek(MinorDocs.dashboard))
            assertEquals(answer, stats)
            submit(MinorChanges.deleteSprint(full(copy)))
            agree("sprint deleted")
        } catch (error: Throwable) {
            error.printStackTrace()
            throw error
        } finally {
            fetch()
            for (sprint in sprints().filter { it.startDate.startsWith("2031") }) submit(MinorChanges.deleteSprint(sprint))
            for (story in stories().filter { it.sprintId == null && it.title in TITLES }) submit(MinorChanges.deleteStory(story))
            store.peek(MinorDocs.vacations)!!.filter { it.name.startsWith("Live") }.forEach { submit(MinorChanges.deleteVacation(it)) }
            store.peek(MinorDocs.peerHelp)!!.filter { it.peerName.startsWith("Live") }.forEach { submit(MinorChanges.deletePeerHelp(it)) }
            store.peek(MinorDocs.types)!!.filter { it.name.startsWith("Live") }.forEach { submit(MinorChanges.deleteType(it)) }
            submit(MinorChanges.saveSettings("lastName" to settings?.lastName, "portfolioUrl" to settings?.portfolioUrl))
            agree("cleaned up")
        }
    }

    private companion object {
        val TITLES = setOf("Live aangepast", Sample.chat.title, Sample.ethics.title, Sample.concept.title)
    }
}
