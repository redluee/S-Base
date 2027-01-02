package nl.sbase.movies

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.BookmarkX
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import kotlin.Unit
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** What can be done with a tip. */
internal class TipChoices(val isSaved: Boolean, val open: () -> Unit, val save: () -> Unit, val seen: () -> Unit, val dismiss: () -> Unit)

/** The choices of a tip that the web keeps for the page of the film, behind a long press. */
@Composable
private fun TipMenu(open: Boolean, choices: TipChoices, onClose: () -> Unit) = SbMenu(open, onClose, listOf(
    MenuItem(t(if (choices.isSaved) "movies.change.offWatchlist" else "movies.voorJou.addWatchlist"), if (choices.isSaved) Lucide.BookmarkX else Lucide.Bookmark, onClick = choices.save),
    MenuItem(t("movies.log.eyebrow"), Lucide.Check, onClick = choices.seen),
    MenuItem(t("movies.detail.dismiss"), Lucide.EyeOff, onClick = choices.dismiss),
))

/** `RecRow` */
@Composable
internal fun TipRow(tip: Tip, choices: TipChoices) {
    val haptics = rememberHaptics()
    var menu by remember { mutableStateOf(false) }
    val film = tip.movie
    SwipeFilm(
        toRight = Swipe(t(if (choices.isSaved) "movies.change.offWatchlist" else "movies.voorJou.watchlist"), Sb.colors.accent, Sb.colors.onAccent, choices.save),
        toLeft = Swipe(t("movies.detail.dismiss"), Sb.colors.danger, FinColors.dangerInk, choices.dismiss),
    ) {
        Row(
            Modifier.fillMaxWidth().tap(
                shape = RoundedCornerShape(24.dp),
                onLongPress = {
                    haptics.lift()
                    menu = true
                },
                onTap = choices.open,
            ).background(Sb.colors.surface).padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            FilmArt(film, Modifier.size(60.dp, 84.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(film.title, style = Say.name.copy(lineHeight = 1.25.em), maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(Rules.fullMeta(film, director = false), style = Say.tiny, color = Sb.colors.muted)
                if (choices.isSaved) Badge(t("movies.voorJou.onWatchlist"), true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                Text("${tip.match.percent}%", style = Say.stat, maxLines = 1)
                Micro(t("movies.match"))
            }
        }
        TipMenu(menu, choices) { menu = false }
    }
}

/** `voor-jou-hero.tsx` */
@Composable
internal fun Hero(tip: Tip, cold: Boolean, visit: Visit, choices: TipChoices) {
    val film = tip.movie
    val ink = Mov.ink(film.tconst)
    val haptics = rememberHaptics()
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).combinedClickable(
            remember { MutableInteractionSource() }, null,
            onLongClick = {
                haptics.lift()
                menu = true
            },
            onClick = choices.open,
        ).background(Sb.colors.surface),
    ) {
        Disc(ink.copy(alpha = 0.12f), 300.dp, Alignment.TopEnd, 120.dp, (-110).dp)
        Disc(ink.copy(alpha = 0.07f), 130.dp, Alignment.BottomEnd, (-24).dp, 50.dp, 28.dp, 18f)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                FilmArt(film, Modifier.size(104.dp, 148.dp).clip(RoundedCornerShape(16.dp)), "w780")
                Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Eyebrow(t(if (cold) "movies.voorJou.topPick" else "movies.voorJou.topMatch"))
                    CountUp(tip.match.percent, visit)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(film.title, style = Say.page.copy(lineHeight = 1.1.em, letterSpacing = 0.em), color = FinColors.strong)
                Text(Rules.fullMeta(film), style = Sb.type.small, color = Sb.colors.muted)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SbButton(
                        t(if (choices.isSaved) "movies.voorJou.onWatchlist" else "movies.voorJou.watchlist"),
                        {
                            haptics.tick()
                            choices.save()
                        },
                        Modifier.weight(if (isLargeText) 1.5f else 1f), if (choices.isSaved) ButtonKind.Primary else ButtonKind.Default,
                        if (isLargeText) null else if (choices.isSaved) Glyphs.check else Glyphs.add,
                    )
                    SbButton(t("movies.voorJou.details"), choices.open, Modifier.weight(1f))
                }
            }
        }
        TipMenu(menu, choices) { menu = false }
    }
}

/** `useCountUp`: from zero on every visit, and not again when the card scrolls back into view. */
@Composable
private fun CountUp(percent: Int, visit: Visit) {
    val calm = Sb.reducedMotion
    val value = remember(percent, visit) { Animatable(if (calm || visit.hasCounted) percent.toFloat() else 0f) }
    LaunchedEffect(value) {
        visit.hasCounted = true
        value.animateTo(percent.toFloat(), tween(1_200, easing = { part -> 1 - (1 - part) * (1 - part) * (1 - part) }))
    }
    val name = t("movies.matchRing.label", "percent" to percent)
    Text(
        buildAnnotatedString {
            append(value.value.roundToInt().toString())
            withStyle(SpanStyle(fontSize = 28.sp, letterSpacing = 0.sp)) { append("%") }
        },
        Modifier.clearAndSetSemantics { contentDescription = name },
        style = Say.stat.copy(fontSize = 60.sp, lineHeight = 1.em, letterSpacing = (-0.03).em), color = Sb.colors.accent, maxLines = 1, softWrap = false,
    )
}

@Composable
internal fun ColdStart(onStart: () -> Unit) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Sb.colors.surface)) {
    Disc(Sb.colors.accent.copy(alpha = 0.1f), 192.dp, Alignment.TopEnd, 64.dp, (-80).dp)
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("movies.voorJou.cold.title"), style = Say.amount, color = FinColors.strong)
        Text(t("movies.voorJou.cold.body"), style = Sb.type.text, color = Sb.colors.subtle)
        SbButton(t("movies.voorJou.cold.action"), onStart, Modifier.padding(top = 10.dp), ButtonKind.Primary)
    }
}
