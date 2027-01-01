package nl.sbase.workout.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.ListOrdered
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Trophy
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Session
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.clock
import nl.sbase.workout.inOrder
import nl.sbase.workout.insertExercise
import nl.sbase.workout.isEmptySet
import nl.sbase.workout.keys
import nl.sbase.workout.nextSet
import nl.sbase.workout.withSetAdded
import nl.sbase.workout.withSetRestored
import nl.sbase.workout.withValue

/** The running workout. Also where a finished one is changed afterwards. */
@Composable
fun SessionScreen(id: Long, finishNow: Boolean = false) {
    val core = LocalCore.current
    val workouts = remember(core) { Workouts.of(core) }
    val editor = remember(core, id) { workouts.editor(id) }
    val state by editor.state.collectAsStateWithLifecycle()
    val back = LocalBack.current
    val navigate = LocalNavigate.current
    val scope = rememberCoroutineScope()
    val confirm = rememberConfirm()
    var summary by rememberSaveable { mutableStateOf(false) }
    val session = state.data
    val active = session?.isActive == true
    val askNotifications = rememberNotificationPermission { workouts.follow(id) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        workouts.follow(id)
        askNotifications()
    }
    LifecycleStartEffect(active) {
        workouts.alerts.screenInFront.value = active
        workouts.alerts.clear()
        onStopOrDispose {
            workouts.alerts.screenInFront.value = false
            core.scope.launch { editor.flush() }
        }
    }
    KeepScreenOn(active && session?.pausedAt == null)

    fun discard() = confirm(t("Discard Workout"), t("Are you sure you want to delete this active workout session? This cannot be undone."), t("Delete")) {
        scope.launch {
            editor.discard()
            workouts.follow(null)
            back()
        }
    }

    AnimatedContent(summary && session != null, label = "summary") { ending ->
        if (ending && session != null) SummaryScreen(editor, workouts, onReturn = { summary = false }, onDiscard = ::discard) { record ->
            navigate("/workouts/history/$id?celebrate=$record")
        }
        else if (session?.isActive == false) EditSessionScreen(editor)
        else Loaded(state, { scope.launch { core.store.refresh(WorkoutDocs.session(core.store.currentId(id))) } }) {
            LiveSession(editor, it, workouts, finishNow, { summary = true }, ::discard)
        }
    }
}

