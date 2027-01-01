package nl.sbase.minor.present

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.tap
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryType
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyType
import nl.sbase.minor.ui.CountTitle
import nl.sbase.minor.ui.CriterionRow
import nl.sbase.minor.ui.TypeBadge
import nl.sbase.minor.ui.Violet
import nl.sbase.minor.ui.criteriaTitle
import nl.sbase.minor.ui.sprintName

/** All slides, to go to one. */
@Composable
internal fun OverviewSheet(sprint: SprintFull, stories: List<Story>, types: List<StoryType>, current: Int, onClose: () -> Unit, onPick: (Int) -> Unit) =
    SbSheet(onClose, title = t("minor.slides", "count" to stories.size + 2), scrolls = false) { close ->
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(listOf<Story?>(null) + stories + null) { index, story ->
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 104.dp).clip(shape).background(Sb.colors.raised)
                        .border(1.5.dp, if (index == current) Violet else Color.Transparent, shape)
                        .tap(shape = shape) { onPick(index); close() }.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${index + 1}", style = Sb.type.label, color = Sb.colors.muted)
                        if (story != null) TypeBadge(storyType(story.storyTypeCode, types))
                    }
                    Text(
                        story?.title ?: if (index == 0) sprintName(sprint.head) else t("Vragen & Feedback"), style = Sb.type.label, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

/** The criteria of the story on the stage, to tick during the presentation. */
@Composable
internal fun CriteriaSheet(story: Story, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    SbSheet(onClose, title = story.storyNumber ?: t("Criteria")) {
        Text(t("Klik op een criterium om deze live af te vinken."), style = Sb.type.small, color = Sb.colors.muted)
        for (type in CRITERION_TYPES) {
            val items = story.criteriaOf(type)
            if (items.isNotEmpty()) Column {
                CountTitle(t(criteriaTitle(type)), items.count { it.isCompleted }, items.size)
                items.forEachIndexed { index, item -> CriterionRow(item, index + 1, { minor.submit(MinorChanges.toggleCriterion(item, it)) }) }
            }
        }
    }
}

/** A picture over the whole stage: pinch or double tap to zoom, pull to move. */
@Composable
internal fun Lightbox(image: SlideLink, onClose: () -> Unit, onOpen: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().background(Color(0xF2000000)).pointerInput(Unit) {
            detectTapGestures(onDoubleTap = {
                scale = if (scale > 1f) 1f else 2.5f
                shift = Offset.Zero
            }) { onClose() }
        }.pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                val room = Offset(size.width * (scale - 1) / 2, size.height * (scale - 1) / 2)
                shift = Offset((shift.x + pan.x).coerceIn(-room.x, room.x), (shift.y + pan.y).coerceIn(-room.y, room.y))
            }
        },
    ) {
        SbImage(
            image.url, image.title,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = shift.x
                translationY = shift.y
            },
            ContentScale.Fit,
        )
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(4.dp), horizontalArrangement = Arrangement.End) {
            SbIconButton(Lucide.ExternalLink, t("minor.open"), onOpen)
            SbIconButton(Lucide.X, t("app.close"), onClose)
        }
        if (image.title.isNotEmpty() && scale == 1f) Text(
            image.title, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(20.dp), style = Sb.type.text,
        )
    }
}
