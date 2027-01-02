package nl.sbase.minor.present

import nl.sbase.minor.ui.tw
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Clock
import nl.sbase.core.ui.icons.ListChecks
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.MessageSquare
import nl.sbase.core.text.t
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.tap
import nl.sbase.minor.Feedback
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.storyType
import nl.sbase.minor.ui.Bar
import nl.sbase.minor.ui.Control
import nl.sbase.minor.ui.Flow
import nl.sbase.minor.ui.Inner
import nl.sbase.minor.ui.Line
import nl.sbase.minor.ui.LocalInk
import nl.sbase.minor.ui.Panel
import nl.sbase.minor.ui.Small
import nl.sbase.minor.ui.Tag
import nl.sbase.minor.ui.TypeBadge
import nl.sbase.minor.ui.mono
import nl.sbase.minor.ui.readable
import nl.sbase.minor.ui.sprintName
import nl.sbase.minor.ui.statusColor
import nl.sbase.minor.ui.type
import nl.sbase.minor.ui.typeColor

/** Content in the middle of the stage, that scrolls when it does not fit. */
@Composable
private fun Stage(maxWidth: Dp, content: @Composable (wide: Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = this.maxWidth > 560.dp && this.maxWidth > maxHeight
    val height = maxHeight
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height)
            .padding(horizontal = 32.dp, vertical = if (wide) 64.dp else 88.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) { Box(Modifier.widthIn(max = maxWidth).fillMaxWidth()) { content(wide) } }
}

@Composable
private fun Title(text: String, size: Int, line: Number, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Text(
    text, modifier.semantics { heading() }, style = type(size, 400, line, Fonts.display, -0.025f), color = Color.White, textAlign = align,
)

@Composable
internal fun IntroSlide(sprint: SprintFull, stories: List<Story>, types: List<StoryType>, onStart: () -> Unit) = Stage(896.dp) { wide ->
    val ink = LocalInk.current
    val done = stories.count { it.status == StoryStatus.Done }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(sprintName(sprint.head), if (wide) 48 else 36, if (wide) 60 else 45, align = TextAlign.Center)
        Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Calendar, null, Modifier.size(14.dp), tint = ink.zinc500)
                Text("${sprint.startDate} t/m ${sprint.endDate}", style = mono(12), color = ink.zinc400)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Clock, null, Modifier.size(14.dp), tint = ink.brand)
                Text(buildAnnotatedString {
                    append("${t("Show & Grow")}: ")
                    withStyle(SpanStyle(color = ink.zinc200, fontWeight = FontWeight.Bold)) { append(sprint.showAndGrowDate) }
                }, style = mono(12), color = ink.zinc400)
            }
        }
        val cards = listOf<@Composable (Modifier) -> Unit>({ modifier ->
            Fact(t("Opgeleverde Stories"), modifier, 4.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$done", Modifier.alignByBaseline(), style = type(30, 700, family = Fonts.display), color = Color.White)
                    Text("/ ${stories.size} ${t("in sprint")}", Modifier.alignByBaseline(), style = type(14), color = ink.zinc400)
                }
                Bar(if (stories.isEmpty()) 0f else done.toFloat() / stories.size, Modifier.fillMaxWidth().padding(top = 12.dp), ink.brand, ink.zinc800, 6.dp)
            }
        }, { modifier ->
            Fact(t("Story Typen"), modifier) {
                Flow(gap = 8.dp) {
                    for ((code, list) in stories.groupBy { it.storyTypeCode }) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TypeBadge(storyType(code, types), name = true)
                        Text("×${list.size}", style = mono(12, 600), color = ink.zinc400)
                    }
                }
            }
        }, { modifier ->
            Fact(t("Leeruitkomsten"), modifier) {
                val outcomes = stories.flatMap { it.learningOutcomes }.distinct().sorted()
                if (outcomes.isEmpty()) Text("-", style = type(12), color = ink.zinc500)
                Flow { for (number in outcomes) Tag("LU $number", color = ink.brand, fill = ink.zinc800, edge = ink.edge, size = 11) }
            }
        })
        if (wide) Row(Modifier.padding(top = 40.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(16.dp)) { for (card in cards) card(Modifier.weight(1f).fillMaxHeight()) }
        else Column(Modifier.padding(top = 40.dp), Arrangement.spacedBy(16.dp)) { for (card in cards) card(Modifier) }
        Row(
            Modifier.padding(top = 40.dp).tap(shape = Inner, onTap = onStart).background(ink.brand, Inner).heightIn(min = 44.dp).padding(horizontal = 24.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text(t("Start Presentatie"), style = type(14, 700), color = ink.zinc950)
            Icon(Lucide.ArrowRight, null, Modifier.size(16.dp), tint = ink.zinc950)
        }
    }
}

