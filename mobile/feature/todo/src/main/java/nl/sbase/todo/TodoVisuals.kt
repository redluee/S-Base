package nl.sbase.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.*
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** The fixed set of `TODO_ICONS`; the last one belongs to the automatic category. */
internal val TodoIcons: Map<String, ImageVector> by lazy {
    linkedMapOf(
        "folder" to Lucide.Folder, "briefcase" to Lucide.Briefcase, "home" to Lucide.House, "heart" to Lucide.Heart,
        "dumbbell" to Lucide.Dumbbell, "book" to Lucide.BookOpen, "quote" to Lucide.Quote, "code" to Lucide.Code,
        "globe" to Lucide.Globe, "cart" to Lucide.ShoppingCart, "gift" to Lucide.Gift, "wallet" to Lucide.Wallet,
        "plane" to Lucide.Plane, "car" to Lucide.Car, "users" to Lucide.Users, "graduation" to Lucide.GraduationCap,
        "music" to Lucide.Music, "palette" to Lucide.Palette, "leaf" to Lucide.Leaf, "wrench" to Lucide.Wrench,
        "sparkles" to Lucide.Sparkles, "utensils" to Lucide.Utensils, "paw" to Lucide.PawPrint, "gamepad" to Lucide.Gamepad2,
        "camera" to Lucide.Camera, "lightbulb" to Lucide.Lightbulb, SYSTEM_ICON to Lucide.Zap,
    )
}

internal const val SYSTEM_ICON = "zap"

fun todoIcon(name: String?): ImageVector = TodoIcons[name] ?: Lucide.Folder

val TodoCategory.displayName get() = if (isSystem) t("todo.manage.system") else name

/** The ring in the colour of the category. [progress] fills it and then draws the check. */
@Composable
fun TaskCheck(color: Color, progress: () -> Float, modifier: Modifier = Modifier, size: Dp = 23.dp) {
    Canvas(modifier.size(size)) {
        val now = progress().coerceIn(0f, 1f)
        val line = 2.dp.toPx()
        val radius = this.size.minDimension / 2
        drawCircle(color.copy(alpha = 0.10f), radius - line / 2)
        drawCircle(color, radius - line / 2, style = Stroke(line))
        if (now <= 0f) return@Canvas
        drawCircle(color, radius * (now / 0.6f).coerceAtMost(1f))
        val drawn = ((now - 0.4f) / 0.6f).coerceIn(0f, 1f)
        if (drawn <= 0f) return@Canvas
        val check = Path().apply {
            moveTo(radius * 0.58f, radius * 1.04f)
            lineTo(radius * 0.90f, radius * 1.34f)
            lineTo(radius * 1.44f, radius * 0.70f)
        }
        val part = Path()
        PathMeasure().apply { setPath(check, false) }.let { it.getSegment(0f, it.length * drawn, part) }
        drawPath(part, Color(0xFF09090B), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun TaskCheck(color: Color, checked: Boolean, modifier: Modifier = Modifier, size: Dp = 23.dp) {
    val progress = animateFloatAsState(if (checked) 1f else 0f, tween(if (Sb.reducedMotion) 0 else 190), label = "check")
    TaskCheck(color, { progress.value }, modifier, size)
}

/** The icon of a category on a tint of its colour. */
@Composable
internal fun CategoryTile(icon: String, color: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).background(color.copy(alpha = 0.16f), RoundedCornerShape(size * 0.28f)), contentAlignment = Alignment.Center) {
        Icon(todoIcon(icon), null, Modifier.size(size * 0.48f), tint = color)
    }
}

@Composable
internal fun TodoChip(
    text: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Sb.colors.accent,
    count: Int? = null,
    label: String? = null,
) {
    val fill by animateColorAsState(if (selected) color.copy(alpha = 0.18f) else Sb.colors.raised, label = "chip")
    val edge by animateColorAsState(if (selected) color.copy(alpha = 0.7f) else Color.Transparent, label = "chipEdge")
    val haptics = rememberHaptics()
    Box(modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .tap(shape = CircleShape) {
                    haptics.tick()
                    onClick()
                }
                .background(fill, CircleShape).border(1.dp, edge, CircleShape)
                .semantics {
                    this.selected = selected
                    if (label != null) contentDescription = label
                }
                .heightIn(min = 38.dp).padding(horizontal = if (text == null) 11.dp else 13.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
            if (text != null) Text(text, style = Sb.type.label, color = if (selected) Sb.colors.text else Sb.colors.muted, maxLines = 1)
            if (count != null && count > 0) Text(count.toString(), style = Sb.type.label, color = Sb.colors.subtle, maxLines = 1)
        }
    }
}

/**
 * Categories in one line. Choosing one folds the others away and slides its projects in: "Werk › Klant A · Intern".
 * Tapping it again brings everything back.
 */
@Composable
internal fun CategoryStrip(
    categories: List<TodoCategory>,
    projects: List<TodoProject>,
    selection: Selection,
    onSelect: (Selection) -> Unit,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp),
    categoryCount: (Long) -> Int? = { null },
    projectCount: (Long) -> Int? = { null },
    leading: (@Composable () -> Unit)? = null,
) {
    if (categories.isEmpty() && leading == null) return
    val scroll = rememberScrollState()
    val open = categories.any { it.id == selection.categoryId }
    val calm = Sb.reducedMotion
    LaunchedEffect(selection.categoryId) { if (open && scroll.value > 0) if (calm) scroll.scrollTo(0) else scroll.animateScrollTo(0) }
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = t("todo.filter.label") }.horizontalScroll(scroll).padding(padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Reveal(!open) { leading() }
        for (category in categories) key(category.id) {
            val chosen = category.id == selection.categoryId
            val own = projectsOf(projects, category.id)
            Reveal(!open || chosen) {
                TodoChip(
                    category.displayName, chosen, { onSelect(selection.toggle(category)) },
                    icon = todoIcon(category.icon), color = todoColor(category.color), count = categoryCount(category.id),
                )
            }
            if (own.isNotEmpty()) Reveal(chosen) {
                Icon(Lucide.ChevronRight, null, Modifier.size(15.dp), tint = Sb.colors.subtle)
            }
            for (project in own) key(project.id) {
                Reveal(chosen) {
                    TodoChip(
                        project.name, project.id == selection.projectId, { onSelect(selection.toggle(project)) },
                        color = todoColor(category.color), count = projectCount(project.id),
                    )
                }
            }
        }
    }
}

@Composable
private fun Reveal(show: Boolean, content: @Composable () -> Unit) {
    val calm = Sb.reducedMotion
    AnimatedVisibility(
        show,
        enter = fadeIn(tween(200)) + if (calm) expandHorizontally(tween(0)) else expandHorizontally(spring(0.85f, Spring.StiffnessMediumLow)),
        exit = fadeOut(tween(120)) + if (calm) shrinkHorizontally(tween(0)) else shrinkHorizontally(spring(0.9f, Spring.StiffnessMedium)),
    ) { Box(Modifier.padding(end = 8.dp), contentAlignment = Alignment.Center) { content() } }
}

internal val DueTone.color: Color
    @Composable get() = when (this) {
        DueTone.Overdue -> Sb.colors.danger
        DueTone.Today -> Sb.colors.accent
        DueTone.Soon -> Sb.colors.text.copy(alpha = 0.8f)
        DueTone.Later -> Sb.colors.muted
    }

/** A dust burst with its place on the screen. */
internal data class Burst(val id: Int, val at: Offset, val width: Float, val height: Float, val color: Color)
