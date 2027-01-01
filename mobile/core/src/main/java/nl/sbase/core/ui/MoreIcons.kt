package nl.sbase.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Lucide icons that the icon library does not have yet. */
object MoreIcons {
    private fun icon(name: String, vararg paths: String): Lazy<ImageVector> = lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (path in paths) addPath(
                addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val FileUser by icon(
        "FileUser",
        "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
        "M14 2v5a1 1 0 0 0 1 1h5", "M16 22a4 4 0 0 0-8 0", "M9 15a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
    )
    val Volleyball by icon(
        "Volleyball",
        "M11 7a16 16 20 0 1 10.98 4.362", "M12 12a13 13 0 0 1-8.66 5", "M16.83 13.634a16 16 0 0 1-9.267 7.328",
        "M20.66 17A13 13 0 0 0 12 12a13 13 0 0 1 0-10", "M8.17 15.366a16 16 0 0 1-1.713-11.69", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0",
    )
}
