package nl.sbase.workout

import java.time.Instant
import kotlin.math.abs
import kotlin.math.max
import nl.sbase.core.ui.Dates

// Port of `backend/src/shared/workout.ts`.

const val DEFAULT_CATEGORY = "Free Weights"
const val DEFAULT_SETS = 3
const val DEFAULT_REPS = 10
const val DEFAULT_REST_SECONDS = 90
const val MAX_SETS = 50
const val MAX_EXERCISES = 100
const val SPORT_NAME_LIMIT = 40
const val SPORT_BACKDATE_DAYS = 366L
const val QUICK_START_ICON = "zap"
const val QUICK_START_NAME = "Vrije training"

val EXERCISE_CATEGORIES = listOf("Free Weights", "Machines", "Bodyweight", "Cardio", "Functional")

val WORKOUT_ICONS = listOf(
    "dumbbell", "biceps", "weight", "person", "footprints", "snowflake", "flower", "activity", "heart-pulse", "zap", "flame",
    "bike", "waves", "mountain", "timer", "hourglass", "gauge", "repeat", "target", "trophy", "medal", "crown", "rocket",
    "shield", "swords", "volleyball", "sun", "moon", "wind", "battery-charging",
)

/** What can be picked, by kind. From `exercise-category-selector.tsx`. */
val EQUIPMENT_BY_CATEGORY = linkedMapOf(
    "Bodyweight" to listOf("Bodyweight", "Suspension Trainer", "Weighted Vest", "Assisted Machine"),
    "Free Weights" to listOf("Barbell", "Dumbbell", "Kettlebell", "Hex Bar", "Weight Plate"),
    "Machines" to listOf("Machine", "Cable", "Smith Machine"),
    "Functional" to listOf("Resistance Band", "Medicine Ball", "Swiss Ball", "Sandbag", "Sled", "Plyo Box", "Ball"),
    "Cardio" to listOf("Cardio Machine"),
)

enum class Tracking { Resistance, Bodyweight, Cardio, Isometric }

private val CATEGORY_ALIASES = mapOf(
    "free weights" to "Free Weights", "freeweights" to "Free Weights", "resistance" to "Free Weights",
    "machines" to "Machines", "machine" to "Machines", "bodyweight" to "Bodyweight", "cardio" to "Cardio",
    "functional" to "Functional", "isometric" to "Functional",
)

private val EQUIPMENT_ALIASES = mapOf(
    "barbell" to "Barbell", "dumbbell" to "Dumbbell", "kettlebell" to "Kettlebell", "cable" to "Cable",
    "machine" to "Machine", "band" to "Resistance Band", "ball" to "Medicine Ball", "bal" to "Medicine Ball",
)

fun normalizeCategory(raw: String?): String = CATEGORY_ALIASES[raw.orEmpty().trim().lowercase()] ?: DEFAULT_CATEGORY

fun trackingKind(category: String?): Tracking = when (normalizeCategory(category)) {
    "Bodyweight" -> Tracking.Bodyweight
    "Cardio" -> Tracking.Cardio
    "Functional" -> Tracking.Isometric
    else -> Tracking.Resistance
}

fun normalizeEquipment(raw: String?): String? {
    val value = raw.orEmpty().trim()
    if (value.lowercase() in setOf("", "none", "null", "undefined")) return null
    return EQUIPMENT_ALIASES[value.lowercase()] ?: value
}

/** Equipment is stored as one text with commas. */
fun equipmentList(raw: String?): List<String> = raw.orEmpty().split(',').mapNotNull(::normalizeEquipment).distinct()

fun exerciseKey(name: String) = name.trim().lowercase()

fun signedWeight(weight: Double?, assisted: Boolean): Double? = weight?.let { if (assisted) -abs(it) else it }

fun effectiveVolume(weight: Double?, reps: Int?): Double = max(0.0, weight ?: 0.0) * (reps ?: 0)

fun highestCompletedWeight(sets: List<SessionSet>): Double? = sets.filter { it.completed != 0 }.mapNotNull { it.weight }.maxOrNull()

interface Timed {
    val startedAt: String
    val completedAt: String?
    val pausedAt: String?
    val pausedSeconds: Int
}

fun Timed.activeSeconds(now: Instant = Instant.now()): Long {
    val start = Dates.moment(startedAt)?.toEpochMilli() ?: return 0
    Dates.moment(completedAt)?.let { return max(0L, it.toEpochMilli() - start) / 1000 }
    val pausedFor = Dates.moment(pausedAt)?.let { max(0L, now.toEpochMilli() - it.toEpochMilli()) } ?: 0
    return max(0L, now.toEpochMilli() - start - pausedFor - pausedSeconds * 1000L) / 1000
}

// Icons, from `templates/template-meta.ts`.

private val ICON_KEYWORDS = listOf(
    "flower" to listOf("mobility", "mobiliteit", "stretch", "yoga", "flex"),
    "heart-pulse" to listOf("cardio", "run", "hardlo", "conditie"),
    "bike" to listOf("fiets", "bike", "cycl"),
    "footprints" to listOf("leg", "been", "benen", "lower", "onder", "squat", "glute", "bil", "kuit", "calf"),
    "person" to listOf("back", "rug", "pull", "trek"),
    "biceps" to listOf("bicep", "arm"),
    "dumbbell" to listOf("upper", "boven", "chest", "borst", "push", "schouder", "shoulder", "tricep"),
)

fun guessWorkoutIcon(name: String, muscles: String? = null): String {
    val text = "$name ${muscles.orEmpty()}".lowercase()
    return ICON_KEYWORDS.firstOrNull { (_, words) -> words.any { it in text } }?.first ?: "flame"
}

fun templateIcon(icon: String?, name: String, muscles: String?) = icon?.takeIf { it in WORKOUT_ICONS } ?: guessWorkoutIcon(name, muscles)

fun sessionIcon(templateId: Long?, templateIcon: String?, name: String?) = when {
    templateId == null -> QUICK_START_ICON
    templateIcon in WORKOUT_ICONS -> templateIcon!!
    else -> guessWorkoutIcon(name.orEmpty())
}

fun splitMuscleGroups(value: String?): List<String> =
    value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

// Running workouts, from `session/session-conflict.ts`.

/** What happens to a running workout when another one starts. [Review]: it stood open for hours, so look at the duration first. */
enum class ConflictResolution { Complete, Review, Delete }

private const val LONG_SESSION_SECONDS = 4 * 3600

fun conflictResolution(running: SessionItem, now: Instant = Instant.now()): ConflictResolution = when {
    running.completedSetsCount == 0 -> ConflictResolution.Delete
    running.activeSeconds(now) > LONG_SESSION_SECONDS -> ConflictResolution.Review
    else -> ConflictResolution.Complete
}

/** For searching: "bench press", "Bench-press" and "benchpress" are the same. */
fun searchable(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
    .filter { it.isLetterOrDigit() }.lowercase()
