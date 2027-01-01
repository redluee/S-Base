package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.serializer
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocState
import nl.sbase.core.store.Ids
import nl.sbase.core.store.doc
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.TemplateDraft
import nl.sbase.workout.TemplateDrafts
import nl.sbase.workout.WORKOUT_ICONS
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.integerInput
import nl.sbase.workout.label
import nl.sbase.workout.templateIcon
import nl.sbase.workout.toDraft
import nl.sbase.workout.toTemplate
import nl.sbase.workout.toTemplateExercise
import nl.sbase.workout.top
import nl.sbase.workout.value
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** A new template, empty or out of a finished workout. */
@Composable
fun NewTemplateScreen(fromSession: Long? = null) {
    if (fromSession == null) return TemplateForm(t("New Template"), "new", TemplateDraft(), null)
    val state by rememberDocById(fromSession, WorkoutDocs::session)
    SourceScreen(t("New Template"), state, { WorkoutDocs.session(it) }, fromSession) { session ->
        TemplateForm(t("New Template"), "session/$fromSession", remember(session.sessionId) { session.toTemplate().toDraft() }, null)
    }
}

@Composable
fun EditTemplateScreen(id: Long) {
    val state by rememberDocById(id, WorkoutDocs::template)
    SourceScreen(t("Edit Template"), state, { WorkoutDocs.template(it) }, id) { template ->
        TemplateForm(t("Edit Template"), "edit/$id", template.toDraft(), id)
    }
}

@Composable
private fun <T : Any> SourceScreen(title: String, state: DocState<T>, doc: (Long) -> Doc<T>, id: Long, content: @Composable (T) -> Unit) {
    val actions = rememberActions()
    val data = state.data
    if (data != null) content(data) else SbScreen(title) { Loaded(state, { actions.refresh(doc(id)) }) {} }
}

private val DraftSaver = Saver<TemplateDraft, String>(
    { AppJson.encodeToString(TemplateDraft.serializer(), it) }, { AppJson.decodeFromString(TemplateDraft.serializer(), it) },
)

@Composable
private fun TemplateForm(title: String, key: String, base: TemplateDraft, templateId: Long?) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val drafts = remember(core) { TemplateDrafts(core) }
    var start by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(base) }
    val kept = remember { drafts.read(key)?.takeIf { it.draft != start } }
    val fresh = kept?.base == start
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(if (fresh) kept!!.draft else start) }
    var notice by rememberSaveable { mutableStateOf(kept != null) }
    var stale by rememberSaveable { mutableStateOf(kept != null && !fresh) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val done = remember { booleanArrayOf(false) }
    LaunchedEffect(draft, stale) {
        if (stale) return@LaunchedEffect
        delay(400)
        drafts.write(key, start, draft)
    }
    val last = rememberUpdatedState(draft)
    DisposableEffect(Unit) { onDispose { if (!done[0] && !stale) drafts.write(key, start, last.value) } }

    fun save() {
        tried = true
        if (draft.name.isBlank() || draft.exercises.isEmpty()) return haptics.reject()
        done[0] = true
        drafts.remove(key)
        val id = templateId ?: Ids.next()
        val template = draft.toTemplate(id)
        actions.submit(if (templateId == null) WorkoutChanges.createTemplate(template, id) else WorkoutChanges.editTemplate(template))
        haptics.confirm()
        back()
        if (templateId == null) navigate("/workouts/t/$id")
    }

    val list = rememberLazyListState()
    val first = if (notice) 2 else 1
    val dragging = rememberReorderableLazyListState(list) { from, to ->
        val order = draft.exercises.toMutableList()
        if (to.index - first !in order.indices) return@rememberReorderableLazyListState
        order.add(to.index - first, order.removeAt(from.index - first))
        draft = draft.copy(exercises = order)
        haptics.tick()
    }
    SbScreen(
        title,
        actions = { SbButton(t("Save"), ::save, Modifier.padding(end = 8.dp), ButtonKind.Primary, compact = true) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().imePadding(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (notice) item("notice") {
                DraftNotice(stale, {
                    draft = kept?.draft ?: draft
                    stale = false
                }, {
                    drafts.remove(key)
                    if (!stale) draft = start
                    stale = false
                    notice = false
                })
            }
            item("fields") { TemplateFields(draft, { draft = it }, tried) }
            items(draft.exercises, { it.id }) { exercise ->
                ReorderableItem(dragging, exercise.id) { held ->
                    DraftRow(exercise, held, { editing = exercise.id }, {
                        draft = draft.copy(exercises = draft.exercises - exercise)
                    }, Modifier.draggableHandle(onDragStarted = { haptics.lift() }, onDragStopped = { haptics.confirm() }))
                }
            }
            item("add") {
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tried && draft.exercises.isEmpty()) Text(t("workout.app.noExercisesError"), style = Sb.type.small, color = Sb.colors.danger)
                    SbButton(t("Add Exercise"), { adding = true }, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Plus)
                }
            }
        }
    }
    if (adding) NewExerciseSheet(draft.exercises, { adding = false }) { exercise -> draft = draft.copy(exercises = draft.exercises + exercise) }
    draft.exercises.firstOrNull { it.id == editing }?.let { exercise ->
        DraftSheet(exercise, { editing = null }) { next -> draft = draft.copy(exercises = draft.exercises.map { if (it.id == next.id) next else it }) }
    }
}

