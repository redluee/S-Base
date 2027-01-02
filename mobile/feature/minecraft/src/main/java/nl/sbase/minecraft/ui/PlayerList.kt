package nl.sbase.minecraft.ui

import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.ColorFilter
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.ShieldOff
import com.composables.icons.lucide.UserMinus
import com.composables.icons.lucide.Users
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.PlayerRef
import nl.sbase.minecraft.Players
import nl.sbase.minecraft.playtime

private enum class Ask { Kick, Ban }

/** Who is playing, who played before and who is banned. Tap someone for everything that can be done, such as taking away operator rights. */
@Composable
internal fun PlayerList(slug: String, players: Players, count: Int, full: Boolean, modifier: Modifier = Modifier) {
    val api = rememberApi()
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val online = rememberOnline()
    var asking by remember { mutableStateOf<Pair<Ask, PlayerRef>?>(null) }

    fun op(player: PlayerRef) = confirm(t("minecraft.players.opConfirm", "name" to player.name), t("minecraft.players.opHint"), t("minecraft.players.opAction"), danger = false) {
        actions.live { api.op(slug, player.uuid, true) }
    }
    fun unban(player: PlayerRef) = confirm(t("Unban this player?"), player.name, t("Unban"), danger = false) { actions.live { api.unban(slug, player.uuid) } }

    val earlier = players.earlier()
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().height(PANEL_HEIGHT).clip(shape).background(Tw.zinc900).border(1.dp, Mc.edge, shape)) {
        PanelHead(Lucide.Users, t("Players"), "$count ${t("Online").lowercase()}")
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (players.online.isEmpty()) item("nobody") {
                Text(t("No players online."), Modifier.fillMaxWidth().padding(16.dp), style = Sb.type.text, color = Tw.zinc400, textAlign = TextAlign.Center)
            }
            items(players.online, { "online-${it.playerUuid}" }) { player ->
                val ref = player.ref
                PlayerRow(
                    ref, "${playtime(player.totalPlaytime)} ${t("Total playtime")}", 700, Tw.zinc200,
                    menu = if (!full) emptyList() else listOf(
                        MenuItem(t("minecraft.players.opAction"), Lucide.Shield, enabled = online) { op(ref) },
                        MenuItem(t("minecraft.app.deop"), Lucide.ShieldOff, enabled = online) { actions.live { api.op(slug, ref.uuid, false) } },
                        MenuItem(t("Kick"), Lucide.UserMinus, enabled = online) { asking = Ask.Kick to ref },
                        MenuItem(t("Ban"), Lucide.Ban, danger = true, enabled = online) { asking = Ask.Ban to ref },
                    ),
                ) {
                    if (full) {
                        Act(Lucide.Shield, t("minecraft.players.opAction"), ref, Tw.sky400, online) { op(ref) }
                        Act(Lucide.UserMinus, t("Kick"), ref, Tw.amber400, online) { asking = Ask.Kick to ref }
                        Act(Lucide.Ban, t("Ban"), ref, Tw.red400, online) { asking = Ask.Ban to ref }
                    }
                }
            }
            if (earlier.isNotEmpty()) item("history") { Text(t("History"), Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp).semantics { heading() }, style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Tw.zinc400) }
            items(earlier, { "history-${it.playerUuid}" }) { player ->
                PlayerRow(player.ref, "${playtime(player.totalPlaytime)} • ${t("Last seen")} ${stamp(player.lastSeen)}", 600, Tw.zinc300, grey = true) {
                    if (full) Act(Lucide.Ban, t("Ban"), player.ref, Tw.red400, online) { asking = Ask.Ban to player.ref }
                }
            }
            if (players.banned.isNotEmpty()) item("banned") {
                Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Icon(Lucide.Ban, null, Modifier.size(12.dp), tint = Tw.red400)
                    Text("${t("Banned Players")} (${players.banned.size})", Modifier.semantics { heading() }, style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Tw.red400)
                }
            }
            items(players.banned, { "banned-${it.ref.uuid}" }) { player ->
                val around = RoundedCornerShape(10.dp)
                PlayerRow(
                    player.ref, player.reason?.ifBlank { null } ?: t("Banned"), 600, Mc.red200, Modifier.clip(around).background(Mc.red950.copy(alpha = 0.2f)).border(1.dp, Tw.red500.copy(alpha = 0.2f), around),
                    Tw.red300.copy(alpha = 0.9f), grey = true,
                ) {
                    if (full) Row(
                        Modifier.graphicsLayer { alpha = if (online) 1f else 0.5f }.tap(online, scale = 1f) { unban(player.ref) }.semantics { contentDescription = "${t("Unban")}: ${player.ref.name}" }
                            .heightIn(min = 44.dp).padding(horizontal = 10.dp),
                        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.ShieldCheck, null, Modifier.size(14.dp), tint = Tw.emerald400)
                        Text(t("Unban"), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Tw.emerald400)
                    }
                }
            }
        }
    }

    asking?.let { (what, player) ->
        val title = if (what == Ask.Kick) t("minecraft.players.kickConfirm", "name" to player.name) else t("Ban this player?") + " (${player.name})"
        TextDialog(
            title, t("minecraft.app.reason"), t(if (what == Ask.Kick) "Kick" else "Ban"), { asking = null },
            text = if (what == Ask.Kick) t("minecraft.players.kickHint") else null, required = false, max = 200, danger = what == Ask.Ban,
        ) { reason -> actions.live { if (what == Ask.Kick) api.kick(slug, player.uuid, reason) else api.ban(slug, player.uuid, reason) } }
    }
}

