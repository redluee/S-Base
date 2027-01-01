package nl.sbase.minor

import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReducerTest {
    private val sprint = Sample.details.getValue(2)
    private fun SprintFull.after(change: Change) = reduceSprint(id, this, change)!!

    @Test fun `a new sprint can be used at once`() {
        val change = MinorChanges.createSprint(Sample.third.copy(id = 0, startDate = "2026-09-25"))
        val id = change.newId!!
        assertEquals(listOf(1L, id, 2L, 3L), reduceSprints(Sample.sprints, change)!!.map { it.id })
        val full = reduceSprint(id, null, change)!!
        assertEquals(5 to 5, full.selfEvaluations.size to full.teacherAssessments.size)
        assertNull(reduceSprint(id - 1, null, change))
    }

    @Test fun `a finished story gives its learning outcomes a pass`() {
        val done = sprint.after(MinorChanges.setStatus(Sample.ethics, StoryStatus.Done))
        assertEquals("V", done.selfEvaluations.first { it.learningOutcome == 3 }.level)
        val back = done.after(MinorChanges.setStatus(done.stories[1], StoryStatus.Todo))
        assertEquals("V", back.selfEvaluations.first { it.learningOutcome == 3 }.level)
        assertEquals(StoryStatus.Todo, back.stories[1].status)
    }

    @Test fun `a story moves between sprints and lists`() {
        val link = MinorChanges.moveStory(Sample.concept, 2, sprint.stories)
        assertEquals(listOf(11L, 12L, 13L, 20L), sprint.after(link).stories.map { it.id })
        assertEquals(4, sprint.after(link).stories.last().orderIndex)
        assertEquals(2L, reduceStories(Sample.stories, link)!!.first { it.id == 20L }.sprintId)
        val unlink = MinorChanges.moveStory(Sample.chat, null, emptyList())
        assertEquals(listOf(12L, 13L), sprint.after(unlink).stories.map { it.id })
        assertEquals(null, reduceStories(Sample.stories, unlink)!!.first { it.id == 11L }.sprintId)
    }

    @Test fun `saving a story changes everything but its slide`() {
        val input = Sample.chat.toInput().copy(title = " Nieuw ", number = "", acceptance = listOf(CriterionInput("Een"), CriterionInput(" ")), evidence = emptyList())
        val saved = sprint.after(MinorChanges.saveStory(Sample.chat, input)).stories.first()
        assertEquals("Nieuw" to null, saved.title to saved.storyNumber)
        assertEquals(listOf("Een"), saved.criteriaOf(ACCEPTANCE).map { it.text })
        assertTrue(saved.criteria.all { Ids.isTemporary(it.id) })
        assertEquals(Sample.chat.presentationData, saved.presentationData)
        assertEquals(1, saved.orderIndex)
    }

    @Test fun `order, ticks and deletion`() {
        assertEquals(listOf(13L, 11L, 12L), sprint.after(MinorChanges.reorderStories(2, listOf(13, 11, 12))).stories.map { it.id })
        val ticked = sprint.after(MinorChanges.toggleCriterion(Sample.ethics.criteria[1], true))
        assertTrue(ticked.stories[1].criteria[1].isCompleted)
        assertEquals(listOf(11L, 13L), sprint.after(MinorChanges.deleteStory(Sample.ethics)).stories.map { it.id })
        val without = reduceStories(Sample.stories, MinorChanges.deleteSprint(Sample.second))!!
        assertEquals(listOf(20L, 11L, 12L, 13L), without.filter { it.sprintId == null }.map { it.id }.sortedBy { listOf(20L, 11L, 12L, 13L).indexOf(it) })
        assertEquals(listOf(null, 1L), reducePeerHelp(Sample.peerHelp, MinorChanges.deleteSprint(Sample.second))!!.map { it.sprintId })
    }

    @Test fun `evaluations, reflection and feedback`() {
        val self = sprint.after(MinorChanges.saveEvaluation(2, SelfEvaluation(0, 4, "NV", "Nog niet")))
        assertEquals("NV" to "Nog niet", self.selfEvaluations[3].level to self.selfEvaluations[3].argumentation)
        assertEquals("V", self.selfEvaluations[0].level)
        val teacher = sprint.after(MinorChanges.saveAssessment(2, TeacherAssessment(0, 1, "V")))
        assertEquals("V", teacher.teacherAssessments[0].assessment)
        val reflection = sprint.after(MinorChanges.saveReflection(2, "whatChange" to "Vroeger")).reflection!!
        assertEquals("Vroeger" to "Bronnen tonen wekt vertrouwen.", reflection.whatChange to reflection.whatLearned)
        val added = sprint.after(MinorChanges.createFeedback(2, Feedback(0, "2026-10-20", "X", "Y", "Z")))
        assertEquals("X", added.feedback.first().fromWhom)
        assertEquals("Q", sprint.after(MinorChanges.updateFeedback(sprint.feedback[0].copy(action = "Q"))).feedback[0].action)
        assertEquals(1, sprint.after(MinorChanges.deleteFeedback(sprint.feedback[0])).feedback.size)
        assertEquals(sprint, Sample.details.getValue(2).after(MinorChanges.saveReflection(1, "whatChange" to "Elders")))
    }

    @Test fun `an import comes in whole`() {
        val file = (readImportFile(pretty(sprintJson(sprint))) as ImportFile.Sprints).sprints.single()
        val new = MinorChanges.importNew(file, "4", "Sprint 4", Sample.vacations)
        val made = reduceSprint(new.newId!!, null, new)!!
        assertEquals("4" to "Sprint 4", made.sprintNumber to made.name)
        assertEquals(sprint.stories.map { it.title }, made.stories.map { it.title })
        assertEquals(Sample.stories.size + 3, reduceStories(Sample.stories, new)!!.size)
        val over = MinorChanges.importInto(Sample.details.getValue(1), file, true, Sample.vacations)
        assertEquals(sprint.stories.map { it.title }, Sample.details.getValue(1).after(over).stories.map { it.title })
        val more = MinorChanges.importInto(Sample.details.getValue(1), file, false, Sample.vacations)
        assertEquals(4, Sample.details.getValue(1).after(more).stories.size)
        assertEquals("1", Sample.details.getValue(1).after(more).sprintNumber)
    }

    @Test fun `a standard type gets its own row when it changes`() {
        val change = MinorChanges.updateType(DEFAULT_STORY_TYPES[1].copy(name = "Onderzoek"))
        val types = reduceTypes(Sample.types, change)!!
        assertEquals(listOf("US", "RS", "LS", "TS"), types.map { it.code })
        assertEquals("Onderzoek" to change.newId, types[1].name to types[1].id)
        assertTrue(types[1].isDefault)
        assertEquals(DEFAULT_STORY_TYPES[1], reduceTypes(types, MinorChanges.deleteType(types[1]))!![1])
        assertEquals(3, reduceTypes(Sample.types, MinorChanges.deleteType(Sample.types[3]))!!.size)
    }
}
