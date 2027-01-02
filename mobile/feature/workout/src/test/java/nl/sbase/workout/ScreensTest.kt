package nl.sbase.workout

import nl.sbase.workout.ui.MergeSheet
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import nl.sbase.workout.ui.EditTemplateScreen
import nl.sbase.workout.ui.ImportSheet
import nl.sbase.workout.ui.MeasurementSheet
import nl.sbase.workout.ui.NewTemplateScreen
import nl.sbase.workout.ui.ProgressScreen
import nl.sbase.workout.ui.SessionDetailScreen
import nl.sbase.workout.ui.SessionScreen
import nl.sbase.workout.ui.SportSheet
import nl.sbase.workout.ui.TemplateScreen
import nl.sbase.workout.ui.WorkoutHome
import nl.sbase.workout.ui.WorkoutTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val server = FakeServer().apply { answer = { json("{\"error\":\"common.serverError\"}", 500) } }
    private lateinit var core: Core
    private val went = mutableListOf<String>()

    private val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
    private fun ago(days: Long, minutes: Long = 0) = now.minus(days, ChronoUnit.DAYS).plus(minutes, ChronoUnit.MINUTES).toString()
    private fun day(ago: Long) = LocalDate.now().minusDays(ago).toString()

    private val push = Template(
        1, "Borst en triceps", "Rustig laten zakken, explosief omhoog.", "Borst, Triceps, Schouders", 60, "dumbbell",
        listOf(
            TemplateExercise("Bankdrukken", "Free Weights", 4, 8, 80.0, defaultRestTime = 120, equipment = "Barbell"),
            TemplateExercise("Incline dumbbell press met een lange naam", "Free Weights", 3, 10, 28.0, defaultRestTime = 90, equipment = "Dumbbell", perSide = 1),
            TemplateExercise("Dips", "Bodyweight", 3, 12, -20.0, defaultRestTime = 90, equipment = "Assisted Machine", isAssisted = 1),
            TemplateExercise("Plank", "Functional", 3, 0, defaultDuration = 60, defaultRestTime = 45, equipment = "Bodyweight"),
            TemplateExercise("Roeien", "Cardio", 1, 0, defaultDistance = 2.0, defaultDuration = 600, defaultRestTime = 60, equipment = "Rowing Machine"),
        ),
    )
    private val done = push.toSession(11, ago(3)) { null }.let { session ->
        session.copy(
            completedAt = ago(3, 64), notes = "Schouder voelde goed. Volgende keer 82,5 proberen.",
            exercises = session.exercises.map { exercise -> exercise.copy(sets = exercise.sets.mapIndexed { i, set -> set.copy(completed = if (i == 3) 0 else 1, rpe = 8.0) }) },
        )
    }
    private val running = push.toSession(12, ago(0, -34)) { null }.withDone(0, 0, true, emptyList()).withDone(0, 1, true, emptyList()).withValue(0, 2, SetField.Weight, 82.5)
    private val weights = listOf(70.0, 72.5, 72.5, 75.0, 77.5, 75.0, 80.0)
    private val bench = ExerciseProgress(
        "Bankdrukken", "Free Weights", "Barbell", listOf("Barbell"),
        weights.mapIndexed { i, weight ->
            ProgressSession(if (i == 6) 11 else 100L + i, ago(45 - i * 7L), "Borst en triceps", "Barbell", listOf(SessionSet(1, 8, weight, completed = 1), SessionSet(2, 8, weight, completed = 1, rpe = 9.0), SessionSet(3, 7, weight, completed = 1)))
        },
    )
    private val body = listOf(
        Measurement(3, day(2), 182.0, 78.4, 14.2, 37.1, 11.1, 82.0, 101.0, biceps = 36.5),
        Measurement(2, day(33), 182.0, 79.6, 15.1, 36.8, 12.0),
        Measurement(1, day(70), 182.0, 81.2, 16.4, 36.2, 13.3),
    )

    @Before fun fill() {
        core = testCore(server)
        runBlocking {
            core.store.open(core.session.owner)
            val items = listOf(push.item(), TemplateItem(2, "Rug en biceps", null, "Rug, Biceps", 55, null, 6), TemplateItem(3, "Benen & core", null, "Benen, Core", 70, "footprints", 7))
            core.store.put(WorkoutDocs.templates, items)
            core.store.put(WorkoutDocs.template(1), push)
            val older = List(6) { SessionItem(100L + it, 2, "Rug en biceps", startedAt = ago(8 + it * 6L), completedAt = ago(8 + it * 6L, 58), exerciseCount = 6, completedSetsCount = 18, totalSetsCount = 18, volume = 5240.0 + it * 130) }
            core.store.put(WorkoutDocs.sessions, listOf(running.item(), done.item()) + older)
            core.store.put(WorkoutDocs.session(11), done)
            core.store.put(WorkoutDocs.session(12), running)
            core.store.put(WorkoutDocs.progress("Bankdrukken"), bench)
            core.store.put(WorkoutDocs.exercises, push.exercises.map { ExerciseItem(it.exerciseName, it.equipment, category = it.category) })
            core.store.put(WorkoutDocs.records, listOf(
                ExerciseRecord("Bankdrukken", "weight", 80.0, 8, 11, ago(3)), ExerciseRecord("Dips", "assistance", 20.0, 12, 11, ago(3)),
                ExerciseRecord("Roeien", "distance", 2.0, null, 11, ago(3)), ExerciseRecord("Plank", "duration", 60.0, null, 11, ago(3)),
            ))
            core.store.put(WorkoutDocs.measurements, body)
            core.store.put(WorkoutDocs.activity, ActivityHistory(
                listOf(Sport(1, "Hardlopen", "run"), Sport(2, "Padel", "padel"), Sport(3, "Zwemmen", "swimming")),
                List(40) { SportDay(day(it * 5L + it % 3), if (it % 3 == 0) 2 else 1) },
                List(90) { WorkoutDay(200L + it, "Borst en triceps", day(it * 3L + it % 2)) },
            ))
        }
    }

    private fun show(content: @Composable () -> Unit) = rule.show(core, { went += it }, content)
    private fun tap(text: String) = rule.onAllNodes(hasText(text)).onFirst().performClick()

    @Test fun home() {
        show { WorkoutHome(WorkoutTab.Workouts) }
        rule.shot("home")
        rule.onNodeWithContentDescription("Workout starten: Borst en triceps", substring = true, ignoreCase = true).performClick()
        rule.waitForIdle()
        Thread.sleep(300)
        rule.shot("home-conflict")
    }

    @Test fun tabs() {
        show { WorkoutHome(WorkoutTab.History) }
        rule.shot("history")
        for (tab in listOf("Activiteit", "Oefeningen", "Lichaam")) {
            rule.onNodeWithContentDescription(tab).performClick()
            rule.shot("tab-${tab.lowercase()}")
        }
    }

    @Test fun activityBelow() {
        show { WorkoutHome(WorkoutTab.Activity) }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(hasText("Ritme per week"))
        rule.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeUp() }
        rule.shot("activity-rhythm")
    }

    @Test fun session() {
        show { SessionScreen(12) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Bankdrukken")).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("session")
        Workouts.of(core).editor(12).toggleSet(0, 2)
        rule.shot("session-rest")
        Workouts.of(core).let { it.hold(12, "plank", it.editor(12).session!!.exercises[3], 0, 60) }
        rule.shot("session-hold")
    }

    @Test fun quickStart() {
        runBlocking { core.store.put(WorkoutDocs.sessions, emptyList()) }
        val id = runBlocking { Workouts.of(core).start(null)!! }
        show { SessionScreen(id) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Vrije training")).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("session-empty")
        tap("Oefening toevoegen")
        sheet("sheet-pick")
        tap("Bankdrukken")
        rule.waitUntil(5000) { Workouts.of(core).editor(id).session!!.exercises.size == 1 }
        assertEquals(listOf(80.0, 80.0, 80.0), Workouts.of(core).editor(id).session!!.exercises[0].sets.map { it.weight })
    }

    @Test fun finishing() {
        show { SessionScreen(12, finishNow = true) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Borst en triceps")).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("summary-open-sets")
        rule.onAllNodes(hasText("Afronden")).onLast().performClick()
        rule.shot("summary")
    }

    @Test fun finished() {
        show { SessionDetailScreen(11) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Bankdrukken")).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("session-detail")
    }

    @Test fun editFinished() {
        show { SessionScreen(11) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Bankdrukken")).fetchSemanticsNodes().isNotEmpty() }
        rule.shot("session-edit")
    }

    @Test fun progress() {
        show { ProgressScreen("Bankdrukken") }
        rule.shot("progress")
    }

    @Test fun template() {
        show { TemplateScreen(1) }
        rule.shot("template")
    }

    @Test fun editTemplate() {
        show { EditTemplateScreen(1) }
        rule.shot("template-edit")
        scrollTo(hasText("Bankdrukken"))
        rule.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeUp() }
        rule.shot("template-exercise")
        scrollTo(hasText("Oefening toevoegen"))
        rule.shot("template-end")
    }

    @Test fun newTemplate() {
        show { NewTemplateScreen() }
        tap("Sjabloon Aanmaken")
        rule.shot("template-new")
        rule.onNodeWithText("Controleer de gemarkeerde velden.").assertExists()
        assertTrue(core.store.pending.value.isEmpty())
    }

    @Test fun templateFromWorkout() {
        show { NewTemplateScreen(11) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Borst en triceps")).fetchSemanticsNodes().isNotEmpty() }
        tap("Sjabloon Aanmaken")
        rule.waitUntil(5000) { core.store.pending.value.isNotEmpty() }
        assertEquals("template.create", core.store.pending.value.single().change.kind)
        assertTrue(went.single().startsWith("/workouts/t/"))
    }

    @Test fun sheets() {
        var open by mutableIntStateOf(0)
        show {
            when (open) {
                0 -> SportSheet({})
                1 -> SportSheet({}, manage = true)
                2 -> MeasurementSheet(body[0]) {}
                3 -> ImportSheet {}
                4 -> nl.sbase.workout.ui.ExerciseHistorySheet("Bankdrukken") {}
            }
        }
        sheet("sheet-sport")
        open = 1
        rule.waitForIdle()
        tap("Nieuwe sport")
        sheet("sheet-sport-new")
        for ((index, name) in listOf("measurement", "import", "exercise-history").withIndex()) {
            open = index + 2
            sheet("sheet-$name")
        }
    }

    private fun scrollTo(matcher: SemanticsMatcher) = rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(matcher)
    private fun press(label: String, last: Boolean = false) = rule.onAllNodes(hasContentDescription(label)).let { if (last) it.onLast() else it.onFirst() }.performClick()

    private fun openSession(id: Long = 12) {
        show { SessionScreen(id) }
        rule.waitUntil(5000) { rule.onAllNodes(hasText("Bankdrukken")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun sessionStates() {
        openSession()
        rule.onAllNodes(hasContentDescription("Categorie en materiaal beheren", substring = true)).onFirst().performClick()
        rule.shot("session-tags")
        rule.onAllNodes(hasContentDescription("Meer opties"))[1].performClick()
        sheet("session-menu")
        tap("Oefening bewerken")
        rule.shot("session-exercise-edit")
    }

    @Test fun replacing() {
        openSession()
        press("Meer opties", last = true)
        rule.waitForIdle()
        tap("Oefening vervangen")
        sheet("sheet-replace")
    }

    @Test fun addingToWorkout() {
        openSession()
        scrollTo(hasText("Oefening toevoegen"))
        tap("Oefening toevoegen")
        rule.shot("session-add")
    }

    @Test fun everythingDone() {
        runBlocking { core.store.put(WorkoutDocs.session(12), running.copy(exercises = running.exercises.map { exercise -> exercise.copy(sets = exercise.sets.map { it.copy(completed = 1) }) })) }
        openSession()
        rule.shot("session-done")
    }

    @Test fun nothingYet() {
        runBlocking {
            core.store.put(WorkoutDocs.templates, emptyList())
            core.store.put(WorkoutDocs.sessions, emptyList())
            core.store.put(WorkoutDocs.records, emptyList())
            core.store.put(WorkoutDocs.measurements, emptyList())
            core.store.put(WorkoutDocs.exercises, emptyList())
            core.store.put(WorkoutDocs.activity, ActivityHistory())
        }
        show { WorkoutHome(WorkoutTab.Workouts) }
        rule.shot("empty-workouts")
        for (tab in listOf("Lichaam", "Oefeningen", "Geschiedenis", "Activiteit")) {
            rule.onNodeWithContentDescription(tab).performClick()
            rule.shot("empty-${tab.lowercase()}")
        }
    }

    @Test fun homeBelow() {
        show { WorkoutHome(WorkoutTab.Workouts) }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeUp() }
        rule.shot("home-below")
    }

    @Test fun filters() {
        show { WorkoutHome(WorkoutTab.Exercises) }
        rule.waitForIdle()
        tap("Alle categorieën")
        sheet("exercises-menu")
        rule.onAllNodes(hasText("Cardio")).onLast().performClick()
        rule.shot("exercises-filtered")
    }

    @Test fun merging() {
        show { MergeSheet("Bankdrukken", {}) }
        sheet("sheet-merge")
    }

    @Test fun bodyBelow() {
        show { WorkoutHome(WorkoutTab.Body) }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeUp() }
        rule.shot("body-log")
        scrollTo(hasText("Meting"))
        tap("Meting")
        sheet("sheet-measurement-new")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h800dp-420dpi", fontScale = 1.3f)
    fun narrowHome() {
        show { WorkoutHome(WorkoutTab.Workouts) }
        for (tab in listOf("Workouts", "Lichaam", "Oefeningen", "Geschiedenis", "Activiteit")) {
            rule.onNodeWithContentDescription(tab).performClick()
            rule.shot("narrow-${tab.lowercase()}")
        }
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h800dp-420dpi", fontScale = 1.3f)
    fun narrowSession() {
        openSession()
        rule.shot("narrow-session")
    }

    @Test @Config(sdk = [35], qualifiers = "nl-rNL-w360dp-h800dp-420dpi", fontScale = 1.3f)
    fun narrowPages() {
        var page by mutableIntStateOf(0)
        show {
            when (page) {
                0 -> SessionDetailScreen(11)
                1 -> ProgressScreen("Bankdrukken")
                2 -> TemplateScreen(1)
                3 -> EditTemplateScreen(1)
                else -> SessionScreen(11)
            }
        }
        for ((index, name) in listOf("detail", "progress", "template", "template-edit", "edit").withIndex()) {
            page = index
            rule.waitForIdle()
            Thread.sleep(200)
            rule.shot("narrow-$name")
        }
    }

    private fun sheet(name: String) {
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).let { roots ->
            val last = roots.fetchSemanticsNodes().lastIndex
            roots[last].captureRoboImage(nl.sbase.testkit.shotPath(name))
        }
    }
}
