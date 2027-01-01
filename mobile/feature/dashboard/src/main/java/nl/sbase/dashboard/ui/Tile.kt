package nl.sbase.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.Glance
import nl.sbase.dashboard.PlacedTile
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.Visibility
import nl.sbase.dashboard.WorkoutGlance

internal val TileShape = RoundedCornerShape(24.dp)
private val PAD = 14.dp

/** What can happen on a tile. Stays the same object, so a tile is only drawn again when its own data changes. */
@Stable
internal interface TileActions {
    fun open(module: AppModule)
    fun openTask(id: Long)
    fun addTask()
    fun sports()
    fun show(id: String, visibility: Visibility)
    fun resize(id: String, size: TileSize)
    fun reopen(id: String)
    fun step(id: String, by: Int)
}

/** How a tile looks, apart from its data: what size its contents are made for, and which money is shown. */
@Immutable
internal data class TileLook(val size: TileSize, val rows: Int, val visibility: Visibility, val editing: Boolean)

@Composable
internal fun Tile(module: AppModule, placed: PlacedTile, look: TileLook, glance: Glance?, todo: TodoTileState?, actions: TileActions) {
    val surface = Sb.colors.surface
    Box(
        Modifier.fillMaxSize()
            .then(if (look.editing) Modifier.editActions(module, placed, actions) else Modifier.tap(label = t("dashboard.openModule", "module" to module.title), shape = TileShape) { actions.open(module) })
            .clip(TileShape)
            .drawWithCache {
                val glow = Brush.radialGradient(
                    listOf(module.color.copy(alpha = 0.13f), Color.Transparent), Offset(size.width, size.height), maxOf(size.width, size.height) * 0.85f,
                )
                onDrawBehind {
                    drawRect(surface)
                    drawRect(glow)
                }
            }
            .border(1.dp, if (look.editing) module.color.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.07f), TileShape),
    ) {
        when {
            placed.isCompact -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.Center) {
                Header(module) { if (!look.editing) TileButton(Lucide.ChevronDown, t("dashboard.layout.reopen", "module" to module.title)) { actions.reopen(module.id) } }
            }
            module.id == "todo" && todo != null -> TodoTile(module, look, todo, actions)
            glance is WorkoutGlance -> WorkoutTile(module, look, glance, actions)
            else -> GlanceTile(module, look, tileContent(glance, look.size, module.color), actions)
        }
        if (look.editing) SizeButtons(module, placed, actions)
    }
}

/** What dragging and the buttons do, for who works without seeing the screen. */
@Composable
private fun Modifier.editActions(module: AppModule, placed: PlacedTile, actions: TileActions): Modifier {
    val labels = listOf("dashboard.app.moveBack", "dashboard.app.moveOn").map { t(it) }
    return semantics(mergeDescendants = true) {
        contentDescription = module.title
        customActions = labels.mapIndexed { index, label ->
            CustomAccessibilityAction(label) {
                actions.step(placed.id, if (index == 0) -1 else 1)
                true
            }
        }
    }
}

@Composable
private fun BoxScope.SizeButtons(module: AppModule, placed: PlacedTile, actions: TileActions) {
    val edge = if (placed.isCompact) Modifier.align(Alignment.CenterEnd).padding(end = 6.dp) else Modifier.align(Alignment.BottomEnd).padding(8.dp)
    Row(edge.clip(CircleShape).background(Color(0xF0303034)).border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)) {
        placed.smaller?.let { SbIconButton(Lucide.Minus, t("dashboard.layout.smaller", "module" to module.title), { actions.resize(placed.id, it) }) }
        placed.larger?.let { SbIconButton(Lucide.Plus, t("dashboard.layout.larger", "module" to module.title), { actions.resize(placed.id, it) }) }
    }
}

/** Badge, name and at most one button. */
@Composable
internal fun Header(module: AppModule, detail: String? = null, button: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        ModuleBadge(module, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text(module.title, style = Sb.type.title.copy(fontSize = 15.sp, lineHeight = 19.sp), maxLines = if (detail == null && ' ' in module.title) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
        }
        button?.invoke()
    }
}

