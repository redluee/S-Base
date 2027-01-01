package nl.sbase.resume

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Kind {
    @SerialName("experience") Experience,
    @SerialName("education") Education;

    /** The name in addresses and bodies. */
    val wire get() = name.lowercase()
    val path get() = "/resume/${wire}s"
}

@Serializable
data class ResumeLink(val label: String = "", val url: String = "")

@Serializable
data class ResumeSection(val id: String, val title: String = "", val items: List<String> = emptyList())

@Serializable
data class Profile(
    val fullName: String = "",
    val headline: String = "",
    val photoPath: String? = null,
    val photoShape: String = "circle",
    val residence: String = "",
    val phone: String = "",
    val email: String = "",
    val birthDate: String = "",
    val drivingLicense: String = "",
    val links: List<ResumeLink> = emptyList(),
    val sections: List<ResumeSection> = emptyList(),
)

/** A job or a study. Only the two fields of its own kind are filled. */
@Serializable
data class LibraryItem(
    val id: Long,
    val jobTitle: String = "",
    val company: String = "",
    val degree: String = "",
    val institution: String = "",
    val place: String = "",
    val startMonth: Int = 1,
    val startYear: Int = 2000,
    val endMonth: Int? = null,
    val endYear: Int? = null,
    val isCurrent: Boolean = false,
    val description: String = "",
) {
    fun title(kind: Kind) = if (kind == Kind.Experience) jobTitle else degree
    fun organization(kind: Kind) = if (kind == Kind.Experience) company else institution
    fun whereabouts(kind: Kind) = listOf(organization(kind), place).filter { it.isNotBlank() }.joinToString(", ")
}

@Serializable
data class Resume(
    val id: Long,
    val name: String = "",
    val titleFont: String = "carlito",
    val textFont: String = "carlito",
    val accentColor: String = "#1f7bc4",
    val leftWidthPct: Int = 70,
    val swapColumns: Boolean = false,
    val titleScalePct: Int = 100,
    val textScalePct: Int = 100,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class Selected(val kind: Kind, val refId: Long, val descriptionOverride: String? = null)

/** The answer also holds the profile and the written out items; the screens take those from their own documents. */
@Serializable
data class ResumeFull(val resume: Resume, val selected: List<Selected> = emptyList())

/** One job or study as it appears on a CV. */
data class Entry(val item: LibraryItem, val kind: Kind, val description: String)

/** Everything that is printed. */
data class CvContent(val resume: Resume, val profile: Profile, val experiences: List<Entry>, val educations: List<Entry>)

fun cvContent(full: ResumeFull, profile: Profile, experiences: List<LibraryItem>, educations: List<LibraryItem>): CvContent {
    fun entries(kind: Kind, library: List<LibraryItem>) = full.selected.filter { it.kind == kind }.mapNotNull { selected ->
        library.firstOrNull { it.id == selected.refId }?.let { Entry(it, kind, selected.descriptionOverride ?: it.description) }
    }
    return CvContent(full.resume, profile, entries(Kind.Experience, experiences), entries(Kind.Education, educations))
}
