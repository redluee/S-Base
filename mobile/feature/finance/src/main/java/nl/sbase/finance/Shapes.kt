package nl.sbase.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.dp
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.FinDark
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Sb

/** Colours of `frontend/src/app/finance/finance.css` that the shared palette does not have. */
internal object Fin {
    val out get() = if (FinPalette.isLight) Color(0xFF53615D) else Color(0xFF9AA6A3)
    val transfer get() = if (FinPalette.isLight) Color(0xFF75581D) else Color(0xFFD9CBB0)
    val group = RoundedCornerShape(20.dp)

    /** The budget surfaces wear a tint of the accent. The standard dark one has the values of the design. */
    private val isStandard @Composable get() = !Sb.colors.isLight && Sb.colors.accent == FinDark.accent
    val budget @Composable get() = if (isStandard) Color(0xFF10231E) else lerp(Sb.colors.surface, Sb.colors.accent, 0.09f)
    val budgetTrack @Composable get() = if (isStandard) Color(0xFF1C3630) else lerp(Sb.colors.surface, Sb.colors.accent, 0.19f)
    val budgetLabel @Composable get() = if (isStandard) Color(0xFF8FA9A1) else lerp(Sb.colors.subtle, Sb.colors.accent, 0.14f)
    val budgetNote @Composable get() = if (isStandard) Color(0xFFA3BAB3) else lerp(FinColors.soft, Sb.colors.accent, 0.14f)

    private val dark = mapOf(
        "green" to Color(0xFF00E3A4), "lime" to Color(0xFFA8EB3C), "yellow" to Color(0xFFFFD84A), "orange" to Color(0xFFFF9A3D),
        "pink" to Color(0xFFFF5FB0), "violet" to Color(0xFFA07CFF), "blue" to Color(0xFF4D9DFF), "cyan" to Color(0xFF2ED3F0),
    )
    private val light = mapOf(
        "green" to Color(0xFF007F5C), "lime" to Color(0xFF507B00), "yellow" to Color(0xFF8E6A00), "orange" to Color(0xFFB35400),
        "pink" to Color(0xFFCB2B80), "violet" to Color(0xFF7449E6), "blue" to Color(0xFF1F6DD3), "cyan" to Color(0xFF007A92),
    )

    fun account(color: String): Color {
        val accounts = if (FinPalette.isLight) light else dark
        return accounts[color] ?: accounts.getValue("green")
    }
}

/** Shapes of `shapes.tsx` and `account-icon.tsx`, in a field of 24 by 24. */
internal object Shapes {
    private fun path(data: String): Path = PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
    val circle = path("M12 2a10 10 0 1 0 .001 0Z")
    val square = path("M3 3h18v18H3Z")
    val triangle = path("M12 2L22.5 21H1.5Z")
    val diamond = path("M12 1L23 12L12 23L1 12Z")
    val ring = path("M12 2a10 10 0 1 0 .001 0ZM12 7a5 5 0 1 1-.001 0Z")
    val toggle = path("M12 2a10 10 0 1 0 .001 0ZM12 6.5a5.5 5.5 0 1 1-.001 0Z")
    val thinRing = path("M12 2a10 10 0 1 0 .001 0ZM12 4a8 8 0 1 1-.001 0Z")

    /** Back and front. */
    val accounts: Map<String, Pair<Path, Path>> = mapOf(
        "piggy" to ("M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM12 0.4a2.2 2.2 0 1 0 .001 0Z" to
            "M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM17 9a1.2 1.2 0 1 0 .001 0ZM9.5 7.2h5v1.8h-5Z"),
        "cap" to ("M12 3L23 8.5L12 14L1 8.5Z" to "M6 11.5v4.5c0 1.7 2.7 3 6 3s6-1.3 6-3v-4.5l-6 3ZM20 9.5h1.6v6.5H20Z"),
        "coin" to ("M12 2a10 10 0 1 0 .001 0Z" to "M12 2a10 10 0 1 0 .001 0ZM12 4.6a7.4 7.4 0 1 1-.001 0ZM10.8 7.5h2.4v9h-2.4Z"),
        "note" to ("M2 6h20v12H2Z" to "M12 9a3 3 0 1 0 .001 0ZM4.5 8.5h3v2h-3ZM16.5 13.5h3v2h-3Z"),
        "invoice" to ("M5 2h14v20l-2.33-1.5L14.33 22 12 20.5 9.67 22l-2.34-1.5L5 22Z" to "M8 6.5h8v2H8ZM8 10.5h8v2H8ZM8 14.5h5v2H8Z"),
        "hand" to ("M5 14h6.5c1.4 0 2.5 1 2.5 2.3h4.3l2.9-1.7c.9-.5 2 .1 2 1.1 0 .4-.2.8-.5 1.1L18 21H5Z" to "M1 13h4v9H1ZM14 3a3.5 3.5 0 1 0 .001 0Z"),
        "wallet" to ("M2 7h18a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2Z" to "M2 7V6a3 3 0 0 1 3-3h11v4ZM15.5 11H22v5h-6.5a2.5 2.5 0 0 1 0-5Z"),
        "card" to ("M2 5h20v14H2Z" to "M2 8h20v3H2ZM5 14h5v2H5Z"),
        "house" to ("M12 2L22 10.5V22H2V10.5Z" to "M12 2L22 10.5V22H2V10.5ZM9.5 14h5v8h-5Z"),
        "case" to ("M2 7h20v13H2Z" to "M8 7V4.5A1.5 1.5 0 0 1 9.5 3h5A1.5 1.5 0 0 1 16 4.5V7h-2V5h-4v2ZM2 12h20v2H2Z"),
    ).mapValues { (_, parts) -> path(parts.first) to path(parts.second) }
}

private fun DrawScope.glyph(path: Path, color: Color) =
    scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(path, color) }

@Composable
internal fun Glyph(path: Path, color: Color, modifier: Modifier = Modifier.size(16.dp)) = Canvas(modifier) { glyph(path, color) }

@Composable
internal fun AccountGlyph(look: Appearance, modifier: Modifier = Modifier.size(28.dp), back: Float = 0.45f, front: Float = 1f) {
    val (behind, ahead) = Shapes.accounts.getValue(look.icon)
    val color = Fin.account(look.color)
    Canvas(modifier) {
        glyph(behind, color.copy(alpha = back))
        glyph(ahead, color.copy(alpha = front))
    }
}

/** An icon that the web draws itself: [data] is one line in a field of 24 by 24. */
@Composable
internal fun LineIcon(data: String, color: Color, modifier: Modifier = Modifier.size(20.dp), width: Float = 2.5f) {
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(modifier) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

internal object Lines {
    const val BACK = "M15 5L8 12L15 19"
    const val NEXT = "M9 5L16 12L9 19"
    const val DOWN = "M6 9L12 15L18 9"
    const val ARROW = "M5 12H18M13 7L18 12L13 17"
    const val PLUS = "M12 4V20M4 12H20"
    const val PENCIL = "M4 20h4L19 9l-4-4L4 16Z"
    const val UPLOAD = "M12 16V4M7 9L12 4L17 9M4 20H20"
    const val CHECK = "M5 12L10 17L19 7"
    const val SEARCH = "M11 4.5a6.5 6.5 0 1 0 .001 0ZM16 16L20.5 20.5"
}
