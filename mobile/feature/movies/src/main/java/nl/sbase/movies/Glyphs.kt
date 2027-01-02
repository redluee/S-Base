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

    private const val SMALL_DISC = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0z"

    private fun glyph(name: String, soft: String?, solid: String? = null, line: String? = null, width: Float = 2.2f) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        if (soft != null) addPath(addPathNodes(soft), fill = ink, fillAlpha = 0.4f)
        if (solid != null) addPath(addPathNodes(solid), fill = ink)
        if (line != null) addPath(
            addPathNodes(line), stroke = ink, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    val forYou by lazy { glyph("ForYou", DISC, solid = "M10 8l6 4-6 4z") }
    val watchlist by lazy { glyph("Watchlist", "M8 3h8a5 5 0 0 1 5 5v8a5 5 0 0 1-5 5H8a5 5 0 0 1-5-5V8a5 5 0 0 1 5-5z", line = "M12 7.5v9M7.5 12h9", width = 2.4f) }
    val seen by lazy { glyph("Seen", "M12 2.5l10 18H2z", line = "M8.5 14.5l2.5 2.5 4.5-5") }
    val favourites by lazy {
        glyph("Favourites", DISC, solid = "M12 17.2s-4.6-2.8-4.6-6a2.5 2.5 0 0 1 4.6-1.4 2.5 2.5 0 0 1 4.6 1.4c0 3.2-4.6 6-4.6 6z")
    }
    /** `PlusDisc`, and the crossed or ticked disc of hiding a film. */
    val plus by lazy { glyph("Plus", DISC, line = "M12 7.5v9M7.5 12h9", width = 2.4f) }
    val hide by lazy { glyph("Hide", SMALL_DISC, line = "M9 9l6 6M15 9l-6 6") }
    val show by lazy { glyph("Show", SMALL_DISC, line = "M8 12.5l2.8 2.8L16 9.8") }
    val search by lazy { glyph("Search", null, line = "M21 21l-4.34-4.34M19 11a8 8 0 1 1-16 0a8 8 0 1 1 16 0z", width = 2.4f) }
    val check by lazy { glyph("Check", null, line = "M5 12.5l4.5 4.5L19 7.5", width = 2.6f) }
    val tick by lazy { glyph("Tick", null, line = "M20 6L9 17l-5-5", width = 2.6f) }
    val add by lazy { glyph("Add", null, line = "M12 5v14M5 12h14", width = 2.6f) }
    val heart by lazy {
        glyph(
            "Heart", null,
            solid = "M12 20.5s-7.5-4.6-9.2-9.3C1.6 7.9 3.7 4.5 7.2 4.5c2 0 3.4 1.1 4.8 2.9 1.4-1.8 2.8-2.9 4.8-2.9 3.5 0 5.6 3.4 4.4 6.7-1.7 4.7-9.2 9.3-9.2 9.3z",
        )
    }
}
