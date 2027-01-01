package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.ExerciseItem
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.addExercise
import nl.sbase.workout.change
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.exerciseTags
import nl.sbase.workout.keys
import nl.sbase.workout.searchable
import nl.sbase.workout.toDraft
import nl.sbase.workout.toSessionExercise
import nl.sbase.workout.withDraft

/** Search among the exercises that the user ever did, best match first. */
fun matching(all: List<ExerciseItem>, query: String): List<ExerciseItem> {
    val wanted = searchable(query)
    if (wanted.isEmpty()) return all
    return all.filter { wanted in searchable(it.name) }.sortedBy { if (searchable(it.name).startsWith(wanted)) 0 else 1 }
}

/** Chooses a known exercise or a new name. */
@Composable
fun ExerciseSearch(query: String, onQuery: (String) -> Unit, used: Set<String>, busy: String?, onNew: (String) -> Unit, onPick: (ExerciseItem) -> Unit) {
    val all by rememberDoc(WorkoutDocs.exercises)
    val found = remember(all.data, query) { matching(all.data.orEmpty(), query) }
    val name = query.trim()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, onQuery, t("workout.app.searchOrNew"))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (name.isNotEmpty() && found.none { exerciseKey(it.name) == exerciseKey(name) }) item("new") {
                SbRow(
                    t("workout.setUpNamed", "name" to name), Modifier.animateItem(), onClick = { onNew(name) },
                    leading = { IconBadge(Lucide.Plus, size = 40.dp) },
                )
            }
            if (found.isEmpty() && name.isEmpty()) item("empty") { EmptyState(t("workout.app.noKnownExercises"), icon = Lucide.Dumbbell) }
            items(found, { it.name }) { exercise ->
                SbRow(
                    exercise.name, Modifier.animateItem(),
                    detail = exerciseTags(exercise.category, exercise.equipment, false).joinToString(" · ") +
                        if (exerciseKey(exercise.name) in used) " · ${t("workout.app.alreadyIn")}" else "",
                    onClick = { onPick(exercise) },
                    trailing = {
                        if (busy == exercise.name) CircularProgressIndicator(Modifier.size(20.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
                        else Icon(Lucide.Plus, null, Modifier.padding(end = 4.dp).size(20.dp), tint = Sb.colors.subtle)
                    },
                )
            }
        }
    }
}

/** Adds an exercise to a workout, or puts another one in the place of [replaces]. An unknown one is set up first. */
@Composable
fun PickExerciseSheet(editor: SessionEditor, replaces: String?, onClose: () -> Unit) {
    val core = LocalCore.current
    val workouts = remember(core) { Workouts.of(core) }
    val scope = rememberCoroutineScope()
    val session = editor.session
    val replaced = replaces?.let { key -> session?.let { it.exercises.getOrNull(it.keys.indexOf(key)) } }
    var query by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<ExerciseDraft?>(null) }

    fun put(close: () -> Unit, make: (Int) -> nl.sbase.workout.SessionExercise) {
        editor.edit { now ->
            val place = replaces?.let { now.keys.indexOf(it) } ?: -1
            if (place >= 0) now.change(place) { make(it.sortOrder) } else now.addExercise(make(now.exercises.size))
        }
        close()
    }

    val setUp = draft
    SbSheet(
        onClose, unsaved = setUp != null, scrolls = setUp != null,
        title = if (replaced != null) t("workout.replacing", "name" to replaced.exerciseName) else t("Add Exercise"),
    ) { close ->
        if (setUp != null) ExerciseForm(setUp, { draft = it }, t(if (replaced != null) "Replace exercise" else "Add to workout")) {
            put(close) { order -> replaced?.withDraft(setUp, replace = true)?.copy(templateExercise = null) ?: setUp.toSessionExercise(order) }
        }
        else ExerciseSearch(
            query, { query = it }, session?.exercises.orEmpty().map { exerciseKey(it.exerciseName) }.toSet(), busy,
            onNew = { draft = ExerciseDraft(name = it) },
        ) { item ->
            if (busy != null) return@ExerciseSearch
            busy = item.name
            scope.launch {
                val known = workouts.suggestion(item.name, editor.session)
                busy = null
                if (known != null) put(close) { order -> known.copy(sortOrder = order) }
                else draft = ExerciseDraft(name = item.name, equipment = item.equipment.orEmpty()).withCategory(item.shownCategory)
            }
        }
    }
}

@Composable
fun EditExerciseSheet(editor: SessionEditor, key: String, onClose: () -> Unit) {
    val first = remember(key) { editor.session?.let { it.exercises.getOrNull(it.keys.indexOf(key)) }?.toDraft() } ?: return onClose()
    var draft by remember(key) { mutableStateOf(first) }
    SbSheet(onClose, title = t("Edit Exercise"), unsaved = draft != first) { close ->
        ExerciseForm(draft, { draft = it }, t("Save")) {
            editor.edit { now -> now.change(now.keys.indexOf(key)) { it.withDraft(draft, replace = false) } }
            close()
        }
    }
}
