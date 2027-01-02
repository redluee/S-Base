package nl.sbase.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.app.AppLock
import nl.sbase.app.R
import nl.sbase.core.app.Sync
import nl.sbase.core.app.core
import nl.sbase.core.text.t
import nl.sbase.todo.DueTone

private val SMALL = DpSize(110.dp, 110.dp)
private val WIDE = DpSize(170.dp, 110.dp)

/** The open tasks on the home screen. */
class TodoWidget : GlanceAppWidget() {
    override val stateDefinition = null
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val faces = context.surfaces.todo
        val first = faces.now()
        provideContent {
            val face by faces.collectAsState(first)
            TodoContent(face ?: first)
        }
    }
}

class TodoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodoWidget()

    override fun onReceive(context: Context, intent: Intent) {
        context.surfaces.check()
        super.onReceive(context, intent)
    }
}

private val TASK = ActionParameters.Key<Long>("task")

class CompleteTask : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TASK] ?: return
        val core = context.core
        core.ready()
        if (completeTask(core, AppLock.isOn(context), id)) {
            // The process may end right after this, so the sending does not depend on it.
            Sync.later(context)
            withTimeoutOrNull(2_000) { context.surfaces.todo.first { face -> (face as? Face.Open)?.board?.rows?.none { it.id == id } ?: true } }
        }
        TodoWidget().updateAll(context)
    }
}

@Composable
internal fun TodoContent(face: Face<TodoBoard>, size: DpSize = LocalSize.current) = Frame {
    when (face) {
        Face.Closed -> OpenApp("/todo", explained = false)
        Face.Waiting -> OpenApp("/todo", explained = true)
        is Face.Open -> Column(GlanceModifier.fillMaxSize()) {
            TodoHeader(face.board)
            if (face.board.rows.isEmpty()) Box(
                GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 24.dp).clickable(open("/todo")),
                contentAlignment = Alignment.Center,
            ) { Text(t("todo.empty"), style = style(colors.muted, align = TextAlign.Center)) }
            else LazyColumn(GlanceModifier.fillMaxSize().padding(horizontal = 4.dp)) {
                items(face.board.rows, { it.id }) { TaskLine(it, wide = size.width >= WIDE.width) }
                if (face.board.more > 0) item {
                    Box(GlanceModifier.fillMaxWidth().height(48.dp).clickable(open("/todo")), contentAlignment = Alignment.Center) {
                        Text(t("widget.more", "count" to face.board.more), style = style(colors.muted, 12.sp))
                    }
                }
                item { Spacer(GlanceModifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun TodoHeader(board: TodoBoard) = Row(
    GlanceModifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(GlanceModifier.defaultWeight().clickable(open("/todo"))) {
        Text(t("widget.todo"), style = style(size = 16.sp, weight = FontWeight.Bold), maxLines = 1)
        if (board.urgent > 0) Text(t("widget.urgent", "count" to board.urgent), style = style(colors.muted, 12.sp), maxLines = 1)
    }
    Box(GlanceModifier.size(48.dp).clickable(open("/todo?add=1")), contentAlignment = Alignment.Center) {
        Box(GlanceModifier.size(36.dp).background(colors.raised).cornerRadius(18.dp), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_add), t("todo.add"), GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(ColorProvider(accent("todo"))))
        }
    }
}

@Composable
private fun TaskLine(row: TodoRow, wide: Boolean) = Row(
    GlanceModifier.fillMaxWidth().padding(end = if (wide) 12.dp else 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(
        GlanceModifier.size(48.dp).clickable(actionRunCallback<CompleteTask>(actionParametersOf(TASK to row.id))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.ic_widget_check), t("todo.row.complete", "title" to row.title), GlanceModifier.size(22.dp),
            colorFilter = ColorFilter.tint(ColorProvider(row.color)),
        )
    }
    Column(GlanceModifier.defaultWeight().clickable(open("/todo?task=${row.id}")).padding(vertical = 6.dp)) {
        Text(row.title, style = style(), maxLines = 2)
        if (row.due != null) Text(row.due.label, style = style(row.due.tone.color, 12.sp, FontWeight.Medium), maxLines = 1)
    }
    if (row.flagged && wide) Image(
        ImageProvider(R.drawable.ic_widget_flag), t("todo.row.flagged"), GlanceModifier.padding(start = 6.dp).size(20.dp, 14.dp),
        colorFilter = ColorFilter.tint(ColorProvider(accent("todo"))),
    )
}

private val DueTone.color: Color
    get() = when (this) {
        DueTone.Overdue -> colors.danger
        DueTone.Today -> accent("todo")
        DueTone.Soon -> colors.text
        DueTone.Later -> colors.muted
    }
