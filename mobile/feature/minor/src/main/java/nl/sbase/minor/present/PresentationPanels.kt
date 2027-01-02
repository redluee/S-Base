package nl.sbase.minor.present

import nl.sbase.minor.ui.tw
import android.service.quicksettings.Tile
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.LayoutGrid
import nl.sbase.core.ui.icons.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.ZoomIn
import com.composables.icons.lucide.ZoomOut
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap
import nl.sbase.minor.ACCEPTANCE
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.Feedback
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryType
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyType
import nl.sbase.minor.ui.CriteriaList
import nl.sbase.minor.ui.Flow
import nl.sbase.minor.ui.Glyph
import nl.sbase.minor.ui.Inner
import nl.sbase.minor.ui.Line
import nl.sbase.minor.ui.LocalInk
import nl.sbase.minor.ui.Panel
import nl.sbase.minor.ui.Push
import nl.sbase.minor.ui.Shut
import nl.sbase.minor.ui.TypeBadge
import nl.sbase.minor.ui.Window
import nl.sbase.minor.ui.criteriaTitle
import nl.sbase.minor.ui.mono
import nl.sbase.minor.ui.readable
import nl.sbase.minor.ui.sprintName
import nl.sbase.minor.ui.type
import nl.sbase.minor.ui.typeColor

