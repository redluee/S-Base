package nl.sbase.movies

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import java.time.LocalDate
import kotlin.Unit
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** The Finance look, with the message of this module (`toast.tsx`) over it. */
@Composable
fun MovTheme(content: @Composable () -> Unit) = SbTheme(FinPalette) {
    val toasts = remember { Toasts() }
    LaunchedEffect(toasts.current) {
        delay(3_200)
        toasts.clear()
    }
    CompositionLocalProvider(LocalToasts provides toasts) {
        Box {
            content()
            if (!toasts.inSheet) ToastPill(toasts, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = TOAST_ROOM))
        }
    }
}

/** `text-mov-*`. */
internal object Say {
    private val base: TextStyle @Composable get() = Sb.type.number.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = null)
    @Composable private fun of(size: Int, height: Float, spacing: Float) = base.copy(fontSize = size.sp, lineHeight = height.em, letterSpacing = spacing.em)
    private val num: TextStyle @Composable get() = Sb.type.number.copy(fontWeight = FontWeight.Bold)

    val page: TextStyle @Composable get() = of(28, 1.12f, -0.01f)
    val film: TextStyle @Composable get() = of(40, 1.02f, -0.02f)
    val amount: TextStyle @Composable get() = of(24, 1.1f, -0.02f)
    val step: TextStyle @Composable get() = of(18, 1.3f, 0f)
    val figure: TextStyle @Composable get() = num.copy(fontSize = 30.sp, lineHeight = 1.1.em, letterSpacing = (-0.02).em)
    val stat: TextStyle @Composable get() = num.copy(fontSize = 20.sp, lineHeight = 1.2.em, letterSpacing = (-0.01).em)

    /** `text-mov-body font-semibold` */
    val name: TextStyle @Composable get() = Sb.type.text.copy(fontWeight = FontWeight.SemiBold)
    /** `text-sm` */
    val note: TextStyle @Composable get() = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    /** `text-xs` */
    val tiny: TextStyle @Composable get() = Sb.type.small.copy(fontSize = 12.sp, lineHeight = 1.33.em)
}

/** `mov-eyebrow-sm` */
@Composable
internal fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.muted, lines: Int = 2) = Text(
    text.uppercase(), modifier.semantics { contentDescription = text },
    style = Sb.type.small.copy(fontSize = 12.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em),
    color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
)

/** Small capitals with wide spacing, for units and months. */
@Composable
internal fun Micro(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.muted, size: Int = 10, spacing: Float = 0.12f) = Text(
    text.uppercase(), modifier.semantics { contentDescription = text },
    style = Sb.type.tiny.copy(fontSize = size.sp, lineHeight = 1.2.em, fontWeight = FontWeight.SemiBold, letterSpacing = spacing.em, fontFeatureSettings = "tnum"),
    color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
)

/** `ScreenHeader` without its eyebrow and buttons, which are in the bar. */
@Composable
internal fun PageHead(title: String, meta: String? = null, accent: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title, Modifier.semantics { heading() }, style = Say.page)
    if (!meta.isNullOrEmpty()) Text(
        meta, style = Sb.type.small.copy(fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal), color = if (accent) Sb.colors.accent else Sb.colors.muted,
    )
}

