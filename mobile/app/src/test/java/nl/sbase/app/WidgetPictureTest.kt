package nl.sbase.app

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import nl.sbase.app.widget.Face
import nl.sbase.app.widget.SportContent
import nl.sbase.app.widget.TodoContent
import nl.sbase.app.widget.sportBoard
import nl.sbase.app.widget.todoBoard
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.Dates
import nl.sbase.todo.TodoCategory
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.TodoTask
import nl.sbase.workout.ActivityHistory
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.WorkoutDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** Draws the widgets as the launcher does. The pictures in `build/screenshots` are also the ones in the widget picker. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPictureTest {
    private val today = Dates.today()
    private val tasks = TodoSnapshot(
        listOf(
            TodoTask(1, "Boodschappen doen", categoryId = 2, dueDate = today.toString()),
            TodoTask(2, "Presentatie afmaken", categoryId = 1, dueDate = today.minusDays(1).toString(), flagged = true),
            TodoTask(3, "Plantjes water geven", categoryId = 3),
            TodoTask(4, "Fiets naar de maker brengen", categoryId = 2, dueDate = today.plusDays(1).toString()),
        ),
        listOf(TodoCategory(1, "Werk", "sky"), TodoCategory(2, "Thuis", "amber"), TodoCategory(3, "Tuin", "teal")),
    )
    private fun day(ago: Long) = today.minusDays(ago).toString()
    private val activity = ActivityHistory(
        listOf(Sport(1, "Hardlopen", "run")), listOf(SportDay(day(2), 1), SportDay(day(4), 1)), listOf(WorkoutDay(1, "Kracht", day(1)), WorkoutDay(2, "Kracht", day(4))),
    )
    private val done = activity.copy(sportDays = activity.sportDays + SportDay(day(0), 1))

    init {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
    }

    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun draw(name: String, size: DpSize, content: @Composable () -> Unit): List<String> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val views = runBlocking { GlanceRemoteViews().compose(context, size, content = content).remoteViews }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val frame = AppWidgetHostView(activity)
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        activity.setContentView(frame, ViewGroup.LayoutParams(width, height))
        frame.addView(views.apply(activity, frame))
        repeat(3) {
            shadowOf(Looper.getMainLooper()).idle()
            frame.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(height, EXACTLY))
            frame.layout(0, 0, width, height)
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        // Only the hardware renderer draws rounded corners.
        val at = IntArray(2).also(frame::getLocationInWindow)
        PixelCopy.request(
            activity.window, Rect(at[0], at[1], at[0] + width, at[1] + height), bitmap, { assertEquals(PixelCopy.SUCCESS, it) },
            Handler(Looper.getMainLooper()),
        )
        shadowOf(Looper.getMainLooper()).idle()
        File("build/screenshots").mkdirs()
        File(nl.sbase.testkit.shotPath(name)).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return texts(frame)
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun `tasks in every size`() {
        val face = Face.Open(todoBoard(tasks, today))
        assertTrue(draw("widget-todo", DpSize(250.dp, 250.dp)) { TodoContent(face) }.containsAll(tasks.tasks.map { it.title }))
        draw("widget-todo-small", DpSize(130.dp, 110.dp)) { TodoContent(face) }
        draw("widget-todo-empty", DpSize(180.dp, 180.dp)) { TodoContent(Face.Open(todoBoard(TodoSnapshot(), today))) }
    }

    @Test fun `closed widgets show nothing but the way in`() {
        for (content in listOf<@Composable () -> Unit>({ TodoContent(Face.Closed) }, { SportContent(Face.Closed, DpSize(200.dp, 60.dp)) })) {
            val texts = draw("widget-closed", DpSize(200.dp, 110.dp), content)
            assertTrue(texts.contains("Open S-Base"))
            assertFalse(texts.any { it.isNotBlank() && it != "Open S-Base" })
        }
        draw("widget-waiting", DpSize(130.dp, 110.dp)) { TodoContent(Face.Waiting) }
    }

    @Test fun `sport in every size`() {
        for ((name, size) in listOf("low" to DpSize(250.dp, 60.dp), "narrow" to DpSize(130.dp, 56.dp), "high" to DpSize(180.dp, 120.dp))) {
            draw("widget-sport-$name", size) { SportContent(Face.Open(sportBoard(activity, today)), size) }
            draw("widget-sport-$name-done", size) { SportContent(Face.Open(sportBoard(done, today)), size) }
        }
        draw("widget-sport-none", DpSize(180.dp, 120.dp)) { SportContent(Face.Open(sportBoard(ActivityHistory(), today)), DpSize(180.dp, 120.dp)) }
    }
}
