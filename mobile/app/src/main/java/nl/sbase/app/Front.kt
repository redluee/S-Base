package nl.sbase.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import nl.sbase.core.text.t
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.Sb

/** The page before S-Base is open, as `app/page.tsx`: rings with a glow around what is asked. */
@Composable
internal fun Front(content: @Composable BoxScope.() -> Unit) {
    val accent = Sb.colors.accent
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val middle = Offset(size.width / 2, size.height / 2)
            // To the far corner, as the default of `radial-gradient(ellipse …)`.
            val reach = size.width / 2 * SQRT2
            val glow = Brush.radialGradient(0f to accent.copy(alpha = 0.06f), 0.7f to accent.copy(alpha = 0f), center = middle, radius = reach)
            val ring = 192.dp.toPx()
            val halo = ring + 64.dp.toPx()
            fun at(radius: Float) = (ring + radius.dp.toPx()) / halo
            val shadow = Brush.radialGradient(
                0f to accent.copy(alpha = 0f), ring / halo to accent.copy(alpha = 0f), ring / halo to accent.copy(alpha = 0.06f), at(16f) to accent.copy(alpha = 0.037f),
                at(32f) to accent.copy(alpha = 0.019f), at(48f) to accent.copy(alpha = 0.007f), 1f to accent.copy(alpha = 0f), center = middle, radius = halo,
            )
            val line = 1.dp.toPx()
            onDrawWithContent {
                scale(1f, size.height / size.width, middle) { drawRect(glow, Offset(0f, middle.y - size.width / 2), Size(size.width, size.width)) }
                drawContent()
                // The rings also run over the card, as on the web.
                drawCircle(shadow, halo, middle)
                for ((width, alpha) in RINGS) drawCircle(accent.copy(alpha = alpha), width.dp.toPx() / 2 - line / 2, middle, style = Stroke(line))
            }
        },
        Alignment.Center, content = content,
    )
}

private const val SQRT2 = 1.4142f
private val RINGS = listOf(512 to 0.05f, 384 to 0.1f, 256 to 0.15f)

/** The sign of S-Base, from `frontend/public/logo.svg`. */
@Composable
internal fun Mark(modifier: Modifier = Modifier, color: Color = Look.mark()) = Canvas(modifier.size(128.dp, 48.dp)) {
    val unit = size.width / 256f
    val y = size.height / 2
    drawCircle(color, 24.5f * unit, Offset(60f * unit, y), style = Stroke(19f * unit))
    drawCircle(color, 34f * unit, Offset(196f * unit, y))
    drawRect(color, Offset(93f * unit, y - 8f * unit), Size(102f * unit, 16f * unit))
}

/** The sign, the welcome and a card with the fields of this step; [below] is for what else can be done. */
@Composable
internal fun Welcome(below: (@Composable ColumnScope.() -> Unit)? = null, fields: @Composable ColumnScope.() -> Unit) = Front {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), Alignment.Center) {
        val room = maxHeight
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = room).padding(horizontal = 16.dp, vertical = 24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            // 24 and 40 on the web, less the room that the font keeps above and below the letters here.
            Mark(Modifier.padding(bottom = 20.dp))
            // One line at any width, also with large letters.
            val size = with(LocalDensity.current) { minOf(this@BoxWithConstraints.maxWidth * 0.08f, 80.dp).toSp() }
            Text(
                buildAnnotatedString {
                    append(t("Welcome to") + " ")
                    withStyle(SpanStyle(Sb.colors.accent)) { append("S") }
                    append("-Base")
                },
                Modifier.padding(bottom = 36.dp).semantics { heading() }, style = Sb.type.display.copy(fontSize = size, lineHeight = size, letterSpacing = 0.em), maxLines = 1,
            )
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.widthIn(max = 384.dp).fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, Sb.colors.line, shape)
                    .padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 16.dp),
                Arrangement.spacedBy(16.dp), content = fields,
            )
            if (below != null) Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally, below)
        }
    }
}

/** What went wrong, between the fields and the button. */
@Composable
internal fun Problem(text: String?) {
    if (text != null) Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = Sb.type.text, color = Sb.colors.danger)
}
