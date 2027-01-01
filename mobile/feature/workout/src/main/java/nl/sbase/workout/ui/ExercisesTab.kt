package nl.sbase.workout.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.HeartPulse
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PersonStanding
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Weight
import com.composables.icons.lucide.Zap
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.EXERCISE_CATEGORIES
import nl.sbase.workout.ExerciseItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.label
import nl.sbase.workout.normalizeCategory
import nl.sbase.workout.searchable
import nl.sbase.workout.top

/** Everything the user ever did, by name, kind and equipment. */
internal fun filtered(all: List<ExerciseItem>, query: String, category: String?, equipment: String?): List<ExerciseItem> {
    fun plain(text: String) = searchable(text).filter { it != ' ' && it != '-' && it != '/' }
    val wanted = plain(query)
    return all.filter { item ->
        val texts = listOf(item.name) + (item.allEquipment + item.allCategories).map { t(it) }
        (wanted.isEmpty() || texts.any { wanted in plain(it) }) && (category == null || category in item.allCategories.map { normalizeCategory(it) }) &&
            (equipment == null || equipment in item.allEquipment)
    }
}

@Composable
fun ExercisesTab(padding: PaddingValues) {
    val state by rememberDoc(WorkoutDocs.exercises)
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var equipment by rememberSaveable { mutableStateOf<String?>(null) }
    var merging by rememberSaveable { mutableStateOf<String?>(null) }
    PullRefresh(state.refreshing, { actions.refresh(WorkoutDocs.exercises) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(state, { actions.refresh(WorkoutDocs.exercises) }) { all ->
            val found = remember(all, query, category, equipment) { filtered(all, query, category, equipment) }
            val offered = remember(all, category) { filtered(all, "", category, null).flatMap { it.allEquipment }.distinct().sortedBy { t(it) } }
            val filters = query.isNotBlank() || category != null || equipment != null
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = padding.calculateBottomPadding())) {
                item("filters") {
                    Column {
                        SearchField(query, { query = it }, t("Filter exercises..."), Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp))
                        ChipRow {
                            for (item in EXERCISE_CATEGORIES) SbChip(t(item), category == item, {
                                category = item.takeIf { category != item }
                                equipment = null
                            })
                        }
                        if (category != null && offered.size > 1) ChipRow {
                            for (item in offered) SbChip(t(item), equipment == item, { equipment = item.takeIf { equipment != item } }, color = Sb.colors.text)
                        }
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(exerciseCount(found.size), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
                            if (filters) SbButton(t("Clear filters"), {
                                query = ""
                                category = null
                                equipment = null
                            }, kind = ButtonKind.Ghost, compact = true)
                        }
                    }
                }
                if (found.isEmpty()) item("empty") {
                    if (filters) EmptyState(t("No exercises found matching your filters."), text = t("Try clearing your search query or changing active filters."), icon = Lucide.Search)
                    else EmptyState(t("workout.app.noKnownExercises"), icon = Lucide.Dumbbell)
                }
                items(found, { it.name }) { item ->
                    SbRow(
                        item.name, Modifier.animateItem().padding(horizontal = 8.dp),
                        detail = (listOf(item.shownCategory) + item.allEquipment).joinToString(" · ") { t(it) },
                        onClick = { navigate("/workouts/exercises/${Uri.encode(item.name)}") }, onLongPress = { merging = item.name },
                        leading = { Box(Modifier.padding(horizontal = 4.dp)) { IconBadge(categoryIcon(item.shownCategory), size = 40.dp) } },
                        trailing = { Icon(Lucide.ChevronRight, null, Modifier.padding(end = 4.dp).size(18.dp), tint = Sb.colors.subtle) },
                    )
                }
            }
        }
    }
    merging?.let { MergeSheet(it, { merging = null }) }
}

private fun categoryIcon(category: String) = when (category) {
    "Machines" -> Lucide.Weight
    "Bodyweight" -> Lucide.PersonStanding
    "Cardio" -> Lucide.HeartPulse
    "Functional" -> Lucide.Zap
    else -> Lucide.Dumbbell
}

/** Moves everything of one exercise to another, which also works as a new name. */
@Composable
fun MergeSheet(source: String, onClose: () -> Unit, onDone: (String) -> Unit = {}) {
    val state by rememberDoc(WorkoutDocs.exercises)
    val actions = rememberActions()
    val notices = LocalNotices.current
    val confirm = rememberConfirm()
    val all = state.data.orEmpty().filter { it.name != source }
    val twin = remember(state.data) { all.firstOrNull { exerciseKey(it.name) == exerciseKey(source) }?.name.orEmpty() }
    var target by rememberSaveable(twin) { mutableStateOf(twin) }
    val name = target.trim()
    SbSheet(onClose, title = t("Merge Exercise"), unsaved = name.isNotEmpty() && name != twin, scrolls = false) { close ->
        Text("${t("Source exercise")}: $source", style = Sb.type.label)
        Text(t("All templates and workout history for the source exercise will be migrated to the target exercise."), style = Sb.type.small, color = Sb.colors.muted)
        SbField(
            target, { target = it }, t("Target exercise"), error = if (name == source) t("Source and target exercise names must be different.") else null,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        val found = remember(all, name) { matching(all, if (all.any { it.name == name }) "" else name) }
        if (found.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
            items(found, { it.name }) { item ->
                SbRow(
                    item.name, detail = t(item.shownCategory), onClick = { target = item.name },
                    trailing = { if (item.name == name) Icon(Lucide.Check, null, Modifier.size(20.dp), tint = Sb.colors.accent) },
                )
            }
        }
        SbButton(t("Merge"), {
            confirm(t("workout.app.mergeTitle", "source" to source, "target" to name), t("workout.app.mergeText"), t("Merge")) {
                actions.submit(WorkoutChanges.mergeExercises(source, name))
                notices.say(t("workout.app.merged"))
                close()
                onDone(name)
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.GitMerge, enabled = name.isNotEmpty() && name != source)
    }
}
