package nl.sbase.todo

import nl.sbase.core.ui.Accents
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Code
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Gamepad2
import nl.sbase.core.ui.icons.Gift
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.GraduationCap
import nl.sbase.core.ui.icons.Heart
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Leaf
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import nl.sbase.core.ui.icons.Palette
import com.composables.icons.lucide.PawPrint
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.Quote
import com.composables.icons.lucide.ShoppingCart
import nl.sbase.core.ui.icons.Sparkles
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.Wallet
import nl.sbase.core.ui.icons.Wrench
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics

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

/** The ring in the colour of the category, `todo/task-check.tsx`. It pops and sends out a wave when [checked] turns on. */
@Composable
fun TaskCheck(color: Color, checked: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val calm = Sb.reducedMotion
    val fill by animateFloatAsState(if (checked) 1f else 0f, tween(150, easing = Motion.Out), label = "checkFill")
    val mark by animateFloatAsState(
        if (checked) 1f else 0f, if (calm) snap() else if (checked) tween(200, 75, Motion.Out) else tween(100, easing = Motion.Out), label = "checkMark",
    )
    val play = remember { Animatable(1f) }
    var armed by remember { mutableStateOf(!checked) }
    LaunchedEffect(checked) {
        if (!checked) armed = true
        else if (armed && !calm) {
            play.snapTo(0f)
            play.animateTo(1f, tween(CHECK_RING, easing = LinearEasing))
        }
    }
    val ink = Accents.inkOn(color)
    Canvas(modifier.size(size)) {
        val now = play.value
        if (now < 1f) {
            val at = Motion.EaseOut.transform(now)
            drawCircle(color.copy(alpha = 0.55f * (1 - at)), this.size.minDimension / 2 * (1 + 0.9f * at))
        }
        val pop = (now * CHECK_RING / CHECK_POP).coerceAtMost(1f)
        val grown = if (pop < 0.6f) 0.82f + 0.26f * Motion.EaseOut.transform(pop / 0.6f) else 1.08f - 0.08f * Motion.EaseOut.transform((pop - 0.6f) / 0.4f)
        scale(if (now < 1f) grown else 1f) {
            val unit = this.size.minDimension / 24
            if (fill > 0f) drawCircle(color.copy(alpha = fill), 10.5f * unit)
            drawCircle(color.copy(alpha = 0.7f + 0.3f * fill), 10.5f * unit, style = Stroke(2 * unit))
            if (mark <= 0f) return@scale
            val check = Path().apply {
                moveTo(7.4f * unit, 12.4f * unit)
                relativeLineTo(3.1f * unit, 3.1f * unit)
                relativeLineTo(6.1f * unit, -6.6f * unit)
            }
            val part = Path()
            PathMeasure().apply { setPath(check, false) }.let { it.getSegment(0f, it.length * mark, part) }
            drawPath(part, ink, style = Stroke(2.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val CHECK_RING = 520
private const val CHECK_POP = 260

/** The icon of a category on a tint of its colour: `CategoryTile` of `motion/category-icon.tsx`. */
@Composable
internal fun CategoryTile(icon: String, color: Color, large: Boolean = false) {
    Box(
        Modifier.size(if (large) 56.dp else 36.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(if (large) 18.dp else 10.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(todoIcon(icon), null, Modifier.size(if (large) 28.dp else 18.dp), tint = color) }
}

/** `motion/chip.tsx`, which may also be only an icon. */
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
    val base = Sb.colors.text
    val quick = tween<Color>(150, easing = Motion.Out)
    val fill by animateColorAsState(base.copy(alpha = if (selected) 0.12f else 0.04f), quick, label = "chip")
    val edge by animateColorAsState(base.copy(alpha = if (selected) 0.15f else 0f), quick, label = "chipEdge")
    val ink by animateColorAsState(if (selected) base else Sb.colors.muted, quick, label = "chipInk")
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(10.dp)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.clickable(source, null, role = Role.Button) {
            haptics.tick()
            onClick()
        }.semantics {
            this.selected = selected
            if (label != null) contentDescription = label
        }.heightIn(min = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.pressable(source).background(fill, shape).border(1.dp, edge, shape).heightIn(min = 32.dp).widthIn(min = 32.dp)
                .padding(horizontal = if (text == null) 0.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = color)
            if (text != null) Text(text, style = Sb.type.label.copy(letterSpacing = 0.em), color = ink, maxLines = 1)
            if (count != null && count > 0) Text(count.toString(), style = Sb.type.tiny.copy(fontFeatureSettings = "tnum"), color = if (Sb.colors.isLight) Sb.colors.muted else ink.copy(alpha = 0.6f), maxLines = 1)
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
        modifier.fillMaxWidth().semantics { contentDescription = t("todo.filter.label") }.horizontalScroll(scroll).padding(padding).padding(vertical = 2.dp),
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
            if (own.isNotEmpty()) Reveal(chosen, PROJECT_DELAY) {
                Icon(Lucide.ChevronRight, null, Modifier.size(14.dp), tint = Sb.colors.muted.copy(alpha = 0.5f))
            }
            own.forEachIndexed { index, project ->
                key(project.id) {
                    Reveal(chosen, PROJECT_DELAY + (index + 1) * PROJECT_STAGGER) {
                        TodoChip(project.name, project.id == selection.projectId, { onSelect(selection.toggle(project)) }, count = projectCount(project.id))
                    }
                }
            }
        }
    }
}

private const val PROJECT_DELAY = 90
private const val PROJECT_STAGGER = 35

@Composable
private fun Reveal(show: Boolean, delay: Int = 0, content: @Composable () -> Unit) {
    if (Sb.reducedMotion) {
        if (show) Box(Modifier.padding(end = 6.dp)) { content() }
        return
    }
    fun <T> coming() = tween<T>(300, delay, Motion.EaseOut)
    fun <T> going() = tween<T>(200, easing = Motion.EaseOut)
    AnimatedVisibility(
        show,
        enter = fadeIn(coming()) + expandHorizontally(coming(), Alignment.Start) + scaleIn(coming(), 0.9f),
        exit = fadeOut(going()) + shrinkHorizontally(going(), Alignment.Start) + scaleOut(tween(300, easing = Motion.EaseOut), 0.9f),
    ) { Box(Modifier.padding(end = 6.dp), contentAlignment = Alignment.Center) { content() } }
}

internal val DueTone.color: Color
    @Composable get() = when (this) {
        DueTone.Overdue -> Tw.red400
        DueTone.Today -> Sb.colors.accent
        DueTone.Soon -> Sb.colors.text.copy(alpha = 0.8f)
        DueTone.Later -> Sb.colors.muted
    }

/** A dust burst with its place on the screen. */
internal data class Burst(val id: Int, val at: Offset, val width: Float, val height: Float, val color: Color)
