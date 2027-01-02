package nl.sbase.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Unit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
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
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.Template
import nl.sbase.workout.TemplateDraft
import nl.sbase.workout.TemplateDrafts
import nl.sbase.workout.WORKOUT_ICONS
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.integerInput
import nl.sbase.workout.label
import nl.sbase.workout.templateIcon
import nl.sbase.workout.toDraft
import nl.sbase.workout.toTemplate
import nl.sbase.workout.top
import nl.sbase.workout.value

/** A new template, empty or out of a finished workout. */
@Composable
fun NewTemplateScreen(fromSession: Long? = null) {
    if (fromSession == null) return TemplateForm(t("New Template"), "new", TemplateDraft(exercises = listOf(ExerciseDraft("n0"))), null)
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
    val scope = rememberCoroutineScope()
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
        if (!draft.complete) return haptics.reject()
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
    val before = if (notice) 3 else 2
    fun move(from: Int, step: Int) {
        haptics.tick()
        draft = draft.copy(exercises = draft.exercises.toMutableList().apply { add(from + step, removeAt(from)) })
    }
    fun add() {
        val next = draft.copy(exercises = draft.exercises + ExerciseDraft("n${System.nanoTime()}"))
        draft = next
        scope.launch { list.animateScrollToItem(before + next.exercises.size - 1) }
    }
    SbScreen(
        title,
        bottom = {
            Column(Modifier.navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tried && !draft.complete) Text(
                    t(if (draft.exercises.isEmpty()) "workout.app.noExercisesError" else "Check the highlighted fields."),
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Sb.colors.surface)
                        .border(1.dp, Sb.colors.danger.copy(alpha = 0.3f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                    style = css(14), color = Sb.colors.danger,
                )
                SbButton(t(if (templateId == null) "Create Template" else "Save Changes"), ::save, Modifier.fillMaxWidth().heightIn(min = 48.dp), ButtonKind.Primary)
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().imePadding(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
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
            item("title") {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.05f)))
                    Text(t("Exercises"), Modifier.semantics { heading() }, style = css(18, 600))
                }
            }
            itemsIndexed(draft.exercises, { _, exercise -> exercise.id }) { index, exercise ->
                ExerciseBlock(
                    exercise, { next -> draft = draft.copy(exercises = draft.exercises.map { if (it.id == exercise.id) next else it }) }, Modifier.animateItem(), index, tried, detailed = true,
                    moves = BlockMoves(
                        up = if (index > 0) ({ move(index, -1) }) else null,
                        down = if (index < draft.exercises.lastIndex) ({ move(index, 1) }) else null,
                        remove = if (draft.exercises.size > 1) ({ draft = draft.copy(exercises = draft.exercises - exercise) }) else null,
                    ),
                )
            }
            item("add") {
                Row(
                    Modifier.animateItem().fillMaxWidth().tap(shape = RoundedCornerShape(10.dp), scale = 0.985f, onTap = ::add).background(Sb.colors.inset).dashed(Sb.colors.field, 10.dp, 2.dp).height(50.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Lucide.Plus, null, Modifier.size(20.dp), tint = Sb.colors.muted)
                    Text(t("Add Exercise"), style = css(14, 600), color = Sb.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun DraftNotice(stale: Boolean, onLoad: () -> Unit, onDiscard: () -> Unit) = Column(
    Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(10.dp)).border(1.dp, Sb.colors.line, RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(t(if (stale) "workout.app.draftStale" else "Unsaved draft restored from this device."), style = css(14))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (stale) SbButton(t("Load draft anyway"), onLoad, kind = ButtonKind.Outline)
        SbButton(t("Discard draft"), onDiscard, kind = ButtonKind.Outline)
    }
}

@Composable
private fun TemplateFields(draft: TemplateDraft, onChange: (TemplateDraft) -> Unit, tried: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    SbField(
        draft.name, { onChange(draft.copy(name = it)) }, t("Template Name"), placeholder = t("e.g., Push Day (Hypertrophy)"),
        error = if (tried && draft.name.isBlank()) t("Template name is required.") else null, keyboard = words,
    )
    IconPicker(draft, onChange)
    SbField(
        draft.description, { onChange(draft.copy(description = it)) }, "${t("Description")} (${t("Optional")})", placeholder = t("Focus on slow eccentrics..."),
        singleLine = false, minLines = 2, maxLines = 5, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    SbField(draft.muscles, { onChange(draft.copy(muscles = it)) }, t("Target Muscles"), placeholder = t("Chest, Triceps, Shoulders"), keyboard = words)
    SbField(
        draft.minutes, { onChange(draft.copy(minutes = integerInput(it, 3))) }, t("Est. Duration (min)"), placeholder = "60",
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
}

/** `workout-icon-picker.tsx`. The first one is chosen by the name and the muscles. */
@Composable
private fun IconPicker(draft: TemplateDraft, onChange: (TemplateDraft) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(t("Icon"), style = css(14, 500))
    val keys = listOf<String?>(null) + WORKOUT_ICONS
    for (row in keys.chunked(6)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (key in row) Box(Modifier.weight(1f).aspectRatio(1f)) {
            val on = draft.icon == key
            val accent = Sb.colors.accent
            val fill by animateColorAsState(if (on) accent else Soft, tween(150, easing = Motion.InOut), label = "icon")
            Box(
                Modifier.then(if (on && key != null) Modifier.glow(accent.copy(alpha = 0.4f), 16.dp) else Modifier).fillMaxSize()
                    .tap(label = if (key == null) t("Automatic icon") else t("workout.icon.$key"), shape = CircleShape) { onChange(draft.copy(icon = key)) }.background(fill)
                    .semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    workoutIcon(key ?: templateIcon(null, draft.name, draft.muscles)), null, Modifier.size(20.dp),
                    tint = if (on) Tw.zinc950 else if (key == null) Sb.colors.muted else accent,
                )
            }
            if (key == null) Text(
                "A", Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).background(Tw.zinc800, CircleShape).padding(horizontal = 4.dp), style = css(9, 600, height = 16),
            )
        }
        repeat(6 - row.size) { Box(Modifier.weight(1f)) }
    }
}
