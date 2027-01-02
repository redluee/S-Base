package nl.sbase.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.app.AppLock
import nl.sbase.app.R
import nl.sbase.core.app.Modules
import nl.sbase.core.app.Sync
import nl.sbase.core.app.core
import nl.sbase.core.text.t
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportIcons

private const val ACTIVITY = "/workouts/activity"
private val NARROW = DpSize(110.dp, 40.dp)
private val WIDE = DpSize(170.dp, 40.dp)
private val HIGH = DpSize(110.dp, 100.dp)

/** The last seven days, and one tap for the sport of today. */
class SportWidget : GlanceAppWidget() {
    override val stateDefinition = null
    override val sizeMode = SizeMode.Responsive(setOf(NARROW, WIDE, HIGH))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val faces = context.surfaces.sport
        val first = faces.now()
        provideContent {
            val face by faces.collectAsState(first)
            SportContent(face ?: first)
        }
    }
}

class SportWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SportWidget()

    override fun onReceive(context: Context, intent: Intent) {
        context.surfaces.check()
        super.onReceive(context, intent)
    }
}

private val SPORT = ActionParameters.Key<Long>("sport")
private val DONE = ActionParameters.Key<Boolean>("done")

class SetSportToday : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[SPORT] ?: return
        val done = parameters[DONE] ?: return
        val core = context.core
        core.ready()
        if (setSportToday(core, AppLock.isOn(context), id, done)) {
            Sync.later(context)
            withTimeoutOrNull(2_000) { context.surfaces.sport.first { face -> (face as? Face.Open)?.board?.let { it.done == done } ?: true } }
        }
        SportWidget().updateAll(context)
    }
}

@Composable
internal fun SportContent(face: Face<SportBoard>, size: DpSize = LocalSize.current) {
    val high = size.height >= HIGH.height
    Frame {
        when (face) {
            Face.Closed -> OpenApp(ACTIVITY, explained = false)
            Face.Waiting -> OpenApp(ACTIVITY, explained = high)
            is Face.Open -> if (high) HighBoard(face.board) else LowBoard(face.board, wide = size.width >= WIDE.width)
        }
    }
}

@Composable
private fun LowBoard(board: SportBoard, wide: Boolean) = Row(
    GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    // Seven letters do not fit next to the button in two cells.
    Marks(board, GlanceModifier.defaultWeight(), if (wide) 11.dp else 8.dp, letters = wide)
    Spacer(GlanceModifier.width(8.dp))
    Box(GlanceModifier.size(48.dp).clickable(tap(board)), contentAlignment = Alignment.Center) {
        Box(
            GlanceModifier.size(40.dp).background(if (board.done) accent("workout") else colors.raised).cornerRadius(20.dp),
            contentAlignment = Alignment.Center,
        ) { SportIcon(board, describe(board)) }
    }
}

@Composable
private fun HighBoard(board: SportBoard) = Column(
    GlanceModifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Marks(board, GlanceModifier.fillMaxWidth(), 14.dp, letters = true)
    Spacer(GlanceModifier.height(10.dp))
    Row(
        GlanceModifier.fillMaxWidth().height(48.dp).background(if (board.done) accent("workout") else colors.raised)
            .cornerRadius(colors.controlRadius).clickable(tap(board)).padding(horizontal = 8.dp)
            .semantics { contentDescription = describe(board) },
        verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SportIcon(board, null)
        Spacer(GlanceModifier.width(8.dp))
        Text(
            board.sport?.let { if (board.done) t("widget.done", "sport" to it.name) else it.name } ?: t("widget.pickSport"),
            style = style(if (board.done) colors.onAccent else colors.text, weight = FontWeight.Medium), maxLines = 1,
        )
    }
}

@Composable
private fun tap(board: SportBoard): Action {
    val sport = board.sport ?: return open(ACTIVITY)
    return actionRunCallback<SetSportToday>(actionParametersOf(SPORT to sport.sportId, DONE to !board.done))
}

private fun describe(board: SportBoard): String {
    val sport: Sport = board.sport ?: return t("widget.pickSport")
    return t(if (board.done) "widget.unlog" else "widget.log", "sport" to sport.name)
}

@Composable
private fun SportIcon(board: SportBoard, description: String?) {
    val sport = board.sport
    val pixels = (22 * LocalContext.current.resources.displayMetrics.density).toInt()
    Image(
        if (sport == null) ImageProvider(R.drawable.ic_add) else ImageProvider(SportIcons.of(sport.icon).toBitmap(pixels)),
        description, GlanceModifier.size(22.dp),
        colorFilter = ColorFilter.tint(ColorProvider(if (board.done) colors.onAccent else colors.text)),
    )
}

@Composable
private fun Marks(board: SportBoard, modifier: GlanceModifier, size: Dp, letters: Boolean) = Row(
    modifier.clickable(open(ACTIVITY)).semantics { contentDescription = t("widget.active", "count" to board.active) },
) {
    for (day in board.days) Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(ImageProvider(day.picture), null, GlanceModifier.size(size), colorFilter = ColorFilter.tint(ColorProvider(day.color)))
        if (letters) Text(
            day.letter, GlanceModifier.padding(top = 2.dp),
            style(if (day.isToday) colors.text else colors.subtle, 11.sp, if (day.isToday) FontWeight.Bold else FontWeight.Normal, TextAlign.Center),
            maxLines = 1,
        )
    }
}

private val DayMark.picture
    get() = when (kind) {
        DayKind.Rest -> if (isToday) R.drawable.ic_mark_today else R.drawable.ic_mark_rest
        DayKind.Workout -> R.drawable.ic_mark_workout
        DayKind.Sport -> R.drawable.ic_mark_sport
        DayKind.Both -> R.drawable.ic_mark_both
    }

private val DayMark.color
    get() = if (kind == DayKind.Rest) colors.subtle else Modules.byId("workout")?.color ?: accent("workout")
