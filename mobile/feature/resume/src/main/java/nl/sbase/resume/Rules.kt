package nl.sbase.resume

import kotlin.math.roundToInt

/** Ported from `backend/src/shared/resume.ts`, `resume-clean.ts` and `frontend/src/app/resume/resume.ts`. */
data class StepRange(val min: Int, val max: Int, val step: Int) {
    fun snap(value: Float): Int = ((value / step).roundToInt() * step).coerceIn(min, max)
    val stops get() = (max - min) / step - 1
}

val COLUMN_WIDTH = StepRange(50, 80, 5)
val FONT_SCALE = StepRange(80, 140, 5)
const val SECTIONS_MAX = 5
const val DESCRIPTION_MAX = 2000
const val DESCRIPTION_ADVISED = 250
const val GOOGLE_PREFIX = "google:"

private val FAMILY = Regex("[A-Za-z0-9][A-Za-z0-9 ]{1,58}")
fun isGoogleFamily(name: String) = FAMILY.matches(name)

data class CuratedFont(val id: String, val label: String)

val CURATED_FONTS = listOf(
    CuratedFont("carlito", "Carlito (Calibri)"),
    CuratedFont("inter", "Inter"),
    CuratedFont("lato", "Lato"),
    CuratedFont("merriweather", "Merriweather"),
    CuratedFont("playfair-display", "Playfair Display"),
    CuratedFont("source-serif", "Source Serif"),
    CuratedFont("space-grotesk", "Space Grotesk"),
    CuratedFont("epilogue", "Epilogue"),
)

fun fontLabel(value: String) =
    CURATED_FONTS.firstOrNull { it.id == value }?.label ?: value.removePrefix(GOOGLE_PREFIX)

val MONTHS = listOf(
    "Januari", "Februari", "Maart", "April", "Mei", "Juni",
    "Juli", "Augustus", "September", "Oktober", "November", "December",
)

fun formatMonthYear(month: Int?, year: Int?): String = when {
    year == null || year == 0 -> ""
    month == null -> year.toString()
    else -> "${MONTHS.getOrElse(month - 1) { "" }} $year".trim()
}

fun formatPeriod(item: LibraryItem): String {
    val start = formatMonthYear(item.startMonth, item.startYear)
    val end = if (item.isCurrent) "HEDEN" else formatMonthYear(item.endMonth, item.endYear)
    return if (end.isEmpty()) start else "$start – $end"
}

private fun sortKey(item: LibraryItem): Long {
    val end = if (item.isCurrent) 9999L * 12 + 12 else (item.endYear ?: 0) * 12L + (item.endMonth ?: 0)
    return (item.startYear * 12L + item.startMonth) * 1_000_000 + end
}

/** Newest first, as the server sorts them. */
fun sorted(items: List<LibraryItem>) = items.sortedByDescending(::sortKey)

/** What a period needs before it can be saved, as a text key, or null when it is fine. */
fun periodProblem(item: LibraryItem): String? {
    fun okYear(year: Int?) = year != null && year in 1950..2100
    return when {
        !okYear(item.startYear) -> "resume.invalidStartYear"
        item.isCurrent -> null
        !okYear(item.endYear) -> "resume.invalidEndYear"
        item.endYear!! * 12 + (item.endMonth ?: 0) < item.startYear * 12 + item.startMonth -> "resume.endBeforeStart"
        else -> null
    }
}

fun cleanLinks(links: List<ResumeLink>) =
    links.map { ResumeLink(it.label.trim(), it.url.trim()) }.filter { it.label.isNotEmpty() && it.url.isNotEmpty() }

fun cleanSections(sections: List<ResumeSection>) = sections.take(SECTIONS_MAX).map { section ->
    section.copy(title = section.title.trim().take(60), items = section.items.map { it.trim() }.filter { it.isNotEmpty() })
}

private val HAS_SCHEME = Regex("^([a-z][a-z0-9+.-]*:|/|#).*", RegexOption.IGNORE_CASE)

fun toExternalHref(url: String): String {
    val clean = url.trim()
    return if (clean.isEmpty() || HAS_SCHEME.matches(clean)) clean else "https://$clean"
}

fun detailRows(profile: Profile) = listOf(
    "Woonplaats" to profile.residence,
    "Telefoonnummer" to profile.phone,
    "Email" to profile.email,
    "Geboortedatum" to profile.birthDate,
    "Rijbewijs" to profile.drivingLicense,
).filter { it.second.isNotEmpty() }

fun pdfName(name: String) = (name.replace(Regex("[^a-zA-Z0-9-_ ]+"), "").trim().ifEmpty { "cv" }) + ".pdf"

/** The selection with [refId] added at the end or taken out. */
fun List<Selected>.toggled(kind: Kind, refId: Long): List<Selected> =
    if (any { it.kind == kind && it.refId == refId }) filterNot { it.kind == kind && it.refId == refId }
    else this + Selected(kind, refId)

/** The selection with the items of [kind] in the order of [refIds]. */
fun List<Selected>.ordered(kind: Kind, refIds: List<Long>): List<Selected> {
    val own = filter { it.kind == kind }.sortedBy { item -> refIds.indexOf(item.refId).let { if (it < 0) Int.MAX_VALUE else it } }
    val others = filter { it.kind != kind }
    return if (kind == Kind.Experience) own + others else others + own
}