@Composable
private fun Act(icon: ImageVector, label: String, player: PlayerRef, color: Color, enabled: Boolean, onTap: () -> Unit) =
    SbIconButton(icon, "$label: ${player.name}", onTap, tint = color, enabled = enabled, size = 44.dp, iconSize = 16.dp)

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun PlayerRow(
    player: PlayerRef,
    detail: String,
    weight: Int,
    color: Color,
    modifier: Modifier = Modifier,
    quiet: Color = Tw.zinc400,
    grey: Boolean = false,
    menu: List<MenuItem> = emptyList(),
    actions: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().then(if (menu.isEmpty()) Modifier else Modifier.tap(label = t("Actions"), scale = 1f) { open = true }), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(4.dp)).background(Tw.zinc800), Alignment.Center) {
                    Text(player.name.take(1).uppercase(), style = Sb.type.text, color = Tw.zinc500)
                    SbImage("https://mc-heads.net/avatar/${Uri.encode(player.name)}/64", null, Modifier.size(32.dp).then(if (grey) Modifier.saturationOff() else Modifier))
                }
                Column(Modifier.weight(1f)) {
                    Text(player.name, style = Sb.type.text.copy(fontWeight = FontWeight(weight)), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail, style = Sb.type.small, color = quiet)
                }
            }
            SbMenu(open, { open = false }, menu)
        }
        Row { actions() }
    }
}

/** `grayscale` */
private fun Modifier.saturationOff() = drawWithCache {
    val paint = Paint().apply { colorFilter = grey }
    onDrawWithContent {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), paint)
            drawContent()
            canvas.restore()
        }
    }
}

/** A question with one field. */
@Composable
internal fun TextDialog(
    title: String,
    label: String,
    button: String,
    onClose: () -> Unit,
    text: String? = null,
    start: String = "",
    required: Boolean = true,
    max: Int = 200,
    danger: Boolean = false,
    onDone: (String) -> Unit,
) {
    var value by remember { mutableStateOf(start) }
    val done = {
        if (!required || value.isNotBlank()) {
            onClose()
            onDone(value.trim())
        }
    }
    SbDialog(title, button, onClose, danger = danger, onConfirm = done, content = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (text != null) Text(text, style = Sb.type.text)
            SbField(
                value, { value = it.take(max) }, label,
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { done() },
            )
        }
    })
}
