package nl.sbase.dashboard.ui

import nl.sbase.core.ui.Accents
import nl.sbase.core.ui.Squircle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.OriginAnchor
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.dashboard.Glance
import nl.sbase.dashboard.PlacedTile
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.Visibility
import nl.sbase.dashboard.WorkoutGlance

internal val PAD = 14.dp

/** What can happen on a tile. Stays the same object, so a tile is only drawn again when its own data changes. */
@Stable
internal interface TileActions {
    /** [from] is the place of the tile in the window, out of which the module opens. */
    fun open(module: AppModule, from: Rect)
    fun openTask(id: Long)
    fun addTask(from: OriginAnchor)
    fun sports()
    fun show(id: String, visibility: Visibility)
    fun resize(id: String, size: TileSize)
    fun reopen(id: String)
    fun step(id: String, by: Int)
}

/** How a tile looks, apart from its data. [roomy] is for the four columns of a wide screen, which have larger letters. */
@Immutable
internal data class TileLook(val size: TileSize, val rows: Int, val visibility: Visibility, val editing: Boolean, val roomy: Boolean = false)

@Composable
internal fun Tile(module: AppModule, placed: PlacedTile, look: TileLook, glance: Glance?, todo: TodoTileState?, dragged: Boolean, actions: TileActions) {
    val bounds = remember { arrayOf(Rect.Zero) }
    val dim by animateFloatAsState(if (look.editing) 0.55f else 1f, tween(300, easing = Motion.InOut), label = "arranging")
    val edge = if (Sb.colors.isLight) Sb.colors.cardEdge else Color.White.copy(alpha = 0.07f)
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { bounds[0] = it.boundsInWindow() }
            .then(if (look.editing) Modifier.editActions(module, placed, actions) else Modifier.opens(t("dashboard.openModule", "module" to module.title)) { actions.open(module, bounds[0]) })
            .clip(TileShape).tileGround(module.color, Sb.colors.surface, grainy = !Sb.colors.isLight)
            .border(if (dragged) 1.5.dp else 1.dp, if (dragged) module.color else edge, TileShape),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = dim }) {
            when {
                placed.isCompact -> Column(Modifier.fillMaxSize().padding(horizontal = PAD), Arrangement.Center) {
                    Header(module, TileSize.Compact) { TileButton(Lucide.ChevronDown, t("dashboard.layout.reopen", "module" to module.title), !look.editing) { actions.reopen(module.id) } }
                }
                module.id == "todo" && todo != null -> TodoTile(module, look, todo, actions)
                glance is WorkoutGlance -> WorkoutTile(module, look, glance, actions)
                else -> GlanceTile(module, look, tileContent(glance, look, module.color), actions)
            }
        }
        if (look.editing) {
            Grip(module, placed)
            SizeButtons(module, placed, actions)
        }
    }
}

