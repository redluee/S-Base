package nl.sbase.resume

import android.graphics.Bitmap
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.resume.pdf.CvPdf
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Sends every kind of change to a real backend and compares what the phone showed with what the server made of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveTest {
    private val core by lazy { liveCore() }

    private suspend fun send(vararg changes: Change) {
        changes.forEach { core.store.submit(it) }
        Outbox(core.api, core.store).flush()
        val refused = core.store.pending.value.map { "${it.change.kind}: ${it.row.error}" }
        assertEquals(emptyList<String>(), refused)
    }

    private suspend fun <T : Any> sameAfterRefresh(doc: Doc<T>, tidy: (T) -> Any = { it }) {
        val shown = core.store.peek(doc)!!
        assertNull(core.store.refresh(doc))
        assertEquals(tidy(shown), tidy(core.store.peek(doc)!!))
    }

    @Test
    fun everything() = runBlocking {
        for (doc in ResumeFeature().prefetch()) assertNull(doc.path, core.store.refresh(doc))
        val job = Samples.experiences[0].copy(id = Ids.next(), jobTitle = "Test " + UUID.randomUUID().toString().take(8))
        val study = Samples.educations[1].copy(id = Ids.next(), degree = " Testopleiding ")
        val cvId = Ids.next()
        // Everything at once, as after a day offline: the CV refers to rows that have no real id yet.
        val temporary = Resume(cvId, "Test-CV")
        send(
            ResumeChanges.createItem(Kind.Experience, job),
            ResumeChanges.createItem(Kind.Education, study),
            ResumeChanges.create("Test-CV", emptyList(), cvId),
            ResumeChanges.settings(temporary, "titleFont" to "lato", "leftWidthPct" to 65, "accentColor" to "#0f766e"),
            ResumeChanges.settings(temporary, "textScalePct" to 90, "swapColumns" to true, "name" to "Test-CV 2"),
            ResumeChanges.items(temporary, listOf(Selected(Kind.Education, study.id), Selected(Kind.Experience, job.id, "Korter"))),
        )
        val resume = ResumeDocs.resume(core.store.currentId(cvId))
        assertNull(core.store.refresh(resume))
        val full = core.store.peek(resume)!!
        assertEquals("Test-CV 2", full.resume.name)
        assertEquals(listOf(Selected(Kind.Education, core.store.currentId(study.id)), Selected(Kind.Experience, core.store.currentId(job.id), "Korter")), full.selected)
        sameAfterRefresh(ResumeDocs.experiences)
        sameAfterRefresh(ResumeDocs.educations)
        sameAfterRefresh(ResumeDocs.resumes) { rows -> rows.map { it.copy(updatedAt = "", createdAt = "") } }

        val saved = core.store.peek(ResumeDocs.experiences)!!.first { it.id == core.store.currentId(job.id) }
        val copy = Ids.next()
        send(
            ResumeChanges.editItem(Kind.Experience, saved.copy(isCurrent = false, endMonth = 3, endYear = 2026, place = "Assen")),
            ResumeChanges.items(full.resume, full.selected.reversed()),
            ResumeChanges.settings(full.resume, "name" to "Test-CV 3"),
            ResumeChanges.duplicate(full.resume, full.selected, copy),
        )
        sameAfterRefresh(ResumeDocs.experiences)
        sameAfterRefresh(resume) { it.copy(resume = it.resume.copy(updatedAt = "", createdAt = "")) }
        val duplicate = core.store.peek(ResumeDocs.resumes)!!.first { it.id == core.store.currentId(copy) }
        assertEquals("Test-CV 3 (kopie)", duplicate.name)

        profile()

        send(
            ResumeChanges.removeItem(Kind.Experience, saved), ResumeChanges.removeItem(Kind.Education, study),
            ResumeChanges.remove(full.resume), ResumeChanges.remove(duplicate),
        )
        for (doc in listOf(ResumeDocs.experiences, ResumeDocs.educations)) sameAfterRefresh(doc)
        sameAfterRefresh(ResumeDocs.resumes)
    }

    private suspend fun profile() {
        val before = core.store.peek(ResumeDocs.profile)!!
        val token = UUID.randomUUID().toString()
        File(core.store.uploads, token).outputStream().use { Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val sections = Samples.profile.sections.map { mapOf("id" to it.id, "title" to it.title, "items" to it.items) }
        send(
            ResumeChanges.profile("fullName" to "Robin Voorbeeld", "photoShape" to "square", "birthDate" to "1 januari 2000"),
            ResumeChanges.photo(LocalFile(token, "foto.jpg", "image/jpeg")),
            ResumeChanges.profile("sections" to sections, "links" to listOf(mapOf("label" to "Site", "url" to "example.com"))),
        )
        sameAfterRefresh(ResumeDocs.profile)
        val now = core.store.peek(ResumeDocs.profile)!!
        assertTrue(now.photoPath!!.startsWith("/api/resume/photo/"))
        assertNotNull(CvPdf.of(core).photo(now.photoPath))
        send(
            ResumeChanges.removePhoto(),
            ResumeChanges.profile(
                "fullName" to before.fullName, "photoShape" to before.photoShape, "birthDate" to before.birthDate,
                "sections" to before.sections.map { mapOf("id" to it.id, "title" to it.title, "items" to it.items) },
                "links" to before.links.map { mapOf("label" to it.label, "url" to it.url) },
            ),
        )
        sameAfterRefresh(ResumeDocs.profile)
    }
}
