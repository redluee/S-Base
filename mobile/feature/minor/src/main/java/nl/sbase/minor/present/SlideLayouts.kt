package nl.sbase.minor.present

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SquareArrowOutUpRight
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.minor.Story
import nl.sbase.minor.ui.Control
import nl.sbase.minor.ui.Inner
import nl.sbase.minor.ui.Line
import nl.sbase.minor.ui.LocalInk
import nl.sbase.minor.ui.Outer
import nl.sbase.minor.ui.Panel
import nl.sbase.minor.ui.mono
import nl.sbase.minor.ui.type

/** The four ways to lay out a slide: `slide-story-layouts.tsx`. */
@Composable
internal fun SlideContent(
    story: Story, slide: Slide, color: Color, wide: Boolean, onImage: (SlideLink) -> Unit, onOpen: (SlideLink) -> Unit, onCriteria: () -> Unit,
) {
    val links = @Composable { sites: List<SlideLink>, large: Boolean ->
        for (site in sites) WebsiteCard(site, color, large, onOpen)
        for (file in slide.documents) DocumentCard(file, color, large, onOpen)
    }
    when (slide.layout) {
        "split" -> Halves(wide, 1f, {
            Panel(padding = PaddingValues(20.dp), gap = 16.dp) {
                Points(slide.bullets, slide.steps, color, true)
                if (slide.images.isNotEmpty()) links(slide.websites, false)
            }
        }, if (slide.images.isEmpty() && slide.websites.isEmpty() && slide.documents.isEmpty()) null else { ->
            val first = slide.images.firstOrNull()
            if (first != null) Picture(first, Outer, 340.dp, onImage) else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { links(slide.websites, true) }
        })
        "demo" -> Halves(wide, 1.4f, {
            Panel(padding = PaddingValues(20.dp), gap = 16.dp) {
                Points(slide.bullets, slide.steps, color, true)
                links(if (slide.websites.size > 1) slide.websites else emptyList(), false)
            }
        }) { Demo(slide.websites.firstOrNull(), color, onOpen) }
        "media" -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (slide.bullets.isNotEmpty()) Panel(shape = Inner, fill = Tw.zinc900.copy(alpha = 0.7f)) { Points(slide.bullets.take(4), slide.steps, color, false) }
            for (pair in slide.images.chunked(if (wide) 2 else 1)) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (image in pair) Box(Modifier.weight(1f)) { Picture(image, Inner, 192.dp, onImage) }
            }
            if (slide.websites.isNotEmpty() || slide.documents.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { links(slide.websites, false) }
        }
        else -> Halves(wide, 1f, {
            Panel(padding = PaddingValues(24.dp), gap = 20.dp) {
                Points(slide.bullets, slide.steps, color, true)
                if (slide.websites.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for (site in slide.websites) WebsiteCard(site, color, false, onOpen) }
            }
        }) { Proof(story, slide, color, onOpen, onCriteria) }
    }
}

@Composable
private fun Halves(wide: Boolean, ratio: Float, left: @Composable () -> Unit, right: (@Composable () -> Unit)?) =
    if (wide && right != null) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.weight(1f)) { left() }
        Box(Modifier.weight(ratio)) { right() }
    } else Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        left()
        right?.invoke()
    }

@Composable
private fun Points(items: List<String>, steps: Boolean, color: Color, large: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(if (large) 16.dp else 12.dp)) {
    if (items.isEmpty()) Text(t("Geen punten opgegeven."), style = type(14).copy(fontStyle = FontStyle.Italic), color = Tw.zinc500)
    items.forEachIndexed { index, item ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (steps) Box(
                Modifier.padding(top = 2.dp).size(if (large) 28.dp else 24.dp).background(color.copy(alpha = 0.125f), Control).border(1.dp, color.copy(alpha = 0.25f), Control),
                Alignment.Center,
            ) { Text("${index + 1}", style = mono(if (large) 14 else 12, 700), color = color) }
            else Icon(Lucide.CircleCheck, null, Modifier.padding(top = 2.dp).size(if (large) 24.dp else 20.dp), tint = color)
            Text(item, Modifier.weight(1f), style = if (large) type(16, 500, 26) else type(14, 500, 22.75), color = Color(0xFFF4F4F5))
        }
    }
}

private fun shortUrl(url: String) = url.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").removeSuffix("/")