/** The button in the corner of a tile: small to the eye, 48dp for the finger. */
@Composable
internal fun TileButton(icon: ImageVector, label: String, tint: Color = Sb.colors.muted, fill: Color = Color.Transparent, onClick: () -> Unit) {
    Box(Modifier.size(34.dp, 36.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.offset(x = 4.dp).requiredSize(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(34.dp).background(fill, CircleShape))
            SbIconButton(icon, label, onClick, tint = tint, iconSize = 19.dp)
        }
    }
}

@Composable
private fun VisibilityButton(module: AppModule, visibility: Visibility, actions: TileActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        TileButton(if (visibility == Visibility.All) Lucide.Eye else Lucide.EyeOff, t("dashboard.visibility.label", "module" to module.title)) { open = true }
        SbMenu(
            open, { open = false },
            Visibility.entries.map { MenuItem(t("dashboard.visibility.${it.key}"), if (it == visibility) Lucide.Check else null) { actions.show(module.id, it) } },
        )
    }
}

@Composable
private fun GlanceTile(module: AppModule, look: TileLook, content: TileContent?, actions: TileActions) {
    val isMoney = module.id == "finance" || module.id == "cashflow"
    val large = look.size == TileSize.Large
    if (content == null) Watermark(module, if (large) 210.dp else 112.dp)
    Column(Modifier.fillMaxSize().padding(PAD)) {
        Header(module) {
            if (isMoney && !look.editing) VisibilityButton(module, look.visibility, actions)
            else if (module.id == "todo" && !look.editing) TileButton(Lucide.Plus, t("todo.add"), Sb.colors.onAccent, Sb.colors.accent, actions::addTask)
            else if (module.external && !look.editing) Icon(Lucide.ArrowUpRight, null, Modifier.size(20.dp), tint = Sb.colors.muted)
        }
        Spacer(Modifier.height(8.dp))
        when {
            look.visibility == Visibility.Chart -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomStart) {
                content?.chart?.invoke() ?: Text(t("dashboard.visibility.noChart"), style = Sb.type.small, color = Sb.colors.muted)
            }
            content == null -> {
                Spacer(Modifier.weight(1f))
                Text(module.subtitle, style = Sb.type.small, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            look.size == TileSize.Wide -> Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Bottom) { Words(content, look.size, module.color) }
                (content.visual ?: content.chart)?.let { visual -> Box(Modifier.weight(1f).fillMaxHeight()) { visual() } }
            }
            large -> {
                Box(Modifier.weight(1f).fillMaxWidth()) { (content.visual ?: content.chart)?.invoke() }
                Spacer(Modifier.height(12.dp))
                Words(content, look.size, module.color)
            }
            else -> {
                Box(Modifier.weight(1f).fillMaxWidth()) { content.chart?.invoke() }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { Words(content, look.size, module.color) }
                    content.mini?.invoke()
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Words(content: TileContent, size: TileSize, color: Color) {
    content.value?.let { value ->
        val base = if (content.isText) Sb.type.heading else Sb.type.number
        val points = when (size) {
            TileSize.Large -> if (content.isText) 22.sp else 30.sp
            TileSize.Wide -> if (content.isText) 17.sp else 23.sp
            else -> if (content.isText) 15.sp else 19.sp
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            content.status?.let { StatusDot(it, color) }
            Text(
                value, style = base.copy(fontSize = points, lineHeight = points * 1.2f), maxLines = if (content.isText) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    content.caption?.let {
        Text(it, Modifier.padding(top = 2.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = if (size == TileSize.Small) 1 else 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A large glyph behind a tile that has nothing to draw. */
@Composable
private fun Watermark(module: AppModule, size: Dp) = Box(Modifier.fillMaxSize(), Alignment.BottomEnd) {
    Icon(module.icon, null, Modifier.offset(size * 0.16f, size * 0.18f).size(size), tint = module.color.copy(alpha = 0.12f))
}
