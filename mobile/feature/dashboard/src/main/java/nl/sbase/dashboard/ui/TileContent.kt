package nl.sbase.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.dashboard.CashflowGlance
import nl.sbase.dashboard.FinanceGlance
import nl.sbase.dashboard.Glance
import nl.sbase.dashboard.ListsGlance
import nl.sbase.dashboard.MinecraftGlance
import nl.sbase.dashboard.MinorGlance
import nl.sbase.dashboard.MoviesGlance
import nl.sbase.dashboard.PhotosGlance
import nl.sbase.dashboard.PulseGlance
import nl.sbase.dashboard.RecipesGlance
import nl.sbase.dashboard.ResumeGlance
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.plural
import nl.sbase.dashboard.signedMoney
import nl.sbase.todo.todoColor
import nl.sbase.todo.todoIcon

/** What a tile says for its module. The title is always there; everything here is optional. */
internal class TileContent(
    val value: AnnotatedString? = null,
    val caption: AnnotatedString? = null,
    /** The value is words that may take two lines instead of a figure. */
    val isText: Boolean = false,
    /** Beside the text on wide tiles, above it on large ones. */
    val visual: (@Composable () -> Unit)? = null,
    /** In the lower right corner of a small tile. */
    val mini: (@Composable () -> Unit)? = null,
    /** A dot before the value: whether something is on. */
    val status: Boolean? = null,
    /** Money tiles draw their chart at every size, and may show nothing but that. */
    val chart: (@Composable () -> Unit)? = null,
    /** Sticks out of the lower right corner of the tile. */
    val corner: (@Composable BoxScope.() -> Unit)? = null,
)

private fun text(value: String) = AnnotatedString(value)

/** Money with the cents set smaller, so the figure reads at a glance and still shows every cent. */
private fun money(cents: Long, muted: Color) = buildAnnotatedString {
    val whole = Numbers.euro(cents)
    append(whole.substringBeforeLast(','))
    withStyle(SpanStyle(fontSize = 0.65.em, color = muted)) { append("," + whole.substringAfterLast(',')) }
}

@Composable
internal fun tileContent(glance: Glance?, look: TileLook, color: Color): TileContent? {
    val size = look.size
    val large = size == TileSize.Large
    return when (glance) {
        is FinanceGlance -> finance(glance, color)
        is CashflowGlance -> cashflow(glance, color)
        is ListsGlance -> lists(glance, size)
        is MoviesGlance -> {
            val year = text(t("dashboard.movies.year", "count" to glance.watchedThisYear))
            if (glance.watchlist == 0) TileContent(text(t("dashboard.movies.empty")), year)
            else TileContent(
                text(plural("dashboard.movies.watchlist", glance.watchlist)), text(t("dashboard.movies.onWatchlist")),
                visual = { PosterFan(glance.posters, if (large) 5 else 4, if (large) 160.dp else 112.dp, color) },
            )
        }
        is PhotosGlance -> photos(glance, size)
        is RecipesGlance -> recipes(glance, size)
        is MinorGlance -> minor(glance, color)
        is MinecraftGlance -> minecraft(glance, large, color)
        is ResumeGlance -> {
            // A small tile only has room for the paper next to short words.
            val corner: (@Composable BoxScope.() -> Unit)? =
                if (size == TileSize.Small && !look.roomy && glance.latest != null) null else ({ PagePeek(color, Modifier.align(Alignment.BottomEnd).offset((-16).dp, 40.dp)) })
            val updated = Dates.day(glance.latest?.updatedAt)?.let(DAY_AND_MONTH::format)
            if (glance.latest == null) TileContent(text(t("dashboard.resume.none")), corner = corner)
            else TileContent(
                text(plural("dashboard.resume.count", glance.count)), updated?.let { text(t("dashboard.resume.updated", "date" to it)) }, corner = corner,
                mini = { },
            )
        }
        is PulseGlance -> {
            val days = (glance.uptimeSeconds / 86_400).toInt()
            TileContent(
                text(if (days > 0) plural("dashboard.pulse.up.days", days) else t("dashboard.pulse.up.hours", "count" to glance.uptimeSeconds / 3600)),
                text(t("dashboard.pulse.uptime")),
                visual = {
                    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                        Meter(t("dashboard.pulse.load"), glance.loadPercent, color)
                        Meter(t("dashboard.pulse.memory"), glance.memoryPercent, color)
                        if (large) Text(plural("dashboard.pulse.users", glance.totalUsers), style = Sb.type.small, color = Sb.colors.muted)
                    }
                },
            )
        }
        else -> null
    }
}

@Composable
private fun finance(data: FinanceGlance, color: Color): TileContent {
    val total = data.totalCents ?: return TileContent(text(t("dashboard.finance.empty")), text(t("dashboard.finance.emptyHint")))
    return TileContent(
        money(total, Sb.colors.muted),
        text(data.changeCents?.let { t("dashboard.finance.change", "amount" to signedMoney(it)) } ?: t("dashboard.finance.total")),
        chart = if (data.history.size < 2) null else ({ TrendLine(data.history, t("dashboard.finance.chart"), color) }),
    )
}

@Composable
private fun cashflow(data: CashflowGlance, color: Color): TileContent {
    val settled = data.openCount == 0
    val danger = Sb.colors.danger
    return TileContent(
        money(Math.round((if (settled) data.paidTotal else data.openTotal) * 100), Sb.colors.muted),
        if (settled) text(t("dashboard.cashflow.chartCaption")) else buildAnnotatedString {
            val isOverdue = data.overdueCount > 0
            append(plural("dashboard.cashflow.open", data.openCount) + if (isOverdue) " · " else "")
            if (isOverdue) withStyle(SpanStyle(danger)) { append(t("dashboard.cashflow.overdue", "count" to data.overdueCount)) }
        },
        chart = if (data.months.isEmpty()) null else ({ Bars(data.months.map { it.paid }, t("dashboard.cashflow.chart"), color) }),
    )
}

