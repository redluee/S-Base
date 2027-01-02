package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.pressable
import nl.sbase.lists.SList
import nl.sbase.lists.Style
import nl.sbase.lists.TilePreview
import nl.sbase.lists.shownTitle
import nl.sbase.lists.tilePreview

/** `home/tile.tsx`; with an [edge] the ring around it is thicker. */
@Composable
internal fun Tile(list: SList, edge: Float, source: MutableInteractionSource) {
    val here = LocalHere.current
    val preview = remember(here.index, list, here.day) { tilePreview(here.index, list, here.day) }
    val shape = RoundedCornerShape(CardRadius)
    Column(
        Modifier.pressable(source, 0.98f).fillMaxWidth().background(Sb.colors.surface, shape)
            .then(if (edge > 0) Modifier.border(2.dp, Sb.colors.text.copy(alpha = edge), shape) else Modifier.ring(shape)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryTile(list.icon, list.tone)
            Text(list.name, Modifier.weight(1f), style = RowTitle.copy(fontWeight = FontWeight.Medium))
        }
        when (preview) {
            is TilePreview.Wishes -> if (preview.open == 0) Quiet(t("lists.tile.wishes.empty")) else Count(t("lists.tile.wishes.open", "count" to preview.open), list.tone)
            is TilePreview.Checks -> Checks(preview, list.tone)
            is TilePreview.Items -> Items(preview, list.tone)
        }
    }
}

@Composable
private fun Quiet(text: String, maxLines: Int = Int.MAX_VALUE) = Text(text, style = Sb.type.small, color = Sb.colors.muted, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun Count(text: String, color: Color) =
    Text(text, style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 22.5.sp, fontFeatureSettings = "tnum"), color = color)

@Composable
private fun Checks(preview: TilePreview.Checks, color: Color) {
    val progress = preview.progress
    if (progress.total == 0) return Quiet(t("lists.tile.check.empty"))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ScoreRing(progress, color, 48.dp, 4.36.dp) {
            if (progress.isComplete) Icon(BoldCheck, null, Modifier.size(20.dp), tint = color)
            else Text("${progress.done}/${progress.total}", style = Sb.type.tiny.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = Sb.colors.text)
        }
        val next = preview.next
        if (next == null) Quiet(t("lists.tile.check.done"))
        else Column(Modifier.weight(1f)) {
            Quiet(t("lists.tile.check.next"), 1)
            Text(next.title, style = Sb.type.text.copy(lineHeight = 1.375.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Items(preview: TilePreview.Items, color: Color) {
    val quote = preview.quote
    val busy = preview.style == Style.STAGES && preview.busy.isNotEmpty()
    when {
        preview.style == Style.QUOTES && quote == null -> Quiet(t("lists.tile.quotes.empty"))
        quote != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("“", style = DisplayText.copy(fontSize = 30.sp, lineHeight = 30.sp), color = color)
            Text(quote.title, style = Sb.type.text.copy(lineHeight = 1.375.em), maxLines = 4, overflow = TextOverflow.Ellipsis)
            quote.author?.let { Quiet(it) }
        }
        preview.count == 0 && !busy -> Quiet(t("lists.tile.collection.empty"))
        else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Count(if (busy) t("lists.tile.stages.busy", "count" to preview.busy.size) else t("lists.tile.collection.count", "count" to preview.count), color)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { for (item in (if (busy) preview.busy else preview.first).take(3)) Quiet(item.shownTitle, 1) }
        }
    }
}