/** A tile gives way a little, and springs back slowly. */
@Composable
private fun Modifier.opens(label: String, onOpen: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size = animateFloatAsState(if (pressed && !Sb.reducedMotion) 0.985f else 1f, tween(250, easing = Motion.Expo), label = "tile")
    return graphicsLayer {
        scaleX = size.value
        scaleY = size.value
    }.clickable(source, null, onClickLabel = label, role = Role.Button, onClick = onOpen)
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

internal val GRIP = 44.dp

internal fun gripInset(size: TileSize) = if (size == TileSize.Small || size == TileSize.Compact) 8.dp else 12.dp

/** Where a tile can be picked up at once; the touch itself is handled by the grid. */
@Composable
private fun BoxScope.Grip(module: AppModule, placed: PlacedTile) {
    val inset = gripInset(placed.size)
    Box(
        Modifier.align(if (placed.isCompact) Alignment.CenterStart else Alignment.TopStart).padding(start = inset, top = if (placed.isCompact) 0.dp else inset)
            .enter(Entrance.Fade).size(GRIP).background(module.color, Squircle(17.6.dp)),
        Alignment.Center,
    ) { Icon(Lucide.GripVertical, null, Modifier.size(20.dp), tint = Accents.inkOn(module.color)) }
}

@Composable
private fun BoxScope.SizeButtons(module: AppModule, placed: PlacedTile, actions: TileActions) = Row(
    Modifier.align(if (placed.isCompact) Alignment.CenterEnd else Alignment.BottomEnd).padding(6.dp).enter(Entrance.Fade)
        .clip(CircleShape).background(Tw.zinc950).border(1.dp, Tw.white.copy(alpha = 0.15f), CircleShape),
) {
    if (!placed.isCompact) SizeButton(Lucide.Minus, t("dashboard.layout.smaller", "module" to module.title), placed.smaller) { actions.resize(placed.id, it) }
    SizeButton(Lucide.Plus, t("dashboard.layout.larger", "module" to module.title), placed.larger) { actions.resize(placed.id, it) }
}

@Composable
private fun SizeButton(icon: ImageVector, label: String, to: TileSize?, onClick: (TileSize) -> Unit) = Box(
    Modifier.size(44.dp).clickable(null, null, to != null, role = Role.Button) { to?.let(onClick) }.semantics { contentDescription = label }, Alignment.Center,
) { Icon(icon, null, Modifier.size(18.dp), tint = if (to == null) Tw.white.copy(alpha = 0.25f) else Tw.zinc100) }

@Composable
private fun BoxScope.GlanceTile(module: AppModule, look: TileLook, content: TileContent?, actions: TileActions) {
    val size = look.size
    val large = size == TileSize.Large
    val isBare = look.visibility != Visibility.Chart && content.let { it == null || (it.visual == null && it.mini == null && it.chart == null && it.corner == null) }
    if (isBare) Watermark(module, large)
    content?.corner?.let { it() }
    val header: @Composable () -> Unit = {
        Header(module, size) {
            if (module.id == "finance" || module.id == "cashflow") VisibilityButton(module, look.visibility, !look.editing, actions)
            else if (module.id == "todo") rememberOriginAnchor().let { anchor -> AddButton(anchor, !look.editing) { actions.addTask(anchor) } }
            else if (module.external) Icon(Lucide.ArrowUpRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        }
    }
    val wideVisual = if (size == TileSize.Wide && look.visibility != Visibility.Chart) content?.visual ?: content?.chart else null
    if (wideVisual != null && content != null) Row(Modifier.fillMaxSize().padding(PAD), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1.2f).fillMaxHeight()) {
            header()
            Spacer(Modifier.weight(1f))
            Words(content, look, module.color)
        }
        Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { wideVisual() }
    } else Column(Modifier.fillMaxSize().padding(PAD)) {
        header()
        when {
            look.visibility == Visibility.Chart -> Box(Modifier.weight(1f).fillMaxWidth().padding(top = if (large) 20.dp else 12.dp), Alignment.BottomStart) {
                content?.chart?.invoke() ?: Text(t("dashboard.visibility.noChart"), style = Sb.type.small, color = Sb.colors.muted)
            }
            content == null -> {
                Spacer(Modifier.weight(1f))
                Text(module.subtitle, style = Sb.type.small, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            large -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) { (content.visual ?: content.chart)?.invoke() }
                Words(content, look, module.color)
            }
            else -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) { if (size == TileSize.Small) content.chart?.invoke() }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { Words(content, look, module.color) }
                    if (size == TileSize.Small) content.mini?.invoke()
                }
            }
        }
    }
}

/** The size of the figure or words on a tile. */
internal fun valueSize(look: TileLook, isText: Boolean): TextUnit = when (look.size) {
    TileSize.Large -> if (look.roomy) 36.sp else 30.sp
    TileSize.Wide -> if (isText) (if (look.roomy) 20.sp else 18.sp) else if (look.roomy) 28.sp else 24.sp
    else -> if (isText) (if (look.roomy) 18.sp else 16.sp) else if (look.roomy) 24.sp else 18.sp
}

@Composable
internal fun valueStyle(size: TextUnit) =
    Sb.type.text.copy(fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.Medium, letterSpacing = (-0.025).em, fontFeatureSettings = "tnum")

@Composable
private fun Words(content: TileContent, look: TileLook, color: Color) {
    content.value?.let { value ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            content.status?.let { StatusDot(it, color) }
            Text(value, style = valueStyle(valueSize(look, content.isText)), maxLines = if (content.isText) 2 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
    content.caption?.let {
        Text(it, Modifier.padding(top = 4.dp), style = Sb.type.small.copy(lineHeight = 16.5.sp), color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A large glyph behind a tile that has nothing to draw. */
@Composable
private fun BoxScope.Watermark(module: AppModule, large: Boolean) = Icon(
    if (large) remember(module) { module.icon.thinner() } else module.icon, null,
    Modifier.align(Alignment.BottomEnd).offset(if (large) 32.dp else 20.dp, if (large) 48.dp else 24.dp).requiredSize(if (large) 256.dp else 128.dp),
    tint = module.color.copy(alpha = 0.12f),
)

/** The same glyph with lines of 1.5 instead of 2, which would be heavy at this size. */
private fun ImageVector.thinner(): ImageVector {
    val glyph = ImageVector.Builder("$name-thin", defaultWidth, defaultHeight, viewportWidth, viewportHeight)
    for (node in root) if (node is VectorPath) glyph.addPath(
        node.pathData, node.pathFillType, node.name, node.fill, node.fillAlpha, node.stroke, node.strokeAlpha, 1.5f, node.strokeLineCap, node.strokeLineJoin, node.strokeLineMiter,
    )
    return glyph.build()
}
