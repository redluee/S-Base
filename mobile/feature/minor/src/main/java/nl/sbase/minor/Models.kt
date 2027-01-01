package nl.sbase.minor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class SprintStatus(val key: String) {
    @SerialName("planned") Planned("planned"),
    @SerialName("active") Active("active"),
    @SerialName("completed") Completed("completed"),
}

@Serializable
enum class StoryStatus(val key: String, val text: String) {
    @SerialName("todo") Todo("todo", "To Do"),
    @SerialName("in_progress") InProgress("in_progress", "Bezig"),
    @SerialName("done") Done("done", "Voltooid");

    val next get() = entries[(ordinal + 1) % entries.size]
}

const val ACCEPTANCE = "acceptance"
const val QUALITY = "quality"
val CRITERION_TYPES = listOf(ACCEPTANCE, QUALITY)
val EVIDENCE_TYPES = listOf("link", "github", "document", "app")
val SELF_LEVELS = listOf("V", "NV", "-")
val TEACHER_LEVELS = listOf("V", "O", "-")
const val NOT_RATED = "-"

/** What the sprint list and the full sprint have in common. */
interface SprintInfo {
    val id: Long
    val sprintNumber: String
    val name: String
    val startDate: String
    val endDate: String
    val durationDays: Int
    val showAndGrowDate: String
    val extendedDays: Int
    val extensionReason: String?
    val status: SprintStatus
}

@Serializable
data class Sprint(
    override val id: Long,
    override val sprintNumber: String = "",
    override val name: String = "",
    override val startDate: String = "",
    override val endDate: String = "",
    override val durationDays: Int = DEFAULT_SPRINT_DAYS,
    override val showAndGrowDate: String = "",
    override val extendedDays: Int = 0,
    override val extensionReason: String? = null,
    override val status: SprintStatus = SprintStatus.Planned,
) : SprintInfo

@Serializable
data class SprintFull(
    override val id: Long,
    override val sprintNumber: String = "",
    override val name: String = "",
    override val startDate: String = "",
    override val endDate: String = "",
    override val durationDays: Int = DEFAULT_SPRINT_DAYS,
    override val showAndGrowDate: String = "",
    override val extendedDays: Int = 0,
    override val extensionReason: String? = null,
    override val status: SprintStatus = SprintStatus.Planned,
    val stories: List<Story> = emptyList(),
    val selfEvaluations: List<SelfEvaluation> = emptyList(),
    val teacherAssessments: List<TeacherAssessment> = emptyList(),
    val feedback: List<Feedback> = emptyList(),
    val reflection: Reflection? = null,
) : SprintInfo {
    val head get() = Sprint(id, sprintNumber, name, startDate, endDate, durationDays, showAndGrowDate, extendedDays, extensionReason, status)

    fun with(head: Sprint) = copy(
        id = head.id, sprintNumber = head.sprintNumber, name = head.name, startDate = head.startDate, endDate = head.endDate,
        durationDays = head.durationDays, showAndGrowDate = head.showAndGrowDate, extendedDays = head.extendedDays,
        extensionReason = head.extensionReason, status = head.status,
    )
}

@Serializable
data class Criterion(
    val id: Long,
    val type: String = ACCEPTANCE,
    val orderIndex: Int = 0,
    val indent: Int = 0,
    val text: String = "",
    val isCompleted: Boolean = false,
)

@Serializable
data class Evidence(val id: Long, val type: String = "link", val title: String = "", val url: String = "")

@Serializable
data class Story(
    val id: Long,
    val sprintId: Long? = null,
    val storyTypeCode: String = "US",
    val storyNumber: String? = null,
    val title: String = "",
    val asA: String? = null,
    val iWant: String? = null,
    val soThat: String? = null,
    val learningOutcomes: List<Int> = emptyList(),
    val status: StoryStatus = StoryStatus.Todo,
    val orderIndex: Int = 0,
    /** Kept as it came, so fields that this app does not know survive an edit. See [nl.sbase.minor.present.slideOf]. */
    val presentationData: JsonObject? = null,
    val criteria: List<Criterion> = emptyList(),
    val evidence: List<Evidence> = emptyList(),
) {
    fun criteriaOf(type: String) = criteria.filter { it.type == type }
}

@Serializable
data class SelfEvaluation(val id: Long = 0, val learningOutcome: Int, val level: String = NOT_RATED, val argumentation: String? = null)

@Serializable
data class TeacherAssessment(
    val id: Long = 0,
    val learningOutcome: Int,
    val assessment: String = NOT_RATED,
    val notes: String? = null,
    val evaluatedAt: String? = null,
)

@Serializable
data class Feedback(
    val id: Long,
    val date: String = "",
    val fromWhom: String = "",
    val feedback: String = "",
    val action: String = "",
    val orderIndex: Int = 0,
)

@Serializable
data class Reflection(
    val id: Long = 0,
    val date: String = "",
    val whatLearned: String? = null,
    val whatRetained: String? = null,
    val whatChange: String? = null,
)

@Serializable
data class Vacation(val id: Long, val name: String = "", val startDate: String = "", val endDate: String = "")

@Serializable
data class DefaultCriterion(val text: String, val indent: Int = 0)

@Serializable
data class StoryType(
    val id: Long,
    val code: String,
    val name: String = "",
    val description: String? = null,
    val color: String? = null,
    val isDefault: Boolean = false,
    val defaultQualityCriteria: List<DefaultCriterion> = emptyList(),
)

@Serializable
data class PeerHelp(
    val id: Long,
    val sprintId: Long? = null,
    val date: String = "",
    val peerName: String = "",
    val description: String = "",
    val links: String? = null,
)

@Serializable
data class Settings(val portfolioUrl: String? = null, val lastName: String? = null)

@Serializable
data class Warnings(val fewLearningOutcomes: Boolean = false, val missingLU5: Boolean = false, val uniqueLUsCount: Int = 0)

@Serializable
data class DashboardStats(
    val activeSprint: Sprint? = null,
    val nextShowAndGrowDate: String? = null,
    val daysUntilShowAndGrow: Int? = null,
    val officialPasses: Map<Int, Int> = emptyMap(),
    val projectedPasses: Map<Int, Int> = emptyMap(),
    val totalSprints: Int = 0,
    val activeSprintWarnings: Warnings? = null,
    val recentPeerHelp: List<PeerHelp> = emptyList(),
)
