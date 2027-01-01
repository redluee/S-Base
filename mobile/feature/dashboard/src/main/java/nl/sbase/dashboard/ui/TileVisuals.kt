package nl.sbase.dashboard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.dashboard.Poster

/** One line in the module colour with its last point marked; the text of the tile gives the numbers. */
@Composable
internal fun TrendLine(points: List<Long>, label: String, color: Color, modifier: Modifier = Modifier) {
    val ring = Sb.colors.surface
    Canvas(modifier.fillMaxSize().semantics { contentDescription = label }) {
        if (points.size < 2) return@Canvas
        val low = points.min()
        val range = (points.max() - low).toFloat()
        val dot = 4.5.dp.toPx()
        val width = size.width - dot - 2.dp.toPx()
        val (upper, lower) = dot + 2.dp.toPx() to size.height * 0.84f
        val at = points.mapIndexed { index, value ->
            Offset(width * index / (points.size - 1), if (range == 0f) size.height / 2 else upper + (1 - (value - low) / range) * (lower - upper))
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
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(ring, dot + 2.dp.toPx(), at.last())
        drawCircle(color, dot, at.last())
    }
}

/** Bars per period, the current one in full colour. Empty periods keep a stub so the rhythm stays readable. */
@Composable
internal fun Bars(values: List<Double>, label: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize().semantics { contentDescription = label }) {
        if (values.isEmpty()) return@Canvas
        val highest = maxOf(1.0, values.max())
        val gap = 4.dp.toPx()
        val width = (size.width - gap * (values.size - 1)) / values.size
        val round = minOf(4.dp.toPx(), width / 2)
        values.forEachIndexed { index, value ->
            val height = maxOf(4.dp.toPx(), (value / highest * size.height).toFloat())
            val fill = if (value <= 0) Color.White.copy(alpha = 0.1f) else if (index == values.lastIndex) color else color.copy(alpha = 0.45f)
            drawRoundRect(fill, Offset(index * (width + gap), size.height - height), Size(width, height), CornerRadius(round))
        }
    }
}

@Composable
internal fun Meter(label: String, percent: Int, color: Color) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
            Text("$percent%", style = Sb.type.label)
        }
        ProgressBar(percent / 100f, Modifier.fillMaxWidth().height(6.dp), if (percent >= 90) Sb.colors.danger else color)
    }
}

/** The posters of the watchlist as a hand of cards; the newest lies on top. */
@Composable
internal fun PosterFan(posters: List<Poster>, limit: Int, color: Color, modifier: Modifier = Modifier) {
    val shown = posters.take(limit)
    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        // The whole fan fits: as high as there is room for, but never wider than the tile.
        val height = minOf(maxHeight * 0.92f, maxWidth * 0.8f / (1f + (shown.size - 1) * 0.42f) * 1.5f)
        shown.forEachIndexed { index, poster ->
            val offset = index - (shown.size - 1) / 2f
            Box(
                Modifier.zIndex((shown.size - index).toFloat()).size(height / 1.5f, height)
                    .graphicsLayer {
                        rotationZ = offset * 5f
                        translationX = offset * size.width * 0.42f
                        translationY = offset * offset * 1.5.dp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(8.dp)).background(Color.Black).padding(1.dp)
                    .clip(RoundedCornerShape(7.dp)).background(Sb.colors.raised),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Icon(Lucide.Clapperboard, null, Modifier.size(15.dp), tint = color)
                    Text(poster.title, style = Sb.type.tiny, color = Sb.colors.muted, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                poster.posterPath?.let { SbImage(TMDB_IMAGES + it, null, Modifier.fillMaxSize()) }
            }
        }
    }
}

private const val TMDB_IMAGES = "https://image.tmdb.org/t/p/w342"

/** A sheet of paper that sticks out of the tile. */
@Composable
internal fun PagePeek(color: Color, modifier: Modifier = Modifier) {
    val dark = Color(0xFFA1A1AA)
    val light = Color(0xFFD4D4D8)
    Row(
        modifier.size(92.dp, 132.dp).graphicsLayer { rotationZ = 5f }.clip(RoundedCornerShape(8.dp)).background(Color(0xFFF4F4F5)).padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(20.dp).background(color, CircleShape))
            PaperLine(1f, dark)
            for (share in listOf(1f, 0.8f, 1f, 0.6f)) PaperLine(share, light)
        }
        Column(Modifier.width(20.dp).padding(top = 4.dp), Arrangement.spacedBy(6.dp)) {
            PaperLine(1f, color)
            PaperLine(1f, light)
            PaperLine(0.66f, light)
        }
    }
}

@Composable
private fun PaperLine(share: Float, color: Color) = Box(Modifier.fillMaxWidth(share).height(4.dp).background(color, CircleShape))

@Composable
internal fun StatusDot(online: Boolean, color: Color) =
    Box(Modifier.size(8.dp).background(if (online) color else Color.White.copy(alpha = 0.25f), CircleShape))
