package nl.sbase.workout.ui

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitMerge
import nl.sbase.core.ui.icons.ListFilter
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.workout.EXERCISE_CATEGORIES
import nl.sbase.workout.ExerciseItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.label
import nl.sbase.workout.normalizeCategory
import nl.sbase.workout.searchable
import nl.sbase.workout.top
import nl.sbase.core.ui.Tw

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
            fun clear() {
                query = ""
                category = null
                equipment = null
            }
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("filters") {
                    RoundCard(Modifier.padding(bottom = 12.dp), gap = 12.dp) {
                        SearchField(query, { query = it }, t("Filter exercises..."))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(t("All categories"), Lucide.Folder, EXERCISE_CATEGORIES, category, Modifier.weight(1f)) {
                                category = it
                                equipment = null
                            }
                            FilterPill(t("All equipment"), Lucide.Dumbbell, offered, equipment, Modifier.weight(1f)) { equipment = it }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(exerciseCount(found.size), style = css(12, 500, tabular = true), color = Sb.colors.muted)
                            if (filters) PillButton(t("Clear filters"), ::clear, kind = PillKind.Ghost, icon = Lucide.RotateCcw, iconSize = 14.dp, padding = 12.dp, style = css(12, 500), ink = Sb.colors.muted)
                        }
                    }
                }
                if (found.isEmpty()) item("empty") {
                    RoundCard(padding = PaddingValues(32.dp)) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(if (filters) Lucide.ListFilter else Lucide.Dumbbell, null, Modifier.size(32.dp), tint = Sb.colors.muted.copy(alpha = 0.5f))
                            Text(t(if (filters) "No exercises found matching your filters." else "workout.app.noKnownExercises"), style = css(14, 500), textAlign = TextAlign.Center)
                            if (filters) {
                                Text(t("Try clearing your search query or changing active filters."), style = css(12), color = Sb.colors.muted, textAlign = TextAlign.Center)
                                PillButton(t("Clear filters"), ::clear, kind = PillKind.Outline, style = css(14, 500))
                            }
                        }
                    }
                }
                items(found, { it.name }) { item ->
                    ExerciseRow(item, Modifier.animateItem(), { merging = item.name }) { navigate("/workouts/exercises/${Uri.encode(item.name)}") }
                }
            }
        }
    }
    merging?.let { MergeSheet(it, { merging = null }) }
}

@Composable
private fun ExerciseRow(item: ExerciseItem, modifier: Modifier, onHold: () -> Unit, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().tap(shape = CardShape, scale = 0.985f, onLongPress = onHold, onTap = onOpen).background(Sb.colors.surface).border(1.dp, Soft, CardShape)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.name, style = css(14, 600))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(t(item.shownCategory), size = 11)
            for (equipment in item.allEquipment) Tag(t(equipment), size = 11, color = Sb.colors.muted)
        }
    }
    Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
}

/** A `select` as a pill, green when it narrows the list. */
@Composable
private fun FilterPill(all: String, icon: ImageVector, items: List<String>, chosen: String?, modifier: Modifier, onChoose: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val on = chosen != null
    val accent = Sb.colors.accent
    val quick = tween<Color>(150, easing = Motion.InOut)
    val fill by animateColorAsState(if (on) accent.copy(alpha = 0.1f) else Soft, quick, label = "filter")
    val edge by animateColorAsState(if (on) accent.copy(alpha = 0.5f) else Color.Transparent, quick, label = "filterEdge")
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().tap(shape = CircleShape, scale = 0.985f) { open = true }.background(fill).border(1.dp, edge, CircleShape).height(44.dp).padding(start = 16.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(chosen?.let { t(it) } ?: all, Modifier.weight(1f), style = css(16), color = if (on) accent else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(icon, null, Modifier.size(14.dp), tint = if (on) accent else Sb.colors.muted)
        }
        SbMenu(open, { open = false }, listOf(MenuItem(all, selected = !on) { onChoose(null) }) + items.map { item -> MenuItem(t(item), selected = item == chosen) { onChoose(item) } })
    }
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
    SbModal(onClose) {
        Column(
            Modifier.widthIn(max = 448.dp).fillMaxWidth().clip(BoxShape).background(Sb.colors.surface).border(1.dp, SoftLine, BoxShape).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ModalHead(Lucide.GitMerge, t("Merge Exercise"), source, onClose)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("Source exercise"), style = css(12, 500), color = Sb.colors.muted)
                Text(
                    source, Modifier.fillMaxWidth().background(Tw.white.copy(alpha = 0.05f), RoundedCornerShape(10.dp)).border(1.dp, Sb.colors.line, RoundedCornerShape(10.dp)).padding(12.dp),
                    style = css(14, 500),
                )
            }
            SbField(
                target, { target = it }, t("Target exercise"), error = if (name == source) t("Source and target exercise names must be different.") else null,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            val found = remember(all, name) { matching(all, if (all.any { it.name == name }) "" else name) }
            if (found.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("Or select existing exercise:"), style = css(12, 500), color = Sb.colors.muted)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 144.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Sb.colors.line, RoundedCornerShape(10.dp))) {
                    items(found, { it.name }) { item ->
                        val on = item.name == name
                        Row(
                            Modifier.fillMaxWidth().tap(shape = RectangleShape, scale = 1f) { target = item.name }.background(if (on) Sb.colors.accent.copy(alpha = 0.1f) else Color.Transparent)
                                .heightIn(min = 44.dp).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.name, Modifier.weight(1f), style = css(12, if (on) 600 else 400), color = if (on) Sb.colors.accent else Sb.colors.text)
                            if (on) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = Sb.colors.accent)
                        }
                    }
                }
            }
            Text(
                t("All templates and workout history for the source exercise will be migrated to the target exercise."),
                Modifier.background(Tw.white.copy(alpha = 0.05f), RoundedCornerShape(10.dp)).padding(12.dp), style = css(11), color = Sb.colors.muted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SbButton(t("Cancel"), onClose, kind = ButtonKind.Outline)
                SbButton(t("Merge"), {
                    confirm(t("workout.app.mergeTitle", "source" to source, "target" to name), t("workout.app.mergeText"), t("Merge")) {
                        actions.submit(WorkoutChanges.mergeExercises(source, name))
                        notices.say(t("workout.app.merged"))
                        onClose()
                        onDone(name)
                    }
                }, kind = ButtonKind.Light, icon = Lucide.GitMerge, enabled = name.isNotEmpty() && name != source)
            }
        }
    }
}
