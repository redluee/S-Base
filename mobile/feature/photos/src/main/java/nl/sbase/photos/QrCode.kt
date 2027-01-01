package nl.sbase.photos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Dark on white with a margin, or cameras will not read it. */
@Composable
fun QrCode(value: String, label: String, modifier: Modifier = Modifier) {
    val code = remember(value) { Qr.of(value) }
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(14.dp).semantics { contentDescription = label }) {
        val cell = size.minDimension / code.size
        for (y in 0 until code.size) {
            var x = 0
            while (x < code.size) {
                if (!code[x, y]) {
                    x++
                    continue
                }
                val from = x
                while (x < code.size && code[x, y]) x++
                // A hair of overlap, so no light lines show between the rows.
                drawRect(Color.Black, Offset(from * cell, y * cell), Size((x - from) * cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
