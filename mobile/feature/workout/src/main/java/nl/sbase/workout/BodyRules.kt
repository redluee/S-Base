package nl.sbase.workout

import java.time.LocalDate
import kotlin.math.round
import nl.sbase.core.ui.Dates

// Port of `(main)/body/body-utils.ts`.

/** Everything that can be measured. [label] is a text key. */
enum class BodyField(val id: String, val label: String, val unit: String, val value: (Measurement) -> Double?) {
    Height("height", "Height", "cm", { it.height }),
    Weight("weight", "Weight", "kg", { it.weight }),
    Fat("bodyFat", "Body Fat", "%", { it.bodyFat }),
    Muscle("skeletalMuscle", "Skeletal Muscle", "kg", { it.skeletalMuscle }),
    FatMass("fatMass", "Fat Mass", "kg", { it.fatMass }),
    Waist("waist", "Middel", "cm", { it.waist }),
    Chest("chest", "Borst", "cm", { it.chest }),
    Hips("hips", "Heupen", "cm", { it.hips }),
    Biceps("biceps", "Biceps", "cm", { it.biceps }),
    Thighs("thighs", "Bovenbenen", "cm", { it.thighs }),
    Shoulders("shoulders", "Schouders", "cm", { it.shoulders }),
    Neck("neck", "Nek", "cm", { it.neck }),
    Calves("calves", "Kuiten", "cm", { it.calves });

    companion object {
        val typed = listOf(Height, Weight, Fat, Muscle)
        val circumferences = entries.drop(5)
    }
}

fun measurementOf(id: Long, date: String, photos: List<MeasurementPhoto>, value: (BodyField) -> Double?) = Measurement(
    id, date, value(BodyField.Height), value(BodyField.Weight), value(BodyField.Fat), value(BodyField.Muscle), value(BodyField.FatMass),
    value(BodyField.Waist), value(BodyField.Chest), value(BodyField.Hips), value(BodyField.Biceps), value(BodyField.Thighs),
    value(BodyField.Shoulders), value(BodyField.Neck), value(BodyField.Calves), photos,
)

fun bmi(weight: Double?, height: Double?): Double? {
    if (weight == null || height == null || weight <= 0 || height <= 0) return null
    return round(weight / (height / 100 * height / 100) * 10) / 10
}

val Measurement.bmi get() = bmi(weight, height)

fun fatMass(weight: Double?, fat: Double?): Double? = if (weight == null || fat == null) null else round(weight * fat / 10) / 10

/** The height that was known on that day, so it only has to be typed once. */
fun knownHeight(day: LocalDate, all: List<Measurement>): Double? =
    all.filter { it.height != null && (Dates.day(it.date) ?: day) <= day }.maxByOrNull { it.date }?.height

/** "14,5% (11,5 kg)" from whichever of both is known. */
fun shareOfWeight(mass: Double?, percent: Double?, weight: Double?): String? {
    val share = percent ?: mass?.let { if (weight != null && weight > 0) it / weight * 100 else null }
    val kilos = mass ?: percent?.let { if (weight != null) weight * it / 100 else null }
    val shareText = share?.let { "${number(it, 1)}%" }
    val kilosText = kilos?.let { "${number(it, 1)} kg" }
    return if (shareText != null && kilosText != null) "$shareText ($kilosText)" else shareText ?: kilosText
}

enum class BodyChart(val label: String, val unit: String, val lines: List<(Measurement) -> Double?>, val names: List<String>) {
    Weight("Weight", "kg", listOf { it.weight }, listOf("Weight")),
    Fat("Fat%", "%", listOf { it.bodyFat }, listOf("Body Fat")),
    Mass("Mass", "kg", listOf({ it.skeletalMuscle }, { it.fatMass }), listOf("Skeletal Muscle", "Fat Mass")),
    Bmi("BMI", "", listOf { it.bmi }, listOf("BMI")),
}
