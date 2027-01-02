package nl.sbase.recipes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/**
 * Ten buttons in two rows, one row on a wide screen: `rating-picker.tsx`. Sliding over them chooses as well. Tapping the current rating
 * removes it.
 */
@Composable
fun RatingPicker(value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val columns = if (LocalConfiguration.current.screenWidthDp >= 640) 10 else 5
    val rows = 10 / columns
    var sliding by remember { mutableStateOf<Int?>(null) }
    var pressed by remember { mutableStateOf<Int?>(null) }
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val shown = sliding ?: value
    fun at(place: Offset, size: IntSize): Int {
        val column = (place.x / size.width * columns).toInt().coerceIn(0, columns - 1)
        return 1 + column + columns * (place.y / size.height * rows).toInt().coerceIn(0, rows - 1)
    }
    Column(
        modifier.fillMaxWidth()
            .pointerInput(columns) {
                detectTapGestures(
                    onPress = {
                        pressed = at(it, size)
                        tryAwaitRelease()
                        pressed = null
                    },
                ) { place ->
                    val rating = at(place, size)
                    haptics.confirm()
                    change(if (rating == current) null else rating)
                }
            }
            .pointerInput(columns) {
                detectHorizontalDragGestures(
                    onDragCancel = { sliding = null },
                    onDragEnd = {
                        sliding?.let { if (it != current) change(it) }
                        sliding = null
                    },
                ) { pointer, _ ->
                    val rating = at(pointer.position, size)
                    if (rating != sliding) haptics.tick()
                    sliding = rating
                    pointer.consume()
                }
            }
            .rated(value, 1, change),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (row in 0 until rows) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (rating in row * columns + 1..(row + 1) * columns) RatingButton(rating, shown != null && rating <= shown, rating == pressed, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RatingButton(rating: Int, lit: Boolean, pressed: Boolean, modifier: Modifier) {
    val quick = tween<Color>(150, easing = Motion.InOut)
    val fill by animateColorAsState(if (lit) Sb.colors.accent else Tw.zinc800, quick, label = "rating")
    val ink by animateColorAsState(if (lit) Sb.colors.onAccent else Tw.zinc300, quick, label = "ratingInk")
    val size by animateFloatAsState(if (pressed && !Sb.reducedMotion) 0.96f else 1f, tween(150, easing = Motion.InOut), label = "ratingPress")
    Box(
        modifier.heightIn(min = 44.dp).graphicsLayer {
            scaleX = size
            scaleY = size
        }.background(fill, RoundedCornerShape(Sb.colors.controlRadius)),
        contentAlignment = Alignment.Center,
    ) { Text("$rating", style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, softWrap = false) }
}

/** From 0 to 10 with one thumb, as the web uses for wines. Without a rating it points at 5, faintly. */
@Composable
fun RatingSlider(value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val accent = Sb.colors.accent
    // The range track of a browser in each colour scheme.
    val track = if (Sb.colors.isLight) Color(0xFFEFEFEF) else Color(0xFF3B3B3B)
    val rim = if (Sb.colors.isLight) Color(0xFFB2B2B2) else Color(0xFF858585)
    fun choose(x: Float, width: Int, thumb: Float) {
        val rating = Math.round((x - thumb) / (width - 2 * thumb) * 10).coerceIn(0, 10)
        if (rating == current) return
        haptics.tick()
        change(rating)
    }
    Canvas(
        modifier.fillMaxWidth().height(44.dp).graphicsLayer { alpha = if (value == null) 0.5f else 1f }
            .pointerInput(Unit) { detectTapGestures { choose(it.x, size.width, 8.dp.toPx()) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { pointer, _ ->
                    choose(pointer.position.x, size.width, 8.dp.toPx())
                    pointer.consume()
                }
            }
            .rated(value, 0, change),
    ) {
        val thumb = 8.dp.toPx()
        val bar = 8.dp.toPx()
        val at = thumb + (size.width - 2 * thumb) * (value ?: 5) / 10
        val top = center.y - bar / 2
        drawRoundRect(track, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
        drawRoundRect(rim, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2), Stroke(1.dp.toPx()))
        drawRoundRect(accent, Offset(0f, top), Size(at, bar), CornerRadius(bar / 2))
        drawCircle(accent, thumb, Offset(at, center.y))
    }
}

/** The rating with its name and the button to take it away. */
@Composable
fun RatingSliderField(value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FormLabel("${t("Rating")} (0-10)", Modifier.weight(1f), isOptional = true)
            if (value != null) Box(Modifier.heightIn(min = 44.dp).tap { onChange(null) }.padding(horizontal = 10.dp), Alignment.Center) {
                Text(t("Clear"), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)
            }
            Text(
                value?.let { "$it/10" } ?: "-", style = Sb.type.text.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = Sb.colors.accent,
            )
        }
        RatingSlider(value, onChange)
    }
}

private fun Modifier.rated(value: Int?, from: Int, change: (Int?) -> Unit) = clearAndSetSemantics {
    contentDescription = t("Rating")
    stateDescription = value?.let { t("recipes.rate", "rating" to it) } ?: t("recipes.noRating")
    progressBarRangeInfo = ProgressBarRangeInfo((value ?: from).toFloat(), from.toFloat()..10f, 9 - from)
    setProgress { target ->
        change(Math.round(target).coerceIn(from, 10))
        true
    }
}
