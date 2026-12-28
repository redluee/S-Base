package nl.sbase.momenten.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sbase.momenten.R

/** The S-Base mark on its own black badge, so it reads the same on every theme. */
@Composable
fun LogoBadge(width: Dp, modifier: Modifier = Modifier) {
    Surface(modifier.width(width).height(width * 0.64f), shape = RoundedCornerShape(width * 0.2f), color = Color.Black) {
        Box(contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_logo), null, Modifier.width(width * 0.72f))
        }
    }
}

@Composable
fun Brand(name: String, logoWidth: Dp, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "S-Base" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LogoBadge(logoWidth)
        Text(name, fontSize = (logoWidth.value * 0.36f).sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}
