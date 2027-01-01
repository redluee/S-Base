package nl.sbase.workout

import kotlinx.serialization.Serializable

@Serializable
data class TemplateItem(
    val templateId: Long,
    val name: String,
    val description: String? = null,
    val targetMuscleGroups: String? = null,
    val estimatedTime: Int? = null,
    val icon: String? = null,
    val exerciseCount: Int = 0,
) {
    val shownIcon get() = templateIcon(icon, name, targetMuscleGroups)
}

@Serializable
data class TemplateExercise(
    val exerciseName: String = "",
    val category: String? = null,
    val defaultSets: Int = DEFAULT_SETS,
    val defaultReps: Int? = null,
    val defaultWeight: Double? = null,
    val defaultDistance: Double? = null,
    val defaultDuration: Int? = null,
    val defaultRpe: Double? = null,
    val defaultHeartRate: Int? = null,
    val defaultRestTime: Int? = null,
    val equipment: String? = null,
    val perSide: Int = 0,
    val isAssisted: Int = 0,
)

@Serializable
data class Template(
    val templateId: Long,
    val name: String,
    val description: String? = null,
    val targetMuscleGroups: String? = null,
    val estimatedTime: Int? = null,
    val icon: String? = null,
    val exercises: List<TemplateExercise> = emptyList(),
) {
    val shownIcon get() = templateIcon(icon, name, targetMuscleGroups)
    fun item() = TemplateItem(templateId, name, description, targetMuscleGroups, estimatedTime, icon, exercises.size)
}

@Serializable
data class SessionSet(
    val setNumber: Int = 1,
    val reps: Int? = null,
    val weight: Double? = null,
    val distance: Double? = null,
    val duration: Int? = null,
    val rpe: Double? = null,
    val heartRate: Int? = null,
    val completed: Int = 0,
    /** The fields that were typed by hand, with commas. */
    val editedFields: String? = null,
) {
    val done get() = completed == 1
}

/** The values of the template that a set is measured against. */
@Serializable
data class SetTarget(
    val defaultReps: Int? = null,
    val defaultWeight: Double? = null,
    val defaultDistance: Double? = null,
    val defaultDuration: Int? = null,
    val defaultRpe: Double? = null,
    val defaultHeartRate: Int? = null,
    val defaultRestTime: Int? = null,
    val perSide: Int? = null,
    val isAssisted: Int? = null,
)

@Serializable
data class SessionExercise(
    val exerciseName: String = "",
    val sortOrder: Int = 0,
    val category: String? = null,
    val equipment: String? = null,
    val perSide: Int? = null,
    val isAssisted: Int? = null,
    val restTime: Int? = null,
    val sets: List<SessionSet> = emptyList(),
    val templateExercise: SetTarget? = null,
) {
    val assisted get() = (isAssisted ?: templateExercise?.isAssisted ?: 0) != 0
    val bothSides get() = (perSide ?: templateExercise?.perSide ?: 0) != 0
    val rest get() = restTime ?: templateExercise?.defaultRestTime ?: DEFAULT_REST_SECONDS
    val finished get() = sets.isNotEmpty() && sets.all { it.done }
}

@Serializable
data class Session(
    val sessionId: Long,
    val templateId: Long? = null,
    val name: String? = null,
    val notes: String? = null,
    override val startedAt: String,
    override val completedAt: String? = null,
    override val pausedAt: String? = null,
    override val pausedSeconds: Int = 0,
    val templateIcon: String? = null,
    val exercises: List<SessionExercise> = emptyList(),
) : Timed {
    val isActive get() = completedAt == null
    val shownIcon get() = sessionIcon(templateId, templateIcon, name)
    val volume get() = exercises.sumOf { it.volume }
    val doneSets get() = exercises.sumOf { exercise -> exercise.sets.count { it.done } }
    val totalSets get() = exercises.sumOf { it.sets.size }

    fun item() = SessionItem(
        sessionId, templateId, name, notes, startedAt, completedAt, pausedAt, pausedSeconds, templateIcon,
        exercises.size, doneSets, totalSets, volume,
    )
}

val SessionExercise.volume get() = sets.filter { it.done }.sumOf { effectiveVolume(it.weight, it.reps) }

@Serializable
data class SessionItem(
    val sessionId: Long,
    val templateId: Long? = null,
    val name: String? = null,
    val notes: String? = null,
    override val startedAt: String,
    override val completedAt: String? = null,
    override val pausedAt: String? = null,
    override val pausedSeconds: Int = 0,
    val templateIcon: String? = null,
    val exerciseCount: Int = 0,
    val completedSetsCount: Int = 0,
    val totalSetsCount: Int = 0,
    val volume: Double = 0.0,
) : Timed {
    val isActive get() = completedAt == null
    val shownIcon get() = sessionIcon(templateId, templateIcon, name)
}

@Serializable
data class Sport(val sportId: Long, val name: String, val icon: String = "other", val hidden: Boolean = false)

@Serializable
data class SportDay(val date: String, val sportId: Long)

@Serializable
data class WorkoutDay(val sessionId: Long, val name: String? = null, val date: String)

@Serializable
data class ActivityHistory(
    val sports: List<Sport> = emptyList(),
    val sportDays: List<SportDay> = emptyList(),
    val workouts: List<WorkoutDay> = emptyList(),
) {
    val visibleSports get() = sports.filterNot { it.hidden }
}

@Serializable
data class ExerciseItem(
    val name: String,
    val equipment: String? = null,
    val equipments: List<String> = emptyList(),
    val category: String? = null,
    val categories: List<String> = emptyList(),
) {
    val allEquipment get() = equipments.ifEmpty { listOfNotNull(equipment) }.mapNotNull(::normalizeEquipment)
    val allCategories get() = categories.ifEmpty { listOfNotNull(category) }.ifEmpty { listOf(DEFAULT_CATEGORY) }
    val shownCategory get() = normalizeCategory(category ?: categories.firstOrNull())
}

@Serializable
data class ProgressSession(
    val sessionId: Long,
    val startedAt: String,
    val sessionName: String? = null,
    val equipment: String? = null,
    val sets: List<SessionSet> = emptyList(),
)

/** Every completed workout with one exercise, oldest first. */
@Serializable
data class ExerciseProgress(
    val exerciseName: String = "",
    val category: String? = null,
    val equipment: String? = null,
    val availableEquipments: List<String> = emptyList(),
    val sessions: List<ProgressSession> = emptyList(),
)

@Serializable
data class ExerciseRecord(
    val exerciseName: String,
    /** weight, assistance, distance, duration or reps. */
    val type: String,
    val value: Double,
    val reps: Int? = null,
    val sessionId: Long? = null,
    val startedAt: String = "",
)

@Serializable
data class PersonalRecord(
    val type: String,
    val exerciseName: String? = null,
    val prevValue: Double = 0.0,
    val newValue: Double = 0.0,
    val unit: String = "",
    val assisted: Boolean = false,
)

@Serializable
data class MeasurementPhoto(val photoId: Long, val filePath: String)

@Serializable
data class Measurement(
    val measurementId: Long,
    val date: String,
    val height: Double? = null,
    val weight: Double? = null,
    val bodyFat: Double? = null,
    val skeletalMuscle: Double? = null,
    val fatMass: Double? = null,
    val waist: Double? = null,
    val chest: Double? = null,
    val hips: Double? = null,
    val biceps: Double? = null,
    val thighs: Double? = null,
    val shoulders: Double? = null,
    val neck: Double? = null,
    val calves: Double? = null,
    val photos: List<MeasurementPhoto> = emptyList(),
)