@Composable
private fun WebsiteCard(site: SlideLink, color: Color, large: Boolean, onOpen: (SlideLink) -> Unit) = Row(
    Modifier.fillMaxWidth().tap(shape = Outer) { onOpen(site) }.background(Tw.zinc900.copy(alpha = 0.85f), Outer).border(1.dp, color.copy(alpha = 0.25f), Outer)
        .padding(if (large) 16.dp else 12.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Box(
        Modifier.size(if (large) 44.dp else 36.dp).background(color.copy(alpha = 0.094f), Inner).border(1.dp, color.copy(alpha = 0.21f), Inner), Alignment.Center,
    ) { Icon(Lucide.Globe, null, Modifier.size(if (large) 20.dp else 16.dp), tint = color) }
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(site.title, style = type(if (large) 14 else 12, 700), color = Color.White)
        Text(shortUrl(site.url), style = mono(11), color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Icon(Lucide.SquareArrowOutUpRight, null, Modifier.padding(start = 8.dp).size(if (large) 18.dp else 16.dp), tint = Tw.zinc400)
}

@Composable
private fun DocumentCard(file: SlideLink, color: Color, large: Boolean, onOpen: (SlideLink) -> Unit) = Row(
    Modifier.fillMaxWidth().tap(shape = Inner) { onOpen(file) }.background(Tw.zinc900.copy(alpha = 0.9f), Inner).border(1.dp, color.copy(alpha = 0.21f), Inner)
        .padding(if (large) 16.dp else 14.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(file.title, Modifier.weight(1f), style = type(if (large) 14 else 12, 600), color = Color.White)
    Icon(Lucide.SquareArrowOutUpRight, null, Modifier.size(if (large) 18.dp else 16.dp), tint = Tw.zinc400)
}

@Composable
private fun Picture(image: SlideLink, shape: RoundedCornerShape, height: Dp, onImage: (SlideLink) -> Unit) = Column(
    Modifier.fillMaxWidth().tap(label = t("Afbeelding vergroten"), shape = shape) { onImage(image) }.clip(shape).background(Tw.zinc950).border(1.dp, Color(0x1AFFFFFF), shape),
) {
    SbImage(
        image.url, image.title.ifEmpty { t("Afbeelding vergroten") }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = height).padding(8.dp), ContentScale.Fit,
    )
    if (image.title.isNotEmpty()) {
        Line(color = Color(0x1AFFFFFF))
        Text(
            image.title, Modifier.fillMaxWidth().background(Tw.zinc900.copy(alpha = 0.9f)).padding(10.dp), style = type(12), color = Tw.zinc300, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Demo(site: SlideLink?, color: Color, onOpen: (SlideLink) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().background(Tw.zinc900.copy(alpha = 0.9f), shape).border(1.dp, if (site != null) color.copy(alpha = 0.3f) else Color(0x1AFFFFFF), shape)
            .padding(32.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).background(color.copy(alpha = 0.125f), Outer), Alignment.Center) { Icon(Lucide.Globe, null, Modifier.size(32.dp), tint = color) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(site?.title ?: t("Bekijk live applicatie"), style = type(20, 700), color = Color.White, textAlign = TextAlign.Center)
            if (site != null) Text(site.url, style = mono(12), color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (site != null) Row(
            Modifier.tap(shape = Inner) { onOpen(site) }.background(color, Inner).heightIn(min = 44.dp).padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            Text(t("Website openen"), style = type(14, 700), color = Tw.zinc950)
            Icon(Lucide.ExternalLink, null, Modifier.size(16.dp), tint = Tw.zinc950)
        }
    }
}

/** What shows that the story is done: documents and the evidence that is not on the slide yet. */
@Composable
private fun Proof(story: Story, slide: Slide, color: Color, onOpen: (SlideLink) -> Unit, onCriteria: () -> Unit) {
    val ink = LocalInk.current
    Panel(padding = PaddingValues(24.dp), gap = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Layers, null, Modifier.size(18.dp), tint = color)
                Text(t("Kwaliteit & Bewijslast").uppercase(), Modifier.weight(1f), style = type(14, 700, spacing = 0.05f), color = ink.zinc200)
                Row(
                    Modifier.tap(shape = Control, onTap = onCriteria).background(ink.zinc950, Control).border(1.dp, ink.edge, Control).heightIn(min = 44.dp).padding(horizontal = 10.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    Icon(Lucide.ListChecks, null, Modifier.size(14.dp), tint = ink.brand)
                    Text(t("Alle criteria"), style = type(12, 600), color = ink.brand)
                }
            }
            Line()
        }
        if (slide.documents.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (file in slide.documents) DocumentCard(file, color, false, onOpen) }
        val shown = (slide.websites + slide.documents).map { it.url }
        val rest = story.evidence.filter { it.url !in shown }
        if (rest.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (item in rest) Row(
                Modifier.fillMaxWidth().tap(shape = Inner) { onOpen(SlideLink(item.title, item.url)) }.background(ink.zinc950.copy(alpha = 0.8f), Inner)
                    .border(1.dp, ink.faint, Inner).heightIn(min = 44.dp).padding(12.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icon(if (item.type == "github") Lucide.GitBranch else if (item.type == "document") Lucide.FileText else Lucide.Globe, null, Modifier.size(16.dp), tint = ink.zinc400)
                Text(item.title, Modifier.weight(1f), style = type(12, 500), color = ink.zinc300)
                Icon(Lucide.ExternalLink, null, Modifier.size(14.dp), tint = ink.zinc500)
            }
        }
        if (story.evidence.isEmpty() && slide.documents.isEmpty()) Text(
            t("Geen externe links of bewijsstukken gekoppeld."), style = type(12).copy(fontStyle = FontStyle.Italic), color = ink.zinc500,
        )
    }
}
