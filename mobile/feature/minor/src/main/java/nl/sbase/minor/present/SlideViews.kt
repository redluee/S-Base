package nl.sbase.minor.present

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.tap
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.storyType
import nl.sbase.minor.ui.Outcomes
import nl.sbase.minor.ui.TypeBadge
import nl.sbase.minor.ui.evidenceIcon
import nl.sbase.minor.ui.period
import nl.sbase.minor.ui.sprintName
import nl.sbase.minor.ui.statusColor
import nl.sbase.minor.ui.typeColor

private val CardShape = RoundedCornerShape(18.dp)
private val Glass = Color(0x14FFFFFF)

/** Content in the middle of the stage, that scrolls when it does not fit. */
@Composable
private fun Stage(content: @Composable (wide: Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth > 560.dp && maxWidth > maxHeight
    val height = maxHeight
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height)
            .padding(horizontal = if (wide) 48.dp else 24.dp, vertical = if (wide) 44.dp else 88.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) { Box(Modifier.widthIn(max = 1040.dp).fillMaxWidth()) { content(wide) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IntroSlide(sprint: SprintFull, stories: List<Story>, types: List<StoryType>, accent: Color, onStart: () -> Unit) = Stage { wide ->
    val done = stories.count { it.status == StoryStatus.Done }
    Column(verticalArrangement = Arrangement.spacedBy(if (wide) 14.dp else 22.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sprintName(sprint.head), style = Sb.type.display.copy(fontSize = if (wide) 40.sp else 42.sp, lineHeight = if (wide) 44.sp else 46.sp))
            Text("${period(sprint)}  ·  Show & Grow ${Dates.day(sprint.showAndGrowDate)?.let(Dates::weekday) ?: sprint.showAndGrowDate}", style = Sb.type.text, color = Sb.colors.muted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$done", style = Sb.type.figure, color = accent)
                Text(" / ${stories.size} ${t("Opgeleverde Stories").lowercase()}", Modifier.padding(bottom = 4.dp), style = Sb.type.text, color = Sb.colors.muted)
            }
            ProgressBar(if (stories.isEmpty()) 0f else done.toFloat() / stories.size, Modifier.fillMaxWidth().height(6.dp), accent)
        }
        if (stories.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((code, list) in stories.groupBy { it.storyTypeCode }) Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(storyType(code, types), name = true)
                Text(" ×${list.size}", style = Sb.type.label)
            }
        }
        Outcomes(stories.flatMap { it.learningOutcomes }.distinct(), names = true)
        Row(
            Modifier.clip(CircleShape).background(accent).tap(shape = CircleShape, onTap = onStart).heightIn(min = 52.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(t("Start Presentatie"), style = Sb.type.title, color = Color.Black)
            Icon(Lucide.ArrowRight, null, Modifier.size(18.dp), tint = Color.Black)
        }
    }
}

@Composable
internal fun OutroSlide(accent: Color) = Stage {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Icon(Lucide.MessageSquare, null, Modifier.size(56.dp), tint = accent)
        Text(t("Vragen & Feedback"), style = Sb.type.display.copy(fontSize = 40.sp, lineHeight = 46.sp), textAlign = TextAlign.Center)
    }
}

@Composable
internal fun StorySlide(story: Story, types: List<StoryType>, onImage: (SlideLink) -> Unit, onOpen: (SlideLink) -> Unit, onCriteria: () -> Unit) {
    val type = storyType(story.storyTypeCode, types)
    val color = typeColor(type)
    val slide = remember(story) { slideOf(story) }
    Stage { wide ->
        Column(verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 24.dp)) {
            SlideHead(story, type, wide, onCriteria)
            val points = @Composable { modifier: Modifier -> Points(if (slide.layout == "media") slide.bullets.take(4) else slide.bullets, slide.steps, color, modifier) }
            val media = @Composable { modifier: Modifier ->
                Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (slide.layout) {
                        "demo" -> Demo(slide.websites.firstOrNull(), color, onOpen)
                        "media" -> Gallery(slide.images, onImage)
                        "split" -> slide.images.firstOrNull()?.let { Picture(it, Modifier.fillMaxWidth(), onImage) }
                        else -> Text(t("Kwaliteit & Bewijslast"), style = Sb.type.label, color = Sb.colors.muted)
                    }
                    for (site in if (slide.layout == "demo") slide.websites.drop(1) else slide.websites) LinkCard(site, Lucide.Globe, color, onOpen)
                    for (document in slide.documents) LinkCard(document, Lucide.FileText, color, onOpen)
                    if (slide.layout == "bullets") {
                        val shown = (slide.websites + slide.documents).map { it.url }
                        for (item in story.evidence) if (item.url !in shown) LinkCard(SlideLink(item.title, item.url), evidenceIcon(item.type), color, onOpen)
                        if (story.evidence.isEmpty() && slide.documents.isEmpty() && slide.websites.isEmpty()) {
                            Text(t("Geen externe links of bewijsstukken gekoppeld."), style = Sb.type.small, color = Sb.colors.muted)
                        }
                    }
                }
            }
            val empty = slide.images.isEmpty() && slide.websites.isEmpty() && slide.documents.isEmpty() && slide.layout != "bullets" && slide.layout != "demo"
            when {
                empty -> points(Modifier.fillMaxWidth())
                wide -> Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    points(Modifier.weight(if (slide.layout == "media") 0.7f else 1f))
                    media(Modifier.weight(1f))
                }
                else -> {
                    points(Modifier.fillMaxWidth())
                    media(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlideHead(story: Story, type: StoryType, wide: Boolean, onCriteria: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        TypeBadge(type, name = true)
        story.storyNumber?.let { Text(it, style = Sb.type.label, color = typeColor(type)) }
        Text(t(story.status.text), style = Sb.type.label, color = statusColor(story.status))
        Outcomes(story.learningOutcomes)
        if (story.criteria.isNotEmpty()) Row(
            Modifier.clip(CircleShape).background(Glass).tap(label = t("Acceptatie- en kwaliteitscriteria inzien"), shape = CircleShape, onTap = onCriteria)
                .heightIn(min = 36.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Lucide.ListChecks, null, Modifier.size(15.dp), tint = Sb.colors.muted)
            Text("${story.criteria.count { it.isCompleted }}/${story.criteria.size}", style = Sb.type.label)
        }
    }
    Text(story.title, style = Sb.type.display.copy(fontSize = if (wide) 36.sp else 32.sp, lineHeight = if (wide) 41.sp else 37.sp))
}

@Composable
private fun Points(items: List<String>, steps: Boolean, color: Color, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    if (items.isEmpty()) Text(t("Geen punten opgegeven."), style = Sb.type.text, color = Sb.colors.muted)
    items.forEachIndexed { index, item ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (steps) Box(Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("${index + 1}", style = Sb.type.label, color = color)
            } else Icon(Lucide.CircleCheck, null, Modifier.padding(top = 2.dp).size(22.dp), tint = color)
            Text(item, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 19.sp, lineHeight = 27.sp))
        }
    }
}

@Composable
private fun Demo(site: SlideLink?, color: Color, onOpen: (SlideLink) -> Unit) = Column(
    Modifier.fillMaxWidth().clip(CardShape).background(Glass).border(BorderStroke(1.dp, color.copy(alpha = 0.3f)), CardShape).padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(Lucide.Globe, null, Modifier.size(36.dp), tint = color)
    Text(site?.title ?: t("Bekijk live applicatie"), style = Sb.type.heading, textAlign = TextAlign.Center)
    if (site == null) return@Column
    Text(shortUrl(site.url), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(
        Modifier.padding(top = 6.dp).clip(CircleShape).background(color).tap(shape = CircleShape) { onOpen(site) }.heightIn(min = 48.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(t("Website openen"), style = Sb.type.title, color = Color.Black)
        Icon(Lucide.ExternalLink, null, Modifier.size(16.dp), tint = Color.Black)
    }
}

private fun shortUrl(url: String) = url.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").trimEnd('/')

@Composable
private fun LinkCard(link: SlideLink, icon: ImageVector, color: Color, onOpen: (SlideLink) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(CardShape).background(Glass).border(BorderStroke(1.dp, color.copy(alpha = 0.25f)), CardShape)
        .tap(shape = CardShape) { onOpen(link) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Icon(icon, null, Modifier.size(22.dp), tint = color)
    Column(Modifier.weight(1f)) {
        Text(link.title, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (link.url.startsWith("http")) Text(shortUrl(link.url), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Icon(Lucide.ExternalLink, null, Modifier.size(16.dp), tint = Sb.colors.muted)
}

@Composable
private fun Picture(image: SlideLink, modifier: Modifier, onImage: (SlideLink) -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SbImage(
        image.url, image.title.ifEmpty { t("Afbeelding vergroten") },
        Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 340.dp).clip(CardShape).background(Glass).tap(label = t("Afbeelding vergroten"), shape = CardShape) { onImage(image) },
        ContentScale.Fit,
    )
    if (image.title.isNotEmpty()) Text(image.title, style = Sb.type.small, color = Sb.colors.muted)
}

@Composable
private fun Gallery(images: List<SlideLink>, onImage: (SlideLink) -> Unit) {
    for (pair in images.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (image in pair) Picture(image, Modifier.weight(1f), onImage)
    }
}
