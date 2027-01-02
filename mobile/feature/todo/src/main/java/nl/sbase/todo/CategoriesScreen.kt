package nl.sbase.todo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

private fun summaryOf(category: TodoCategory, data: TodoSnapshot): String {
    val projects = data.projects.count { it.categoryId == category.id }
    return listOfNotNull(
        if (category.isSystem) t("todo.manage.systemShort") else null,
        t("todo.manage.openCount", "count" to data.tasks.count { it.categoryId == category.id }),
        if (projects == 1) t("todo.manage.projectCountOne") else if (projects > 1) t("todo.manage.projectCount", "count" to projects) else null,
    ).joinToString(" · ")
}

/** What the sheet of the categories shows. */
sealed interface Managing {
    data object List : Managing
    data object New : Managing
    data class Edit(val id: Long) : Managing

    companion object {
        internal val Saver = Saver<Managing?, String>(
            { when (it) { null -> ""; List -> "list"; New -> "new"; is Edit -> it.id.toString() } },
            { when (it) { "" -> null; "list" -> List; "new" -> New; else -> Edit(it.toLong()) } },
        )
    }
}

private val ViewEntrance = Entrance(220, Motion.EaseOut, y = 6.dp)

/** `todo/manage-sheet.tsx`: all categories, and behind each its name, colour, icon and projects. Changes save themselves. */
@Composable
internal fun ManageSheet(view: Managing, onView: (Managing) -> Unit, onClose: () -> Unit) {
    val core = LocalCore.current
    val actions = rememberTodoActions()
    val confirm = rememberConfirm()
    val state by rememberDoc(TodoDocs.snapshot)
    val data = state.data
    val wanted = (view as? Managing.Edit)?.id
    val real = wanted?.let { remember(it) { core.store.realId(it) }.collectAsState(core.store.currentId(it)).value }
    val editing = data?.categories?.firstOrNull { it.id == real }
    val shown = if (wanted != null && editing == null && data != null) Managing.List else view
    SbSheet(onClose, scrolls = false) { close ->
        BackHandler(shown != Managing.List) { onView(Managing.List) }
        Column(Modifier.outset(start = 4.dp, top = 8.dp, end = 4.dp).imePadding()) {
            Row(
                // It does not scroll itself, but lets the sheet be dragged by it.
                Modifier.fillMaxWidth().outset(start = 8.dp, end = 8.dp).verticalScroll(rememberScrollState()).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (shown == Managing.List) Box(Modifier.size(44.dp))
                else SbIconButton(Lucide.ChevronLeft, t("todo.manage.back"), { onView(Managing.List) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
                Text(
                    when (shown) { Managing.List -> t("todo.manage.title"); Managing.New -> t("todo.manage.newCategory"); else -> editing?.displayName.orEmpty() },
                    Modifier.weight(1f).semantics { heading() }, style = Sb.type.title.copy(fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                SbIconButton(Lucide.X, t("todo.manage.close"), close, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            }
            if (data != null) key(shown) {
                Column(
                    Modifier.weight(1f, fill = false).outset(start = 2.dp, end = 2.dp).verticalScroll(rememberScrollState()).enter(ViewEntrance)
                        .padding(start = 2.dp, top = 8.dp, end = 2.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(if (shown == Managing.List) 12.dp else 24.dp),
                ) {
                    when {
                        shown == Managing.List -> CategoryList(data, actions, onView)
                        shown == Managing.New -> Creator(nextFreeColor(data.categories)) { name, color, icon ->
                            val change = TodoChanges.createCategory(name, color, icon)
                            actions.submit(change)
                            onView(Managing.Edit(checkNotNull(change.newId)))
                        }
                        editing != null -> {
                            Editor(editing, projectsOf(data.projects, editing.id), actions)
                            if (!editing.isSystem) DeleteCategory {
                                val open = data.tasks.count { it.categoryId == editing.id }
                                confirm(
                                    t("todo.manage.deleteCategory"),
                                    if (open > 0) t("todo.manage.deleteCategoryConfirm", "name" to editing.name, "count" to open)
                                    else t("todo.manage.deleteCategoryConfirmEmpty", "name" to editing.name),
                                ) {
                                    actions.submit(TodoChanges.deleteCategory(editing))
                                    onView(Managing.List)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A line over the top of a row, in from both sides. */
@Composable
internal fun Modifier.lineAbove(inset: Dp): Modifier {
    val line = Sb.colors.text.copy(alpha = 0.06f)
    return drawBehind { drawRect(line, Offset(inset.toPx(), 0f), Size(size.width - 2 * inset.toPx(), 1.dp.toPx())) }
}

@Composable
internal fun Modifier.listCard(shape: Shape) = clip(shape).background(Sb.colors.text.copy(alpha = 0.03f)).ring(shape)

@Composable
internal fun Modifier.liftable(lifted: Boolean, shape: Shape) = if (lifted) background(Sb.colors.raised, shape).ring(shape, 0.1f) else this

@Composable
private fun CategoryList(data: TodoSnapshot, actions: TodoActions, onView: (Managing) -> Unit) {
    val core = LocalCore.current
    val keys = remember(core) { StableKeys(core.store) }
    val ids = data.categories.map { it.id }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(data.categories) { it.id }
    val stable = remember(ids) { keys.of(ids) }
    val shape = RoundedCornerShape(18.dp)
    if (shown.isEmpty()) Text(
        t("todo.manage.empty"), Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 24.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center,
    )
    else SlideColumn(
        shown, { stable[it.id] ?: it.id },
        { from, to ->
            val next = ids.toMutableList().apply { add(to, removeAt(from)) }
            order.ids = next
            actions.submit(TodoChanges.reorderCategories(next))
        },
        Modifier.listCard(shape),
    ) { index, category, lifted ->
        Row(
            (if (index > 0 && !lifted) Modifier.lineAbove(16.dp) else Modifier).liftable(lifted, shape)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = t("todo.manage.edit", "name" to category.displayName)) { onView(Managing.Edit(category.id)) }
                .then(handle()).fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryTile(category.icon, todoColor(category.color))
            Column(Modifier.weight(1f)) {
                Text(category.displayName, style = Sb.type.text.copy(fontSize = 15.sp, lineHeight = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summaryOf(category, data), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted.copy(alpha = 0.6f))
        }
    }
    val edge = Sb.colors.text.copy(alpha = 0.15f)
    Row(
        Modifier.fillMaxWidth().tap(shape = shape) { onView(Managing.New) }.drawBehind {
            val line = 1.dp.toPx()
            drawRoundRect(
                edge, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(18.dp.toPx()),
                Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * line, 3 * line))),
            )
        }.heightIn(min = 56.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).background(Sb.colors.text.copy(alpha = 0.06f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(Lucide.Plus, null, Modifier.size(18.dp), tint = Sb.colors.muted)
        }
        Text(t("todo.manage.newCategory"), style = Sb.type.text.copy(fontSize = 15.sp), color = Sb.colors.muted)
    }
    if (shown.size > 1) Text(
        t("todo.manage.reorderHint"), Modifier.fillMaxWidth().padding(horizontal = 4.dp), style = Sb.type.small, color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.8f), textAlign = TextAlign.Center,
    )
}

@Composable
private fun DeleteCategory(onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().tap(shape = shape, onTap = onClick).ring(shape, 0.3f, Sb.colors.danger).heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Trash2, null, Modifier.size(16.dp), tint = Sb.colors.danger)
        Text(t("todo.manage.deleteCategory"), style = Sb.type.text, color = Sb.colors.danger)
    }
}