/** Short lines under each other, spread over the height there is. */
@Composable
private fun Lines(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) { content() }

@Composable
private fun Line(name: String, detail: String?, muted: Boolean = false, leading: (@Composable () -> Unit)? = null) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        leading?.invoke()
        Text(
            name, Modifier.weight(1f), style = Sb.type.text.copy(lineHeight = 20.sp), color = if (muted) Sb.colors.muted else Sb.colors.text, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail != null) Text(
            detail, style = if (muted) Sb.type.text.copy(lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum") else Sb.type.small.copy(fontFeatureSettings = "tnum"),
            color = if (muted) Sb.colors.text else Sb.colors.muted, maxLines = 1,
        )
    }

private fun lists(data: ListsGlance, size: TileSize): TileContent {
    if (data.total == 0) return TileContent(text(t("dashboard.lists.empty")), text(t("dashboard.lists.emptyHint")))
    return TileContent(
        text(plural("dashboard.lists.total", data.total)),
        data.lists.firstOrNull()?.takeIf { size == TileSize.Small }?.let { text(it.name) },
        visual = {
            Lines {
                for (list in data.lists.take(if (size == TileSize.Large) 5 else 4)) {
                    Line(list.name, list.count.toString()) { Icon(todoIcon(list.icon), null, Modifier.size(16.dp), tint = todoColor(list.color)) }
                }
            }
        },
    )
}

private fun photos(data: PhotosGlance, size: TileSize): TileContent {
    if (data.assets == 0) return TileContent(text(t("dashboard.photos.empty")), text(t("dashboard.photos.emptyHint")))
    val latest = data.latest
    val title = latest?.title?.ifBlank { null } ?: t("dashboard.photos.moment")
    fun cover(variant: String, modifier: Modifier): (@Composable () -> Unit)? = latest?.coverId?.let { id ->
        { SbImage("/api/photos/assets/$id/file/$variant", title, modifier.clip(RoundedCornerShape(10.dp))) }
    }
    return TileContent(
        text(plural("dashboard.photos.count", data.assets)),
        latest?.let { text(if (size == TileSize.Small) title else "$title · ${plural("dashboard.photos.count", it.count)}") },
        visual = if (size == TileSize.Large) cover("screen", Modifier.fillMaxSize()) else cover("thumb", Modifier.fillMaxWidth().height(112.dp)),
        mini = cover("thumb", Modifier.size(44.dp)),
    )
}

private fun recipes(data: RecipesGlance, size: TileSize): TileContent {
    val suggestion = data.suggestion
        ?: return TileContent(text(plural("dashboard.recipes.count", data.recipes)), text(plural("dashboard.recipes.wines", data.wines)))
    val details = listOfNotNull(
        suggestion.kitchen?.ifBlank { null }, suggestion.cookingTime?.takeIf { it > 0 }?.let { t("dashboard.recipes.minutes", "count" to it) },
    ).joinToString(" · ")
    return TileContent(
        text(suggestion.name), text(t("dashboard.recipes.try") + if (size == TileSize.Small || details.isEmpty()) "" else " $details"), isText = true,
        visual = {
            Lines {
                Line(t("dashboard.recipes.toTry"), data.toTry.toString(), muted = true)
                Line(t("dashboard.recipes.recipes"), data.recipes.toString(), muted = true)
                Line(t("dashboard.recipes.wineCount"), data.wines.toString(), muted = true)
            }
        },
    )
}

private fun minor(data: MinorGlance, color: Color): TileContent {
    val sprint = data.sprint ?: return TileContent(text(t("dashboard.minor.none")), text(t("dashboard.minor.noneHint")))
    val days = data.daysUntilShowAndGrow?.takeIf { it >= 0 }
    val label = t("dashboard.minor.progress", "percent" to (data.progress * 100).roundToInt())
    return TileContent(
        text(if (days == null) t("dashboard.minor.done") else if (days == 0) t("dashboard.minor.today") else plural("dashboard.minor.days", days)),
        text(if (days == null) sprint.name else t("dashboard.minor.until")),
        visual = {
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.End), Alignment.CenterVertically) {
                Text(
                    sprint.name, Modifier.weight(1f, fill = false), style = Sb.type.text.copy(lineHeight = 20.sp), color = Sb.colors.muted, textAlign = TextAlign.End, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Ring(data.progress, 80.dp, label, color)
            }
        },
        mini = { Ring(data.progress, 44.dp, label, color) },
    )
}

private fun minecraft(data: MinecraftGlance, large: Boolean, color: Color): TileContent {
    if (data.servers.isEmpty()) return TileContent(text(t("dashboard.minecraft.none")))
    val online = data.servers.filter { it.online }
    return TileContent(
        text(
            when (online.size) {
                0 -> t("dashboard.minecraft.offline")
                1 -> t("dashboard.minecraft.online")
                else -> t("dashboard.minecraft.onlineMany", "count" to online.size)
            },
        ),
        text(if (online.isEmpty()) plural("dashboard.minecraft.servers", data.servers.size) else plural("dashboard.minecraft.players", online.sumOf { it.players })),
        status = online.isNotEmpty(),
        visual = {
            Lines {
                for (server in data.servers.take(if (large) 6 else 3)) {
                    Line(server.name, if (server.online) plural("dashboard.minecraft.players", server.players) else null, muted = !server.online) {
                        StatusDot(server.online, color)
                    }
                }
            }
        },
    )
}
