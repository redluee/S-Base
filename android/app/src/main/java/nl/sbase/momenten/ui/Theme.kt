package nl.sbase.momenten.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The colours of the mockup, used where there is no wallpaper to take them from (screenshot tests). */
val FallbackDark = darkColorScheme(
    primary = Color(0xFF7DDCC0),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513E),
    onPrimaryContainer = Color(0xFFB8F5DF),
    secondaryContainer = Color(0xFF334B41),
    onSecondaryContainer = Color(0xFFCEE9DB),
    background = Color(0xFF0F1512),
    onBackground = Color(0xFFDEE4DF),
    surface = Color(0xFF0F1512),
    onSurface = Color(0xFFDEE4DF),
    onSurfaceVariant = Color(0xFFBFC9C2),
    surfaceContainerLow = Color(0xFF171D1A),
    surfaceContainer = Color(0xFF1B211E),
    surfaceContainerHigh = Color(0xFF252B28),
    surfaceContainerHighest = Color(0xFF303633),
    outline = Color(0xFF89938D),
)

val FallbackLight = lightColorScheme(
    primary = Color(0xFF006B54),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9DF3D6),
    onPrimaryContainer = Color(0xFF002117),
    secondaryContainer = Color(0xFFCEE9DB),
    onSecondaryContainer = Color(0xFF092018),
    background = Color(0xFFF5FBF6),
    onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FBF6),
    onSurface = Color(0xFF171D1A),
    onSurfaceVariant = Color(0xFF404944),
    surfaceContainerLow = Color(0xFFEFF5F0),
    surfaceContainer = Color(0xFFE9EFEA),
    surfaceContainerHigh = Color(0xFFE3EAE5),
    surfaceContainerHighest = Color(0xFFDEE4DF),
    outline = Color(0xFF707974),
)

@Composable
fun MomentenTheme(
    dark: Boolean = isSystemInDarkTheme(),
    scheme: ColorScheme = LocalContext.current.let {
        if (dark) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it)
    },
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(extraLarge = RoundedCornerShape(28.dp)),
        content = content,
    )
}