/** All slides, to go to one: `presentation-overview.tsx`. */
@Composable
internal fun OverviewWindow(sprint: SprintFull, stories: List<Story>, types: List<StoryType>, current: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val last = stories.size + 1
    fun pick(index: Int) {
        onClose()
        onPick(index)
    }
    val ink = LocalInk.current
    Window(onClose, t("Presentatie Overzicht ({count} dia's)", "count" to last + 1), Lucide.LayoutGrid, width = 896.dp, padding = 24.dp, gap = 12.dp) {
        Line(color = LocalInk.current.edge)
        LazyVerticalGrid(
            GridCells.Adaptive(140.dp), Modifier.heightIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(last + 1) { index ->
                val story = stories.getOrNull(index - 1)
                Tile(index == current, story?.let { ink.typeColor(storyType(it.storyTypeCode, types)) }, { pick(index) }) {
                    if (story == null) {
                        Text("${two(index + 1)}. ${t(if (index == 0) "Intro" else "Afsluiting")}", style = mono(10), color = tw.zinc400)
                        TileTitle(if (index == 0) sprintName(sprint.head) else t("Vragen & Feedback"))
                        Text(if (index == 0) sprint.sprintNumber else t("Q&A"), Modifier.padding(top = 2.dp), style = mono(11), color = tw.zinc400)
                    } else {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("${two(index + 1)}.", style = mono(10), color = tw.zinc400)
                            TypeBadge(storyType(story.storyTypeCode, types), name = true)
                        }
                        TileTitle(story.title)
                        Text(story.storyNumber.orEmpty(), Modifier.padding(top = 2.dp), style = mono(10), color = tw.zinc500, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TileTitle(text: String) = Text(text, Modifier.padding(top = 4.dp), style = type(12, 700), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Tile(isCurrent: Boolean, accent: Color?, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val ink = LocalInk.current
    Column(
        Modifier.fillMaxWidth().tap(shape = Inner, onTap = onClick)
            .background(if (!isCurrent) ink.zinc950 else if (accent == null) ink.brand.copy(alpha = 0.1f) else ink.zinc800, Inner)
            .border(1.dp, if (!isCurrent) ink.edge else accent ?: ink.brand, Inner).heightIn(min = 44.dp).padding(12.dp),
        content = content,
    )
}

/** The criteria of the story on the stage, to tick during the presentation: `presentation-criteria-modal.tsx`. */
@Composable
internal fun CriteriaWindow(story: Story, type: StoryType, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val color = ink.readable(ink.typeColor(type))
    Window(onClose, t("Criteria"), width = 768.dp, padding = 20.dp, gap = 20.dp, fixed = true, head = {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Flow(gap = 8.dp) {
                TypeBadge(type, name = true)
                story.storyNumber?.takeIf { it.isNotEmpty() }?.let { Tinted(it, color) }
                StatusTag(story.status, 8.dp, 2.dp)
            }
            Text(story.title, Modifier.semantics { heading() }, style = type(16, 700, 22, spacing = -0.025f), color = Color.White)
        }
    }, footer = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.CircleCheck, null, Modifier.size(14.dp), tint = ink.emerald400)
            Text(t("Klik op een criterium om deze live af te vinken."), Modifier.weight(1f), style = type(12), color = ink.zinc400)
            Push(t("Sluiten"), onClose, radius = 12.dp, padding = 16.dp)
        }
    }) {
        Line(color = ink.edge)
        story.iWant?.takeIf { it.isNotBlank() }?.let { wish ->
            val role = story.asA?.ifBlank { null }?.let { t("Als {rol} ", "rol" to it) }.orEmpty()
            val goal = story.soThat?.ifBlank { null }?.let { " ${t("zodat {doel}", "doel" to it)}" }.orEmpty()
            Text(
                "$role${t("wil ik")} $wish$goal.", Modifier.fillMaxWidth().background(ink.zinc950.copy(alpha = 0.7f), Inner).border(1.dp, ink.faint, Inner).padding(12.dp),
                style = type(12).copy(fontStyle = FontStyle.Italic), color = ink.zinc300,
            )
        }
        for (part in CRITERION_TYPES) {
            val items = story.criteriaOf(part)
            if (items.isEmpty()) continue
            Panel(shape = Inner, fill = ink.zinc950.copy(alpha = 0.9f), gap = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (part == ACCEPTANCE) Lucide.ListChecks else Lucide.ShieldCheck, null, Modifier.size(18.dp), tint = color)
                    Text(t(criteriaTitle(part)), Modifier.weight(1f), style = type(14, 700), color = Color.White)
                    Text(
                        "${items.count { it.isCompleted }} / ${items.size} ${t("voltooid")}",
                        Modifier.background(ink.typeColor(type).copy(alpha = 0.125f), CircleShape).padding(horizontal = 10.dp, vertical = 2.dp), style = mono(12, 700), color = color,
                    )
                }
                CriteriaList(items, color) { item, done -> minor.submit(MinorChanges.toggleCriterion(item, done)) }
            }
        }
    }
}

/** A picture over the whole stage. The buttons and a tap zoom as on the web, a pinch and a pull do it freely. */
@Composable
internal fun Lightbox(image: SlideLink, onClose: () -> Unit, onOpen: () -> Unit) = Dialog(
    onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    val ink = LocalInk.current
    var wanted by remember { mutableFloatStateOf(1f) }
    var pinching by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val scale by animateFloatAsState(wanted, if (pinching || Sb.reducedMotion) snap() else tween(150, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)), label = "zoom")
    fun zoom(to: Float) {
        pinching = false
        wanted = to.coerceIn(0.75f, 3f)
        if (wanted <= 1f) shift = Offset.Zero
    }
    Box(
        Modifier.fillMaxSize().enter(Entrance(200, Motion.Ease)).background(Color(0xE6000000)).pointerInput(Unit) { detectTapGestures { onClose() } }.pointerInput(Unit) {
            detectTransformGestures { _, pan, by, _ ->
                pinching = true
                wanted = (wanted * by).coerceIn(0.75f, 5f)
                val room = Offset(size.width * (wanted - 1).coerceAtLeast(0f) / 2, size.height * (wanted - 1).coerceAtLeast(0f) / 2)
                shift = Offset((shift.x + pan.x).coerceIn(-room.x, room.x), (shift.y + pan.y).coerceIn(-room.y, room.y))
            }
        }.safeDrawingPadding().padding(16.dp),
        Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SbImage(
                image.url, image.title.ifEmpty { t("Screenshot") },
                Modifier.weight(1f, fill = false).fillMaxWidth().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = shift.x
                    translationY = shift.y
                }.clip(Inner).border(1.dp, ink.edge, Inner).pointerInput(Unit) { detectTapGestures { zoom(if (wanted > 1f) 1f else 1.6f) } },
                ContentScale.Fit,
            )
            if (image.title.isNotEmpty()) Text(
                image.title, Modifier.padding(top = 12.dp).background(ink.zinc900.copy(alpha = 0.8f), Inner).border(1.dp, ink.edge, Inner).padding(horizontal = 16.dp, vertical = 8.dp),
                style = type(12), color = ink.zinc300, textAlign = TextAlign.Center,
            )
        }
        Row(
            Modifier.align(Alignment.TopEnd).background(ink.zinc900.copy(alpha = 0.9f), Inner).border(1.dp, ink.edge, Inner).padding(6.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Glyph(Lucide.ZoomIn, t("Inzoomen"), { zoom(wanted + 0.35f) }, tint = ink.zinc300)
            Glyph(Lucide.ZoomOut, t("Uitzoomen"), { zoom(wanted - 0.35f) }, tint = ink.zinc300)
            Glyph(Lucide.RotateCcw, t("Herstel zoom"), { zoom(1f) }, tint = ink.zinc300)
            Glyph(Lucide.ExternalLink, t("minor.open"), onOpen, tint = ink.zinc300)
            Shut(onClose)
        }
    }
}
