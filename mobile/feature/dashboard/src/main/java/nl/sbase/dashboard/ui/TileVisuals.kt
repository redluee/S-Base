package nl.sbase.dashboard.ui

import nl.sbase.core.ui.TwDark
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.Tw
import nl.sbase.dashboard.Poster

/** How far a part of a chart is, [delay] ms after its tile came in. */
private fun TileEntrance?.at(delay: Int, length: Int, easing: Easing) = if (this == null) 1f else arrival.at(this.delay + delay, length, easing)

/** One line in the module colour that is drawn from left to right, with its last point marked. */
@Composable
internal fun TrendLine(points: List<Long>, label: String, color: Color, modifier: Modifier = Modifier) {
    val ground = Sb.colors.surface
    val entrance = LocalTileEntrance.current
    Spacer(modifier.fillMaxSize().semantics { contentDescription = label }.drawWithCache {
        if (points.size < 2) return@drawWithCache onDrawBehind { }
        val low = points.min()
        val range = (points.max() - low).toFloat()
        val width = size.width - 6.dp.toPx()
        val unit = size.height / 100
        val at = points.mapIndexed { index, value ->
            Offset(width * index / (points.size - 1), (if (range == 0f) 50f else 8 + (1 - (value - low) / range) * 76) * unit)
        }
        val line = Path().apply {
            moveTo(at[0].x, at[0].y)
            for (point in at.drop(1)) lineTo(point.x, point.y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(width, size.height)
            lineTo(0f, size.height)
            close()
        }
        val fill = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)))
        val stroke = Stroke(2.dp.toPx(), join = StrokeJoin.Round)
        onDrawBehind {
            val fade = entrance.at(650, 400, Motion.Out)
            drawPath(area, fill, fade)
            clipRect(-stroke.width, -stroke.width, width * entrance.at(200, 800, Motion.Draw), size.height + stroke.width) { drawPath(line, color, style = stroke) }
            val end = Offset(size.width - 5.dp.toPx(), at.last().y)
            drawCircle(ground, 7.dp.toPx(), end, fade)
            drawCircle(color, 5.dp.toPx(), end, fade)
        }
    })
}

/** Bars per period that grow one after another, the current one in full colour. Empty periods keep a stub so the rhythm stays readable. */
@Composable
internal fun Bars(values: List<Double>, label: String, color: Color, modifier: Modifier = Modifier) {
    val entrance = LocalTileEntrance.current
    val stub = Tw.white.copy(alpha = 0.1f)
    Spacer(modifier.fillMaxSize().semantics { contentDescription = label }.drawWithCache {
        val highest = maxOf(1.0, values.maxOrNull() ?: 0.0)
        val gap = 4.dp.toPx()
        val width = (size.width - gap * (values.size - 1)) / values.size
        val round = CornerRadius(minOf(4.dp.toPx(), width / 2))
        val bars = values.mapIndexed { index, value ->
            val left = index * (width + gap)
            val top = size.height - maxOf(4.dp.toPx(), (value / highest * size.height).toFloat())
            Path().apply { addRoundRect(RoundRect(left, top, left + width, size.height, round, round, CornerRadius.Zero, CornerRadius.Zero)) }
        }
        onDrawBehind {
            bars.forEachIndexed { index, bar ->
                val fill = if (values[index] <= 0) stub else if (index == values.lastIndex) color else color.copy(alpha = 0.45f)
                scale(1f, entrance.at(200 + 25 * index, 600, Motion.Expo), Offset(0f, size.height)) { drawPath(bar, fill) }
            }
        }
    })
}

@Composable
internal fun Ring(progress: Float, side: Dp, label: String, color: Color) = Canvas(Modifier.size(side).semantics { contentDescription = label }) {
    val unit = size.width / 44
    val stroke = Stroke(5 * unit, cap = StrokeCap.Round)
    drawCircle(Tw.white.copy(alpha = 0.1f), 18 * unit, style = Stroke(5 * unit))
    if (progress > 0) drawArc(color, -90f, 360 * progress.coerceAtMost(1f), false, Offset(4 * unit, 4 * unit), Size(36 * unit, 36 * unit), style = stroke)
}

@Composable
internal fun Meter(label: String, percent: Int, color: Color) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
            Text("$percent%", style = Sb.type.small.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = Sb.colors.text)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Tw.white.copy(alpha = 0.1f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(percent.coerceIn(0, 100) / 100f).background(if (percent >= 90) Sb.colors.danger else color, CircleShape))
        }
    }
}

/** The posters of the watchlist as a hand of cards; the newest lies on top. Never higher than there is room for. */
@Composable
internal fun PosterFan(posters: List<Poster>, limit: Int, height: Dp, color: Color) {
    val shown = posters.take(limit)
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val high = minOf(height, maxHeight)
        shown.forEachIndexed { index, poster ->
            val step = index - (shown.size - 1) / 2f
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.zIndex((shown.size - index).toFloat()).requiredSize(high / 1.5f, high)
                    .graphicsLayer {
                        translationX = step * 24.dp.toPx()
                        rotationZ = step * 5f
                    }
                    .clip(shape).background(Sb.colors.raised),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Icon(Lucide.Clapperboard, null, Modifier.size(16.dp), tint = color)
                    Text(
                        poster.title, style = Sb.type.tiny.copy(fontSize = 10.sp, lineHeight = 12.5.sp, fontWeight = FontWeight.Normal), color = Sb.colors.muted, maxLines = 3,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
                poster.posterPath?.let { SbImage(TMDB_IMAGES + it, null, Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().border(1.dp, Tw.black.copy(alpha = 0.6f), shape))
            }
        }
    }
}

private const val TMDB_IMAGES = "https://image.tmdb.org/t/p/w342"

/** A sheet of paper that sticks out of the tile; paper is light in both themes. */
@Composable
internal fun PagePeek(color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.requiredSize(96.dp, 144.dp).graphicsLayer { rotationZ = -7f }.clip(RoundedCornerShape(10.dp)).background(TwDark.zinc100)
            .then(if (Sb.colors.isLight) Modifier.border(1.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)) else Modifier).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(20.dp).background(color, CircleShape))
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).background(TwDark.zinc400, CircleShape))
            for (share in listOf(1f, 0.8f, 1f, 0.6f)) PaperLine(share, TwDark.zinc300)
        }
        Column(Modifier.width(20.dp).padding(top = 4.dp), Arrangement.spacedBy(6.dp)) {
            PaperLine(1f, color)
            PaperLine(1f, TwDark.zinc300)
            PaperLine(0.66f, TwDark.zinc300)
        }
    }
}

@Composable
private fun PaperLine(share: Float, color: Color) = Box(Modifier.fillMaxWidth(share).height(4.dp).background(color, CircleShape))

/** A dot that sends out waves as long as something is on. */
@Composable
internal fun StatusDot(online: Boolean, color: Color) = Box(Modifier.size(8.dp)) {
    if (online && !Sb.reducedMotion) {
        val wave = rememberInfiniteTransition(label = "online").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "wave",
        )
        Box(Modifier.fillMaxSize().graphicsLayer {
            val at = PING.transform((wave.value / 0.75f).coerceAtMost(1f))
            scaleX = 1 + at
            scaleY = 1 + at
            alpha = 1 - at
        }.background(color.copy(alpha = 0.6f), CircleShape))
    }
    Box(Modifier.fillMaxSize().background(if (online) color else Tw.white.copy(alpha = 0.25f), CircleShape))
}

private val PING = CubicBezierEasing(0f, 0f, 0.2f, 1f)