@Composable
private fun Fact(title: String, modifier: Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) = Panel(modifier, PaddingValues(20.dp)) {
    Text(title.uppercase(), Modifier.padding(bottom = gap), style = type(12, 600, spacing = 0.05f), color = LocalInk.current.zinc400)
    content()
}

@Composable
internal fun OutroSlide() = Stage(896.dp) { wide ->
    val brand = LocalInk.current.brand
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).drawBehind {
                val reach = size.minDimension
                drawCircle(Brush.radialGradient(listOf(brand.copy(alpha = 0.2f), Color.Transparent), radius = reach), reach)
            }.background(brand.copy(alpha = 0.1f), RoundedCornerShape(24.dp)).border(1.dp, brand.copy(alpha = 0.3f), RoundedCornerShape(24.dp)),
            Alignment.Center,
        ) { Icon(Lucide.MessageSquare, null, Modifier.size(32.dp), tint = brand) }
        Title(t("Vragen & Feedback"), if (wide) 48 else 36, if (wide) 60 else 45, align = TextAlign.Center)
    }
}

@Composable
internal fun StorySlide(story: Story, types: List<StoryType>, onImage: (SlideLink) -> Unit, onOpen: (SlideLink) -> Unit, onCriteria: () -> Unit) {
    val type = storyType(story.storyTypeCode, types)
    val slide = remember(story) { slideOf(story) }
    Stage(1152.dp) { wide ->
        Column {
            SlideHead(story, type, onCriteria)
            Title(story.title, if (wide) 36 else 24, if (wide) 49.5 else 33, Modifier.padding(bottom = 24.dp))
            SlideContent(story, slide, LocalInk.current.typeColor(type), wide, onImage, onOpen, onCriteria)
        }
    }
}

/** A number in the colour of its type. */
@Composable
internal fun Tinted(text: String, color: Color, horizontal: Dp = 8.dp, vertical: Dp = 2.dp) =
    Tag(text, color = color, fill = color.copy(alpha = 0.094f), edge = color.copy(alpha = 0.25f), size = 12, shape = Control, horizontal = horizontal, vertical = vertical)

@Composable
internal fun StatusTag(status: StoryStatus, horizontal: Dp = 10.dp, vertical: Dp = 4.dp) {
    val fill = when (status) {
        StoryStatus.Done -> tw.emerald500.copy(alpha = 0.15f)
        StoryStatus.InProgress -> tw.amber500.copy(alpha = 0.15f)
        StoryStatus.Todo -> tw.zinc800
    }
    Text(t(status.text).uppercase(), Modifier.background(fill, Control).padding(horizontal = horizontal, vertical = vertical), style = type(10, 600), color = statusColor(status))
}

@Composable
private fun SlideHead(story: Story, type: StoryType, onCriteria: () -> Unit) {
    val ink = LocalInk.current
    Column(Modifier.padding(bottom = 24.dp)) {
        Flow(Modifier.padding(bottom = 16.dp), 10.dp) {
            TypeBadge(type, name = true, large = true)
            story.storyNumber?.takeIf { it.isNotEmpty() }?.let { Tinted(it, ink.readable(ink.typeColor(type)), 10.dp, 4.dp) }
            StatusTag(story.status)
            Row(
                Modifier.tap(label = t("Acceptatie- en kwaliteitscriteria inzien"), shape = Control, onTap = onCriteria).background(ink.zinc900, Control)
                    .border(1.dp, ink.edge, Control).heightIn(min = 44.dp).padding(horizontal = 12.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.ListChecks, null, Modifier.size(16.dp), tint = ink.brand)
                Text(t("Criteria"), style = type(12, 600), color = ink.zinc200)
                if (story.criteria.isNotEmpty()) Text(
                    "${story.criteria.count { it.isCompleted }}/${story.criteria.size}", Modifier.background(ink.edge, Small).padding(horizontal = 6.dp), style = mono(10),
                    color = ink.zinc300,
                )
            }
            for (number in story.learningOutcomes) Tag("LU $number", fill = ink.zinc900, edge = ink.edge, size = 11, shape = Control, horizontal = 10.dp, vertical = 4.dp)
        }
        Line(color = ink.edge)
    }
}
