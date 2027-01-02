package nl.sbase.workout

import android.content.Context
import androidx.core.content.edit
import kotlin.Long
import kotlin.String
import kotlin.collections.List
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import nl.sbase.core.app.Core
import nl.sbase.core.app.core
import nl.sbase.core.net.AppJson

/** A template as it is typed. */
@Serializable
data class TemplateDraft(
    val name: String = "",
    val description: String = "",
    val muscles: String = "",
    val minutes: String = "",
    val icon: String? = null,
    val exercises: List<ExerciseDraft> = emptyList(),
) {
    val complete get() = name.isNotBlank() && exercises.isNotEmpty() && exercises.none { it.name.isBlank() }

    fun toTemplate(id: Long) = Template(
        id, name.trim(), description.trim().ifEmpty { null }, muscles.trim().ifEmpty { null }, minutes.toIntOrNull()?.takeIf { it > 0 }, icon,
        exercises.map { it.toTemplateExercise() },
    )
}

fun Template.toDraft() = TemplateDraft(
    name, description.orEmpty(), targetMuscleGroups.orEmpty(), estimatedTime?.toString().orEmpty(), icon,
    exercises.mapIndexed { index, exercise -> exercise.toDraft("e$index") },
)

/** What was typed, and the version of the template that it was typed over. */
@Serializable
data class KeptDraft(val base: TemplateDraft, val draft: TemplateDraft)

/** Unfinished templates, kept until they are saved or thrown away. */
class TemplateDrafts(core: Core) {
    private val owner = core.session.owner
    private val store = core.context.getSharedPreferences("workout-drafts", Context.MODE_PRIVATE)

    fun read(key: String): KeptDraft? = store.getString("$owner/$key", null)?.let { text ->
        runCatching { AppJson.decodeFromString(KeptDraft.serializer(), text) }.getOrNull()
    }

    fun write(key: String, base: TemplateDraft, draft: TemplateDraft) = store.edit {
        if (draft == base) remove("$owner/$key") else putString("$owner/$key", AppJson.encodeToString(KeptDraft.serializer(), KeptDraft(base, draft)))
    }

    fun remove(key: String) = store.edit { remove("$owner/$key") }
}
