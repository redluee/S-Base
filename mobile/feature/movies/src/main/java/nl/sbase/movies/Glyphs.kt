package nl.sbase.movies

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The glyphs of Filmavond: a soft shape with a clear sign on it (`nav.tsx`, `heart-icon.tsx`). */
object Glyphs {
    private const val DISC = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0z"

    private fun glyph(name: String, soft: String?, solid: String? = null, line: String? = null) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        if (soft != null) addPath(addPathNodes(soft), fill = ink, fillAlpha = 0.4f)
        if (solid != null) addPath(addPathNodes(solid), fill = ink)
        if (line != null) addPath(
            addPathNodes(line), stroke = ink, strokeLineWidth = 2.3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    val forYou by lazy { glyph("ForYou", DISC, solid = "M10 8l6 4-6 4z") }
    val watchlist by lazy { glyph("Watchlist", "M8 3h8a5 5 0 0 1 5 5v8a5 5 0 0 1-5 5H8a5 5 0 0 1-5-5V8a5 5 0 0 1 5-5z", line = "M12 7.5v9M7.5 12h9") }
    val seen by lazy { glyph("Seen", "M12 2.5l10 18H2z", line = "M8.5 14.5l2.5 2.5 4.5-5") }
    val favourites by lazy {
        glyph("Favourites", DISC, solid = "M12 17.2s-4.6-2.8-4.6-6a2.5 2.5 0 0 1 4.6-1.4 2.5 2.5 0 0 1 4.6 1.4c0 3.2-4.6 6-4.6 6z")
    }
    val heart by lazy {
        glyph(
            "Heart", null,
            solid = "M12 20.5s-7.5-4.6-9.2-9.3C1.6 7.9 3.7 4.5 7.2 4.5c2 0 3.4 1.1 4.8 2.9 1.4-1.8 2.8-2.9 4.8-2.9 3.5 0 5.6 3.4 4.4 6.7-1.7 4.7-9.2 9.3-9.2 9.3z",
        )
    }
}