/** `RoundButton` of 44. */
@Composable
internal fun RoundButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Color = Sb.colors.raised, enabled: Boolean = true, content: @Composable () -> Unit,
) = Box(
    modifier.size(44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f }.tap(enabled, shape = CircleShape, onTap = onClick)
        .background(fill, CircleShape).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { content() }

/** A film with its picture on the left, as on Watchlist and Favorieten. [trailing] stands outside what opens the film. */
@Composable
internal fun FilmRow(
    film: Film,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    detail: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit,
) = Row(
    Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier.weight(1f).tap(shape = RoundedCornerShape(16.dp), scale = 1f, onLongPress = onLongPress, onTap = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FilmArt(film, Modifier.size(52.dp, 74.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(film.title, style = Say.name.copy(lineHeight = 1.25.em), maxLines = if (isLargeText) 2 else 1, overflow = TextOverflow.Ellipsis)
            val meta = Rules.meta(film)
            if (meta.isNotEmpty()) Text(meta, style = Say.tiny, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.invoke()
        }
    }
    trailing()
}

/** An empty list: a card with a quiet line and what to do about it. */
@Composable
internal fun EmptyPanel(text: String, action: String? = null, head: (@Composable () -> Unit)? = null, onAction: () -> Unit = {}) = Column(
    Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    head?.invoke()
    EmptyNote(text)
    if (action != null) SbButton(action, onAction)
}

@Composable
internal fun EmptyNote(text: String) =
    Text(text, Modifier.fillMaxWidth().padding(vertical = 32.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)

@Composable
internal fun LoadingLine() = Text(t("movies.loading"), style = Sb.type.text, color = Sb.colors.muted)

@Composable
internal fun Notice(text: String, isError: Boolean = false) = Text(
    text, Modifier.fillMaxWidth().background(if (isError) Sb.colors.dangerSurface else Sb.colors.surface, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
    style = Say.note.copy(lineHeight = 1.625.em), color = if (isError) FinColors.dangerText else Sb.colors.subtle,
)

@Composable
internal fun BoxScope.Disc(color: Color, size: Dp, side: Alignment, x: Dp, y: Dp, radius: Dp? = null, turn: Float = 0f) = Box(
    Modifier.matchParentSize().wrapContentSize(side, unbounded = true).offset(x, y).size(size).graphicsLayer { rotationZ = turn }
        .background(color, if (radius == null) CircleShape else RoundedCornerShape(radius)),
)

@Composable
internal fun MatchLine(percent: Int) = Micro(t("movies.watchlist.matchPercent", "n" to percent), color = Sb.colors.accent, spacing = 0.1f)

/** `RatingDots` */
@Composable
internal fun RatingDots(rating: Int?) {
    if (rating == null) return Micro(
        t("movies.gezien.noRating"), Modifier.background(Sb.colors.raised, CircleShape).padding(horizontal = 8.dp, vertical = 4.dp), spacing = 0.1f,
    )
    val name = t("movies.gezien.ratedLabel", "n" to rating)
    Row(Modifier.clearAndSetSemantics { contentDescription = name }, Arrangement.spacedBy(4.dp)) {
        for (value in Rules.ratings) Box(Modifier.size(10.dp).background(if (value <= rating) Mov.amber else Mov.amber.copy(alpha = 0.25f), CircleShape))
    }
}

/** Soft when off, solid when on. */
@Composable
internal fun Heart(on: Boolean, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = if (on) Mov.pink else Sb.colors.muted) {
    val solid = animateFloatAsState(if (on) 1f else 0.4f, tween(300, easing = Motion.InOut), label = "heart")
    Icon(Glyphs.heart, null, modifier.size(size).graphicsLayer { alpha = solid.value }, tint = color)
}

@Composable
internal fun HeartButton(label: String, on: Boolean, fill: Color = Sb.colors.raised, size: Dp = 20.dp, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    RoundButton(
        label,
        {
            if (on) haptics.tick() else haptics.confirm()
            onToggle()
        },
        Modifier.semantics { toggleableState = ToggleableState(on) }, fill,
    ) { Heart(on, size = size, color = if (on) Mov.pink else Sb.colors.text) }
}

/** A day, as a date field of the web looks. */
@Composable
internal fun DateBox(label: String, day: LocalDate?, enabled: Boolean = true, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = day?.let(Dates::medium) ?: t("movies.log.when.unknownFull")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.5f }.tap(enabled, shape = RoundedCornerShape(14.dp), scale = 1f) { open = true }
            .background(Sb.colors.raised).heightIn(min = 48.dp).padding(horizontal = 14.dp).semantics { contentDescription = "$label: $text" },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).clearAndSetSemantics { }, style = Say.name.copy(fontSize = 16.sp), color = if (day == null) Sb.colors.muted else Sb.colors.text)
        Icon(Lucide.Calendar, null, Modifier.size(18.dp), tint = Sb.colors.text)
    }
    if (open) DayDialog(day, { open = false }) { it?.let(onPick) }
}

/** Whether labels side by side no longer fit on a phone at the text size of the user. */
internal val isLargeText: Boolean
    @Composable get() = LocalDensity.current.fontScale > 1.15f

/** A small mark of what a film already is to the user. */
@Composable
internal fun Badge(text: String, isAccent: Boolean) = Text(
    text, Modifier.background(if (isAccent) Sb.colors.accent.copy(alpha = 0.15f) else Sb.colors.background, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
    style = Sb.type.tiny.copy(lineHeight = 1.em, fontWeight = FontWeight.SemiBold), color = if (isAccent) Sb.colors.accent else Sb.colors.subtle, maxLines = 1,
)