@Composable
private fun LiveSession(editor: SessionEditor, session: Session, workouts: Workouts, finishNow: Boolean, onSummary: () -> Unit, onDiscard: () -> Unit) {
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val sound by workouts.sound.collectAsStateWithLifecycle()
    var flagEmpty by remember { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var ordering by rememberSaveable { mutableStateOf(false) }

    fun checkOpenSets() {
        val open = session.exercises.any { exercise -> exercise.sets.any { !it.done } }
        if (!open) onSummary()
        else confirm(t("Incomplete sets"), t("You have sets that are not marked completed. Do you want to finish anyway?"), t("Finish"), danger = false, action = onSummary)
    }

    fun finish() {
        flagEmpty = session.exercises.any { exercise -> exercise.sets.any { exercise.isEmptySet(it, editor.previous(exercise)) } }
        if (!flagEmpty) return checkOpenSets()
        haptics.reject()
        confirm(t("Sets with 0 reps"), t("You have completed sets with 0 reps. Do you want to finish anyway?"), t("Finish"), danger = false) { checkOpenSets() }
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (finishNow && !asked) finish()
        asked = true
    }

    SbScreen(
        session.name ?: t("Workout Session"),
        actions = {
            PauseClock(session) { editor.togglePause() }
            OverflowMenu(
                listOfNotNull(
                    MenuItem(t("Edit name"), Lucide.Pencil) { naming = true },
                    if (session.exercises.size > 1) MenuItem(t("workout.app.order"), Lucide.ListOrdered) { ordering = true } else null,
                    MenuItem(t(if (sound) "workout.app.soundOff" else "workout.app.soundOn"), if (sound) Lucide.VolumeX else Lucide.Volume2) { workouts.setSound(!sound) },
                    MenuItem(t("Finish"), Lucide.Flag) { finish() },
                    MenuItem(t("Discard Workout"), Lucide.Trash2, danger = true, onClick = onDiscard),
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize()) {
            if (session.totalSets > 0) Progress(session.doneSets, session.totalSets)
            Box(Modifier.weight(1f)) {
                ExerciseList(
                    editor, session, workouts, flagEmpty, onOrder = { ordering = true },
                    padding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 96.dp),
                    footer = { FinishButton(session, ::finish) },
                )
                val rest by workouts.timers.rest.state.collectAsStateWithLifecycle()
                RestBar(
                    workouts, rest?.takeIf { workouts.timers.same(it.sessionId, editor.id) },
                    Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding(),
                )
            }
        }
    }
    HoldSheet(workouts, editor)
    if (naming) NameDialog(session.name.orEmpty(), { naming = false }) { name -> editor.edit { it.copy(name = name) } }
    if (ordering) OrderSheet(session, { ordering = false }) { keys -> editor.edit { it.inOrder(keys) } }
}

/** The exercises with what can be done to them. Shared by the running workout and by changing a finished one. */
@Composable
internal fun ExerciseList(
    editor: SessionEditor, session: Session, workouts: Workouts?, flagEmpty: Boolean, onOrder: () -> Unit, padding: PaddingValues,
    header: (@Composable () -> Unit)? = null, footer: @Composable () -> Unit = {},
) {
    val notices = LocalNotices.current
    val list = rememberLazyListState()
    val history by editor.history.collectAsStateWithLifecycle()
    val next = if (session.isActive) session.nextSet() else null
    val keys = session.keys
    val current = next?.let { keys[it.first] }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    var studying by rememberSaveable { mutableStateOf<String?>(null) }

    val before = remember { mutableStateOf(current) }
    LaunchedEffect(current) {
        if (current != null && current != before.value) keys.indexOf(current).takeIf { it >= 0 }?.let { list.animateScrollToItem(it + if (header != null) 1 else 0) }
        before.value = current
    }

    LazyColumn(Modifier.fillMaxSize().imePadding(), list, padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (header != null) item("header") { header() }
        itemsIndexed(session.exercises, key = { index, _ -> keys[index] }) { index, exercise ->
            val key = keys[index]
            val previous = remember(history, exercise.exerciseName, session.sessionId) { editor.previous(exercise) }
            ExerciseCard(
                exercise, previous, active = !session.isActive || key == current, next = next?.takeIf { it.first == index }?.second,
                count = session.exercises.size, flagEmpty = flagEmpty, modifier = Modifier.animateItem(),
                actions = ExerciseActions(
                    onValue = { set, field, value -> editor.edit(later = true) { it.withValue(index, set, field, value) } },
                    onToggle = { editor.toggleSet(index, it) },
                    onAddSet = { editor.edit { it.withSetAdded(index) } },
                    onRemoveSet = { set ->
                        val gone = exercise.sets.getOrNull(set)
                        editor.removeSet(index, set)
                        if (gone != null) notices.undo("${t("Set")} ${set + 1}") {
                            editor.edit { now -> now.withSetRestored(now.keys.indexOf(key), set, gone) }
                        }
                    },
                    onTimer = workouts?.takeIf { session.isActive }?.let { all -> { set, target -> all.hold(editor.id, key, exercise, set, target) } },
                    onHistory = { studying = exercise.exerciseName },
                    onEdit = { editing = key },
                    onReplace = { replacing = key },
                    onOrder = onOrder,
                    onRemove = {
                        editor.removeExercise(index)
                        notices.undo(exercise.exerciseName) { editor.edit { it.insertExercise(index, exercise) } }
                    },
                ),
            )
        }
        item("add") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (session.exercises.isEmpty()) EmptyState(t("No exercises yet. Add one to start."), icon = Lucide.Dumbbell)
                SbButton(t("Add Exercise"), { adding = true }, Modifier.fillMaxWidth(), if (session.exercises.isEmpty()) ButtonKind.Primary else ButtonKind.Default, Lucide.Plus)
                footer()
            }
        }
    }

    if (adding) PickExerciseSheet(editor, null, { adding = false })
    replacing?.let { key -> PickExerciseSheet(editor, key) { replacing = null } }
    editing?.let { key -> EditExerciseSheet(editor, key) { editing = null } }
    studying?.let { ExerciseHistorySheet(it) { studying = null } }
}

@Composable
private fun Progress(done: Int, total: Int) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics(mergeDescendants = true) { contentDescription = t("Sets completed") },
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    ProgressBar(done.toFloat() / total, Modifier.weight(1f).height(6.dp))
    RollingNumber("$done/$total", style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
    Text(t("sets"), Modifier.padding(start = 0.dp), style = Sb.type.small, color = Sb.colors.muted)
}

@Composable
private fun PauseClock(session: Session, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    val paused = session.pausedAt != null
    val now = rememberNow(!paused, remember(session.startedAt, session.pausedSeconds) { System.currentTimeMillis() - session.activeSeconds() * 1000 })
    val elapsed = remember(now, session) { clock(session.activeSeconds(java.time.Instant.ofEpochMilli(now))) }
    Row(
        Modifier.tap(label = t(if (paused) "Resume" else "Pause"), shape = CircleShape) {
            haptics.confirm()
            onToggle()
        }.background(if (paused) Sb.colors.accent.copy(alpha = 0.16f) else Sb.colors.surface, CircleShape).heightIn(min = 44.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(elapsed, style = Sb.type.number, color = if (paused) Sb.colors.accent else Sb.colors.text)
        Icon(if (paused) Lucide.Play else Lucide.Pause, null, Modifier.size(16.dp), tint = if (paused) Sb.colors.accent else Sb.colors.muted)
    }
}

@Composable
private fun FinishButton(session: Session, onFinish: () -> Unit) {
    val ready = session.exercises.isNotEmpty() && session.exercises.all { it.finished }
    SbButton(t("Finish"), onFinish, Modifier.fillMaxWidth(), if (ready) ButtonKind.Primary else ButtonKind.Outline, Lucide.Trophy)
}

/** The phone lies next to the user between two sets. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    val window = LocalActivity.current?.window
    DisposableEffect(window, on) {
        if (on) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { if (on) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
