package nl.sbase.movies

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
fun MovTheme(content: @Composable () -> Unit) = SbTheme(FinPalette, content)

/** A film in a list. [detail] is the line below year and length. */
@Composable
fun FilmRow(
    film: Film,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String = Rules.meta(film),
    onLongPress: (() -> Unit)? = null,
    detail: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Row(
        modifier.fillMaxWidth().tap(shape = shape, onLongPress = onLongPress, onTap = onClick).background(Sb.colors.surface)
            .heightIn(min = 94.dp).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilmArt(film, Modifier.size(52.dp, 74.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(film.title, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.invoke()
        }
        trailing?.invoke(this)
    }
}

@Composable
fun MatchText(percent: Int) = Text(t("movies.watchlist.matchPercent", "n" to percent), style = Sb.type.label, color = Sb.colors.accent)

/** Five dots for a rating, or that there is none. */
@Composable
fun RatingDots(rating: Int?) {
    if (rating == null) return Text(t("movies.list.noRating"), style = Sb.type.small, color = Sb.colors.muted)
    val name = t("movies.gezien.ratedLabel", "n" to rating)
    Row(Modifier.heightIn(min = 16.dp).clearAndSetSemantics { contentDescription = name }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        for (value in Rules.ratings) Box(Modifier.size(9.dp).background(if (value <= rating) Mov.amber else Mov.amber.copy(alpha = 0.25f), CircleShape))
    }
}

/** Five shapes that grow up to the rating. Tap one, or slide over them. */
@Composable
fun RatingPicker(rating: Int?, onPick: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Color = Sb.colors.raised) {
    val haptics = rememberHaptics()
    val pick by rememberUpdatedState(onPick)
    var slid by remember { mutableIntStateOf(0) }
    val shown = if (slid > 0) slid else rating ?: 0
    fun at(x: Float, width: Int) = (x / width * 5).toInt().coerceIn(0, 4) + 1
    Row(
        modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.35f }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (slid > 0) pick(slid)
                    slid = 0
                },
                onDragCancel = { slid = 0 },
            ) { change, _ ->
                val next = at(change.position.x, size.width)
                if (next != slid) haptics.tick()
                slid = next
                change.consume()
            }
        },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (value in Rules.ratings) {
            val on = value <= shown
            val big by animateDpAsState(
                if (on) 38.dp else 18.dp,
                if (Sb.reducedMotion) androidx.compose.animation.core.snap() else spring(0.5f, 500f - value * 50f), label = "rating",
            )
            val name = t("movies.rating.value", "n" to value, "word" to Rules.word(value))
            Box(
                Modifier.size(56.dp).tap(enabled = enabled, shape = CircleShape) {
                    haptics.tick()
                    onPick(value)
                }.background(fill, CircleShape).semantics {
                    contentDescription = name
                    selected = rating == value
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(big).background(if (on) Mov.amber else Mov.amber.copy(alpha = 0.4f), CircleShape)) }
        }
    }
}

/** The word and the number that go with a [RatingPicker]. */
@Composable
fun RatingHead(rating: Int?, word: String, figure: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t("movies.detail.rating"), style = Sb.type.label, color = Sb.colors.muted)
            Text(word, style = Sb.type.title)
        }
        Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.Bottom) {
            Text(
                rating?.toString() ?: "–", style = if (figure) Sb.type.figure else Sb.type.number,
                color = if (rating == null) Sb.colors.muted else Mov.amber,
            )
            Text("/5", Modifier.padding(bottom = if (figure) 3.dp else 0.dp), style = Sb.type.number, color = Sb.colors.muted)
        }
    }
}

/** A heart that is soft when off and pops when it goes on. */
@Composable
fun Heart(on: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp, off: Color = Sb.colors.muted) {
    val grow by animateFloatAsState(if (on) 1f else 0.9f, if (Sb.reducedMotion) androidx.compose.animation.core.snap() else spring(0.35f, 500f), label = "heart")
    Icon(
        Glyphs.heart, null,
        modifier.size(size).graphicsLayer {
            scaleX = grow
            scaleY = grow
        },
        tint = if (on) Mov.pink else off.copy(alpha = 0.6f),
    )
}

/** An icon with a tonal disc behind it, as the web draws the tabs and big buttons. */
@Composable
fun SmallTile(icon: ImageVector, color: Color = Sb.colors.subtle) = Box(
    Modifier.size(40.dp).background(Sb.colors.raised, CircleShape), contentAlignment = Alignment.Center,
) { Icon(icon, null, Modifier.size(18.dp), tint = color) }

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Sb.type.label, color = Sb.colors.muted)

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().padding(horizontal = 4.dp), style = Sb.type.text, color = Sb.colors.subtle)

@Composable
fun Space(height: Dp) = Box(Modifier.height(height).width(1.dp))

/** Whether labels side by side no longer fit on a phone at the text size of the user. */
internal val isLargeText: Boolean
    @Composable get() = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
