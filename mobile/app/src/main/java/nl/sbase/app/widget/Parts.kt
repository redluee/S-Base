package nl.sbase.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import nl.sbase.app.routeIntent
import nl.sbase.core.text.t
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.Palette
import nl.sbase.core.ui.SignalPalette

/** The theme of the app. A widget redraws as a whole when that changes, see [Surfaces]. */
internal val colors: Palette get() = SignalPalette

/** The accent that the user chose for the module of a widget. */
internal fun accent(module: String): Color = Look.accent(module)

internal fun style(
    color: Color = colors.text,
    size: TextUnit = 14.sp,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
) = TextStyle(ColorProvider(color), size, weight, textAlign = align)

@Composable
internal fun open(route: String): Action = actionStartActivity(routeIntent(LocalContext.current, route))

@Composable
internal fun Frame(content: @Composable () -> Unit) = Box(
    GlanceModifier.fillMaxSize().appWidgetBackground().background(colors.surface)
        .cornerRadius(android.R.dimen.system_app_widget_background_radius),
    contentAlignment = Alignment.Center, content = content,
)

/** Only a way into the app; with [explained] it also says why there is nothing to see. */
@Composable
internal fun OpenApp(route: String, explained: Boolean) = Column(
    GlanceModifier.fillMaxSize().clickable(open(route)).padding(8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (explained) Text(
        t("widget.waiting"), GlanceModifier.padding(bottom = 8.dp), style(colors.muted, 12.sp, align = TextAlign.Center), maxLines = 3,
    )
    Text(
        t("widget.open"),
        GlanceModifier.background(colors.raised).cornerRadius(colors.controlRadius).padding(horizontal = 14.dp, vertical = 9.dp),
        style(weight = FontWeight.Medium), maxLines = 1,
    )
}

/** Widgets take pictures, not vectors. The result is black, to be tinted. */
internal fun ImageVector.toBitmap(pixels: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(pixels / viewportWidth, pixels / viewportHeight)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (node in root) if (node is VectorPath) {
        paint.strokeWidth = node.strokeLineWidth
        canvas.drawPath(node.pathData.toPath().asAndroidPath(), paint)
    }
    return bitmap
}
