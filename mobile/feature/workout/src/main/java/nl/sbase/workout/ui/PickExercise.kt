package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.ExerciseItem
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.SessionExercise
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

/** A known exercise under a search field. */
@Composable
internal fun SuggestionRow(item: ExerciseItem, modifier: Modifier = Modifier, note: String? = null, busy: Boolean = false, small: Boolean = false, onPick: () -> Unit) = Row(
    modifier.fillMaxWidth().tap(shape = BoxShape, scale = 0.985f, onTap = onPick).heightIn(min = if (small) 48.dp else 56.dp).padding(horizontal = if (small) 12.dp else 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(item.name, style = css(14, 500))
        Text(
            listOfNotNull(exerciseTags(item.category, item.equipment, false).joinToString(" · "), note).joinToString(" · "), style = css(12), color = Sb.colors.muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
}

@Composable
private fun rememberPicker(editor: SessionEditor, onKnown: (SessionExercise) -> Unit, onDraft: (ExerciseDraft) -> Unit): Pair<String?, (ExerciseItem) -> Unit> {
    val core = LocalCore.current
    val workouts = remember(core) { Workouts.of(core) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    return busy to { item ->
        if (busy == null) {
            busy = item.name
            scope.launch {
                val known = workouts.suggestion(item.name, editor.session)
                busy = null
                if (known != null) onKnown(known) else onDraft(ExerciseDraft(name = item.name, equipment = item.equipment.orEmpty()).withCategory(item.shownCategory))
            }
        }
    }
}

/** `workout-session-add-exercise.tsx`: under the exercises themselves, a search field and then the form. */
@Composable
fun AddExerciseBlock(editor: SessionEditor, onClose: () -> Unit) {
    val all by rememberDoc(WorkoutDocs.exercises)
    var query by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<ExerciseDraft?>(null) }
    fun add(make: (Int) -> SessionExercise) {
        editor.edit { now -> now.addExercise(make(now.exercises.size)) }
        onClose()
    }
    val (busy, pick) = rememberPicker(editor, { known -> add { known.copy(sortOrder = it) } }, { draft = it })
    val setUp = draft
    if (setUp != null) return ExerciseBlock(setUp, { draft = it }, Modifier.enter(Entrance.Fade), button = t("Add to workout"), onCancel = onClose) { add { setUp.toSessionExercise(it) } }
    val used = editor.session?.exercises.orEmpty().map { exerciseKey(it.exerciseName) }.toSet()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SbField(
                query, { query = it }, t("Search exercise"), Modifier.weight(1f).focusRequester(focus), placeholder = "${t("Search exercise")}...", showLabel = false,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            SbButton(t("Cancel"), onClose, kind = ButtonKind.Ghost)
        }
        Column(Modifier.padding(top = 4.dp)) {
            for (item in matching(all.data.orEmpty(), query).take(6)) key(item.name) {
                SuggestionRow(item, note = t("workout.app.alreadyIn").takeIf { exerciseKey(item.name) in used }, busy = busy == item.name) { pick(item) }
            }
        }
        val name = query.trim()
        Box(Modifier.tap(shape = CircleShape) { draft = ExerciseDraft(name = name) }.heightIn(min = 44.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text("+ " + if (name.isEmpty()) t("Set up new exercise") else t("workout.setUpNamed", "name" to name), style = css(12, 600), color = Sb.colors.accent)
        }
    }
}

/** `exercise-replace-sheet.tsx`. An unknown exercise is set up first. */
@Composable
fun ReplaceExerciseSheet(editor: SessionEditor, replaces: String, onClose: () -> Unit) {
    val all by rememberDoc(WorkoutDocs.exercises)
    val session = editor.session
    val replaced = session?.let { it.exercises.getOrNull(it.keys.indexOf(replaces)) } ?: return
    var query by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<ExerciseDraft?>(null) }
    val setUp = draft
    SbSheet(
        onClose, Modifier.fillMaxHeight(0.85f), title = t("Replace Exercise"), caption = t("workout.replacing", "name" to replaced.exerciseName),
        unsaved = setUp != null, scrolls = setUp != null,
    ) { close ->
        fun put(make: (Int) -> SessionExercise) {
            editor.edit { now ->
                val place = now.keys.indexOf(replaces)
                if (place >= 0) now.change(place) { make(it.sortOrder) } else now
            }
            close()
        }
        val (busy, pick) = rememberPicker(editor, { known -> put { known.copy(sortOrder = it) } }, { draft = it })
        if (setUp != null) ExerciseBlock(setUp, { draft = it }, button = t("Replace exercise"), onCancel = { draft = null }) {
            put { replaced.withDraft(setUp, replace = true).copy(templateExercise = null) }
        }
        else {
            SearchField(query, { query = it }, "${t("Search exercise")}...")
            val name = query.trim()
            val found = if (name.isEmpty()) all.data.orEmpty() else matching(all.data.orEmpty(), query)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
                if (name.isEmpty()) item("hint") {
                    Text(t("workout.replaceHint"), Modifier.padding(start = 8.dp, top = 12.dp, end = 8.dp, bottom = 8.dp), style = css(14), color = Sb.colors.muted)
                }
                items(found, { it.name }) { item -> SuggestionRow(item, Modifier.animateItem(), busy = busy == item.name) { pick(item) } }
                if (name.isNotEmpty()) item("new") {
                    Row(
                        Modifier.padding(top = 4.dp).fillMaxWidth().tap(shape = BoxShape, scale = 0.985f) { draft = ExerciseDraft(name = name) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.Plus, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                        Text(t("workout.setUpNamed", "name" to name), style = css(14, 500), color = Sb.colors.accent)
                    }
                }
            }
        }
    }
}

/** An exercise of the workout, opened up in its own place in the list. */
@Composable
fun EditExerciseBlock(editor: SessionEditor, key: String, modifier: Modifier = Modifier, onClose: () -> Unit) {
    val first = remember(key) { editor.session?.let { it.exercises.getOrNull(it.keys.indexOf(key)) }?.toDraft() } ?: return onClose()
    var draft by remember(key) { mutableStateOf(first) }
    ExerciseBlock(draft, { draft = it }, modifier, button = t("Save"), onCancel = onClose) {
        editor.edit { now -> now.change(now.keys.indexOf(key)) { it.withDraft(draft, replace = false) } }
        onClose()
    }
}
