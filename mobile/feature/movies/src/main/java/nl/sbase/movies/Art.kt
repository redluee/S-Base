package nl.sbase.movies

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage

/** Tokens of `movies.css` that the Finance palette does not have. */
object Mov {
    val amber @Composable get() = if (Sb.colors.isLight) Color(0xFFA06000) else Color(0xFFFFB547)
    val pink @Composable get() = if (Sb.colors.isLight) Color(0xFFC4287A) else Color(0xFFFF6FB0)
    val chip = Color(0xBF0E1211)
    val light @Composable get() = if (Sb.colors.isLight) Color(0xFF17201D) else Color(0xFFE6EBEA)
    val lightInk @Composable get() = if (Sb.colors.isLight) Color(0xFFF1F4F3) else Color(0xFF0E1211)

    /** The drawn poster stays dark in both themes, as a picture does. */
    private val artInks = listOf(Color(0xFF4DA3FF), Color(0xFFFF6FB0), Color(0xFFFFB547), Color(0xFFC6F25B), Color(0xFF8B6CFF))
    private val lightInks = listOf(Color(0xFF1F6DD3), Color(0xFFC4287A), Color(0xFFA06000), Color(0xFF4F7A00), Color(0xFF6A45E0))
    private val canvases = listOf(Color(0xFF152338), Color(0xFF2E1825), Color(0xFF2E2414), Color(0xFF222914), Color(0xFF1F1A38))
    private val inks @Composable get() = if (Sb.colors.isLight) lightInks else artInks
    val bars @Composable get() = inks.let { listOf(it[1], it[0], it[2], it[3], it[4]) }

    fun artInk(palette: Rules.Palette) = artInks[palette.ordinal]
    fun canvas(palette: Rules.Palette) = canvases[palette.ordinal]
    @Composable
    fun ink(tconst: String) = inks[Rules.art(tconst).palette.ordinal]
}

/**
 * The picture of a film. Below it is a drawing that follows from the id of the film, which shows while the picture
 * loads, without a connection, and when there is none. The caller clips and sizes it.
 */
@Composable
fun FilmArt(film: Film, modifier: Modifier = Modifier, size: String = "w342", banner: Boolean = false) {
    val seed = remember(film.tconst) { Rules.art(film.tconst) }
    Box(modifier.clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) { drawArt(seed, banner) }
        Rules.image(film, size)?.let { SbImage(it, null, Modifier.fillMaxSize()) }
    }
}

private fun DrawScope.drawArt(seed: Rules.ArtSeed, banner: Boolean) {
    val ink = Mov.artInk(seed.palette)
    drawRect(Mov.canvas(seed.palette))
    val disc = if (banner) size.height * 1.9f else size.width * 1.5f
    val left = when {
        banner && seed.mirrored -> -size.width * 0.08f
        banner -> size.width * 1.06f - disc
        seed.mirrored -> -size.width * 0.55f
        else -> size.width * 0.05f
    }
    val top = if (banner) size.height * 0.05f else size.height * 0.42f
    drawCircle(ink.copy(alpha = 0.4f), disc / 2, Offset(left + disc / 2, top + disc / 2))

    val side = if (banner) size.height * 0.26f else size.width * 0.32f
    val at = if (banner) Offset(size.width * 0.86f - side, size.height * 0.2f) else Offset(size.width * 0.85f - side, size.height * 0.13f)
    val middle = at + Offset(side / 2, side / 2)
    when (seed.shape) {
        Rules.Shape.Circle -> drawCircle(ink, side / 2, middle)
        Rules.Shape.Square -> rotate(14f, middle) { drawRoundRect(ink, at, Size(side, side), CornerRadius(side * 0.14f)) }
        Rules.Shape.Triangle -> drawPath(
            Path().apply {
                moveTo(at.x + side / 2, at.y)
                lineTo(at.x + side, at.y + side)
                lineTo(at.x, at.y + side)
                close()
            },
            ink,
        )
    }
}
