package nl.sbase.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import nl.sbase.core.app.LocalCore

/** A picture of the server, of the phone (`local-file://`) or of the web. */
@Composable
fun SbImage(url: String?, description: String?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    AsyncImage(LocalCore.current.media(url), description, modifier, contentScale = scale)
}

/** A number of which the changed digits roll. */
@Composable
fun RollingNumber(text: String, modifier: Modifier = Modifier, style: TextStyle = Sb.type.number, color: Color = Sb.colors.text) {
    if (Sb.reducedMotion) return Text(text, modifier, color = color, style = style)
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { index, char ->
            androidx.compose.runtime.key(text.length - index) {
                AnimatedContent(
                    char,
                    Modifier.clipToBounds(),
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(tween(260)) { if (up) it else -it } togetherWith slideOutVertically(tween(260)) { if (up) -it else it })
                            .using(SizeTransform(clip = true))
                    },
                    label = "digit",
                ) { Text(it.toString(), color = color, style = style, softWrap = false) }
            }
        }
    }
}

/** A calm line of values without axes. */
@Composable
fun SparkLine(values: List<Float>, modifier: Modifier = Modifier, color: Color = Sb.colors.accent, stroke: Dp = 2.dp, fill: Boolean = true) {
    if (values.size < 2) return
    Canvas(modifier) {
        val low = values.min()
        val span = (values.max() - low).takeIf { it > 0f } ?: 1f
        val inset = stroke.toPx()
        val points = values.mapIndexed { index, value ->
            Offset(size.width * index / (values.size - 1), inset + (size.height - 2 * inset) * (1 - (value - low) / span))
        }
        val line = smoothPath(points)
        if (fill) {
            val area = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent)))
        }
        drawPath(line, color, style = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A curve through the points that never overshoots them. */
fun smoothPath(points: List<Offset>): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x, points[0].y)
    for (index in 1 until points.size) {
        val from = points[index - 1]
        val to = points[index]
        val middle = (from.x + to.x) / 2
        cubicTo(middle, from.y, middle, to.y, to.x, to.y)
    }
}

@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier, color: Color = Sb.colors.accent, stroke: Dp = 4.dp) {
    val shown = androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), label = "ring")
    val track = Sb.colors.line
    Canvas(modifier) {
        val width = stroke.toPx()
        val inset = Offset(width / 2, width / 2)
        val area = androidx.compose.ui.geometry.Size(size.width - width, size.height - width)
        drawArc(track, 0f, 360f, false, inset, area, style = Stroke(width))
        drawArc(color, -90f, 360f * shown.value, false, inset, area, style = Stroke(width, cap = StrokeCap.Round))
    }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color = Sb.colors.accent) {
    val shown = androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), label = "bar")
    val track = Sb.colors.raised
    Canvas(modifier) {
        val y = size.height / 2
        val radius = size.height / 2
        drawLine(track, Offset(radius, y), Offset(size.width - radius, y), size.height, StrokeCap.Round)
        if (shown.value > 0f) {
            drawLine(color, Offset(radius, y), Offset(radius + (size.width - 2 * radius) * shown.value, y), size.height, StrokeCap.Round)
        }
    }
}

/** A short burst of dust when [trigger] changes, for something that was finished. */
@Composable
fun DustBurst(trigger: Int, color: Color, modifier: Modifier = Modifier) {
    if (Sb.reducedMotion) return
    val time = remember { Animatable(1f) }
    val grains = remember(trigger) {
        List(34) { Triple(Random.nextFloat(), Random.nextFloat() * 2 * PI.toFloat(), 0.3f + Random.nextFloat() * 0.7f) }
    }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        time.snapTo(0f)
        time.animateTo(1f, tween(620, easing = LinearEasing))
    }
    Canvas(modifier) {
        val now = time.value
        if (now >= 1f) return@Canvas
        val eased = 1 - (1 - now) * (1 - now)
        for ((x, angle, force) in grains) {
            val reach = 44.dp.toPx() * force * eased
            val at = Offset(size.width * x + cos(angle) * reach, size.height / 2 + sin(angle) * reach + 14.dp.toPx() * now * now)
            drawCircle(color.copy(alpha = (1 - now) * 0.9f), 2.2.dp.toPx() * force, at)
        }
    }
}

private val INLINE = Regex("""\*\*(.+?)\*\*|(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])|`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)|(https?://[^\s<>()]+)""")

/** Light markdown: bold, italic, code, links, headings and lists. */
fun markdown(source: String, link: Color, code: Color): AnnotatedString = buildAnnotatedString {
    fun inline(text: String) {
        var at = 0
        for (match in INLINE.findAll(text)) {
            append(text.substring(at, match.range.first))
            at = match.range.last + 1
            val (bold, italic, mono, label, target, bare) = match.destructured
            val look = androidx.compose.ui.text.TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))
            when {
                bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline(bold) }
                italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
                mono.isNotEmpty() -> withStyle(SpanStyle(fontFamily = Fonts.mono, color = code)) { append(mono) }
                label.isNotEmpty() -> withLink(LinkAnnotation.Url(target, look)) { append(label) }
                else -> withLink(LinkAnnotation.Url(bare, look)) { append(bare) }
            }
        }
        append(text.substring(at))
    }
    source.lines().forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val trimmed = line.trimStart()
        val indent = " ".repeat((line.length - trimmed.length))
        when {
            trimmed.startsWith("#") && trimmed.trimStart('#').startsWith(" ") ->
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline(trimmed.trimStart('#').trim()) }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                append("$indent•  ")
                inline(trimmed.drop(2))
            }
            else -> inline(line)
        }
    }
}

@Composable
fun Markdown(source: String, modifier: Modifier = Modifier, style: TextStyle = Sb.type.text, color: Color = Sb.colors.text) {
    val link = Sb.colors.accent
    val code = Sb.colors.subtle
    Text(remember(source, link) { markdown(source, link, code) }, modifier, color = color, style = style)
}
