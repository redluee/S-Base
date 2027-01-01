package nl.sbase.resume

import kotlinx.serialization.json.JsonNull
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val jobs = Samples.experiences

    @Test
    fun `formats periods with Dutch months`() {
        assertEquals("Februari 2026", formatMonthYear(2, 2026))
        assertEquals("Februari 2024 – HEDEN", formatPeriod(jobs[0]))
        assertEquals("September 2021 – Januari 2024", formatPeriod(jobs[1]))
    }

    @Test
    fun `snaps to values the server accepts`() {
        for (raw in listOf(10f, 52.5f, 71f, 74f, 99f)) COLUMN_WIDTH.snap(raw).let { assertTrue(it % 5 == 0 && it in 50..80) }
        assertEquals(75, COLUMN_WIDTH.snap(74f))
        assertEquals(5, COLUMN_WIDTH.stops)
    }

    @Test
    fun `a period has to make sense`() {
        assertEquals("resume.endBeforeStart", periodProblem(jobs[1].copy(endYear = 2020)))
        assertEquals("resume.invalidStartYear", periodProblem(jobs[1].copy(startYear = 12)))
        assertEquals("resume.invalidEndYear", periodProblem(jobs[1].copy(endYear = 0)))
        assertNull(periodProblem(jobs[1]))
        assertNull(periodProblem(jobs[0]))
    }

    @Test
    fun `selection keeps the order of the other kind`() {
        val selected = Samples.full.selected
        val moved = selected.ordered(Kind.Experience, listOf(13, 11, 12))
        assertEquals(listOf(13L, 11L, 12L, 21L, 22L), moved.map { it.refId })
        assertEquals(4, moved.toggled(Kind.Education, 21).size)
        assertEquals(21L, moved.toggled(Kind.Education, 21).toggled(Kind.Education, 21).last().refId)
    }

    @Test
    fun `addresses without a scheme get one and file names are plain`() {
        assertEquals("https://example.com", toExternalHref(" example.com "))
        assertEquals("mailto:a@example.com", toExternalHref("mailto:a@example.com"))
        assertEquals("CV  Zo.pdf", pdfName("CV / Zoë"))
        assertEquals("cv.pdf", pdfName("é"))
    }

    @Test
    fun `a new cv has everything and can be edited before it is sent`() {
        val id = Ids.next()
        val create = ResumeChanges.create("Nieuw", Samples.full.selected, id)
        val made = reduceResume(null, create, id)!!
        assertEquals("Nieuw", made.resume.name)
        assertEquals(Samples.full.selected, made.selected)
        val edited = reduceResume(made, ResumeChanges.settings(made.resume, "leftWidthPct" to 60, "swapColumns" to true), id)!!
        assertEquals(60, edited.resume.leftWidthPct)
        assertTrue(edited.resume.swapColumns)
        val fewer = reduceResume(edited, ResumeChanges.items(edited.resume, listOf(Selected(Kind.Education, 21, "Anders"))), id)!!
        assertEquals(listOf(Selected(Kind.Education, 21, "Anders")), fewer.selected)
        assertEquals(listOf(id, 1L), reduceResumes(listOf(Samples.resume), create)!!.map { it.id })
        assertEquals("CV algemeen (kopie)", reduceResumes(listOf(Samples.resume), ResumeChanges.duplicate(Samples.resume, null))!!.first().name)
    }

    @Test
    fun `a removed job leaves every cv`() {
        val change = ResumeChanges.removeItem(Kind.Experience, jobs[0])
        assertEquals(listOf(12L, 13L), reduceLibrary(jobs, change, Kind.Experience)!!.map { it.id })
        assertEquals(Samples.educations, reduceLibrary(Samples.educations, change, Kind.Education))
        assertEquals(4, reduceResume(Samples.full, change, 1)!!.selected.size)
    }

    @Test
    fun `library stays sorted and current jobs have no end`() {
        val change = ResumeChanges.editItem(Kind.Experience, jobs[2].copy(startYear = 2025, isCurrent = true))
        assertEquals(JsonNull, change.body!!["endYear"])
        val rows = reduceLibrary(jobs, change, Kind.Experience)!!
        assertEquals(13L, rows[0].id)
        assertNull(rows[0].endYear)
    }

    @Test
    fun `profile shows edits and a photo of the phone`() {
        val links = listOf(mapOf("label" to "Site", "url" to ""), mapOf("label" to " Werk ", "url" to "example.com"))
        assertEquals(listOf(ResumeLink("Werk", "example.com")), reduceProfile(Samples.profile, ResumeChanges.profile("links" to links))!!.links)
        val file = LocalFile("t1", "a.jpg", "image/jpeg")
        val withPhoto = reduceProfile(null, ResumeChanges.photo(file))!!
        assertEquals(file.url, withPhoto.photoPath)
        assertNull(reduceProfile(withPhoto, ResumeChanges.removePhoto())!!.photoPath)
        assertEquals(Samples.profile, reduceProfile(Samples.profile, Change("resume", "other", "POST", "/x", body())))
    }
}