@Composable
private fun DraftNotice(stale: Boolean, onLoad: () -> Unit, onDiscard: () -> Unit) = Inset {
    Text(t(if (stale) "workout.app.draftStale" else "workout.app.draftBack"), style = Sb.type.small)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (stale) SbButton(t("workout.app.draftLoad"), onLoad, kind = ButtonKind.Default, compact = true)
        SbButton(t("workout.app.draftDiscard"), onDiscard, kind = ButtonKind.Ghost, compact = true)
    }
}

@Composable
private fun TemplateFields(draft: TemplateDraft, onChange: (TemplateDraft) -> Unit, tried: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    var icons by rememberSaveable { mutableStateOf(false) }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    val shown = templateIcon(draft.icon, draft.name, draft.muscles)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        SbIconButton(workoutIcon(shown), t("workout.app.icon"), { icons = !icons }, Modifier.padding(top = 8.dp), fill = Sb.colors.raised, size = 56.dp, iconSize = 26.dp, tint = if (icons) Sb.colors.accent else Sb.colors.text)
        SbField(
            draft.name, { onChange(draft.copy(name = it)) }, t("Template name"), Modifier.weight(1f), placeholder = t("e.g., Push Day (Hypertrophy)"),
            error = if (tried && draft.name.isBlank()) t("Template name is required.") else null, keyboard = words,
        )
    }
    AnimatedVisibility(icons) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (key in WORKOUT_ICONS) SbIconButton(
                workoutIcon(key), key, { onChange(draft.copy(icon = key.takeIf { draft.icon != key })) }, iconSize = 22.dp,
                fill = if (key == shown) Sb.colors.accent else Sb.colors.raised, tint = if (key == shown) Sb.colors.onAccent else Sb.colors.text,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SbField(draft.muscles, { onChange(draft.copy(muscles = it)) }, t("Target Muscle Groups"), Modifier.weight(1.8f), placeholder = t("Chest, Triceps, Shoulders"), keyboard = words)
        SbField(
            draft.minutes, { onChange(draft.copy(minutes = integerInput(it, 3))) }, t("Duration"), Modifier.weight(1f), placeholder = "60", suffix = "min",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        )
    }
    SbField(
        draft.description, { onChange(draft.copy(description = it)) }, t("Description"), placeholder = t("Focus on slow eccentrics..."), singleLine = false, maxLines = 5,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    SectionTitle(exerciseCount(draft.exercises.size).replaceFirstChar(Char::uppercase))
}

@Composable
private fun DraftRow(exercise: ExerciseDraft, held: Boolean, onEdit: () -> Unit, onRemove: () -> Unit, handle: Modifier) {
    val fill by animateColorAsState(if (held) Sb.colors.raised else Sb.colors.surface, label = "held")
    SwipeRow(toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("app.delete")) { onRemove() }) {
        Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Sb.colors.cardRadius), onTap = onEdit).background(fill).heightIn(min = 68.dp)
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${planned(exercise.toTemplateExercise())} · ${t("dashboard.sport.rest").lowercase()} ${exercise.rest}", style = Sb.type.small, color = Sb.colors.muted)
            }
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) { Icon(Lucide.GripVertical, t("workout.app.dragHint"), Modifier.size(20.dp), tint = Sb.colors.subtle) }
        }
    }
}

@Composable
private fun DraftSheet(exercise: ExerciseDraft, onClose: () -> Unit, onSave: (ExerciseDraft) -> Unit) {
    var draft by remember(exercise.id) { mutableStateOf(exercise) }
    SbSheet(onClose, title = t("Edit Exercise"), unsaved = draft != exercise) { close ->
        ExerciseForm(draft, { draft = it }, t("Save"), detailed = true) {
            onSave(draft)
            close()
        }
    }
}

/** Looks an exercise up first and then sets it up, with what was done last time filled in. */
@Composable
private fun NewExerciseSheet(others: List<ExerciseDraft>, onClose: () -> Unit, onAdd: (ExerciseDraft) -> Unit) {
    val core = LocalCore.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<ExerciseDraft?>(null) }
    val id = rememberSaveable { "n${System.currentTimeMillis()}" }
    val current = draft
    SbSheet(onClose, title = t("Add Exercise"), unsaved = current != null, scrolls = current != null) { close ->
        if (current != null) ExerciseForm(current, { draft = it }, t("Add Exercise"), detailed = true) {
            onAdd(current)
            close()
        }
        else ExerciseSearch(query, { query = it }, others.map { exerciseKey(it.name) }.toSet(), busy, { draft = ExerciseDraft(id, it) }) { item ->
            if (busy != null) return@ExerciseSearch
            busy = item.name
            scope.launch {
                val known = Workouts.of(core).suggestion(item.name, null)
                draft = known?.toDraft()?.copy(id = id) ?: ExerciseDraft(id, item.name, equipment = item.allEquipment.joinToString(", ")).withCategory(item.shownCategory)
                busy = null
            }
        }
    }
}
