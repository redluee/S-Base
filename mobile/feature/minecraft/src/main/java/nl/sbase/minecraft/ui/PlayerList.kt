package nl.sbase.minecraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.ShieldOff
import com.composables.icons.lucide.UserMinus
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.minecraft.PlayerRef
import nl.sbase.minecraft.Players
import nl.sbase.minecraft.playtime

private enum class Ask { Kick, Ban }

/** Who is playing, who played before and who is banned. */
@Composable
internal fun PlayerList(slug: String, players: Players, full: Boolean, running: Boolean, room: PaddingValues, modifier: Modifier = Modifier) {
    val api = rememberApi()
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val online = rememberOnline()
    var asking by remember { mutableStateOf<Pair<Ask, PlayerRef>?>(null) }

    fun op(player: PlayerRef) = confirm(t("minecraft.players.opConfirm", "name" to player.name), t("minecraft.players.opHint"), t("minecraft.players.opAction"), danger = false) {
        actions.live { api.op(slug, player.uuid, true) }
    }
    fun unban(player: PlayerRef) = confirm(t("Unban this player?"), player.name, t("Unban"), danger = false) { actions.live { api.unban(slug, player.uuid) } }
    fun ban(player: PlayerRef) = MenuItem(t("Ban"), Lucide.Ban, danger = true, enabled = online) { asking = Ask.Ban to player }

    val earlier = players.earlier()
    LazyColumn(modifier.fillMaxWidth(), contentPadding = room, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (players.online.isEmpty()) item("nobody") {
            Text(t("No players online."), Modifier.padding(vertical = 20.dp).fillMaxWidth(), style = Sb.type.text, color = Sb.colors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        items(players.online, { "online-${it.playerUuid}" }) { player ->
            PlayerRow(
                player.ref, "${t("Total playtime")}: ${playtime(player.totalPlaytime)}", Modifier.animateItem(),
                if (!full) emptyList() else listOf(
                    MenuItem(t("minecraft.players.opAction"), Lucide.Shield, enabled = online) { op(player.ref) },
                    MenuItem(t("minecraft.app.deop"), Lucide.ShieldOff, enabled = online) { actions.live { api.op(slug, player.ref.uuid, false) } },
                    MenuItem(t("Kick"), Lucide.UserMinus, enabled = online) { asking = Ask.Kick to player.ref },
                    ban(player.ref),
                ),
            )
        }
        if (earlier.isNotEmpty()) item("history") { SectionTitle(t("History"), Modifier.padding(top = 14.dp).animateItem()) }
        items(earlier, { "history-${it.playerUuid}" }) { player ->
            PlayerRow(
                player.ref, "${playtime(player.totalPlaytime)} · ${t("Last seen")} ${stamp(player.lastSeen)}", Modifier.animateItem(),
                if (full) listOf(ban(player.ref)) else emptyList(), faded = true,
            )
        }
        if (players.banned.isNotEmpty()) item("banned") { SectionTitle("${t("Banned Players")} (${players.banned.size})", Modifier.padding(top = 14.dp).animateItem()) }
        items(players.banned, { "banned-${it.ref.uuid}" }) { player ->
            PlayerRow(
                player.ref, player.reason?.ifBlank { null } ?: t("Banned"), Modifier.animateItem(),
                if (full) listOf(MenuItem(t("Unban"), Lucide.ShieldCheck, enabled = online) { unban(player.ref) }) else emptyList(), faded = true,
            )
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
private fun PlayerRow(player: PlayerRef, detail: String, modifier: Modifier, menu: List<MenuItem>, faded: Boolean = false) = SbRow(
    player.name, modifier.graphicsLayer { alpha = if (faded) 0.75f else 1f }, detail,
    leading = {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Sb.colors.raised), contentAlignment = Alignment.Center) {
            Text(player.name.take(1).uppercase(), style = Sb.type.title, color = Sb.colors.muted)
            SbImage("https://mc-heads.net/avatar/${android.net.Uri.encode(player.name)}/64", null, Modifier.size(36.dp))
        }
    },
    trailing = { if (menu.isNotEmpty()) OverflowMenu(menu, "${t("Actions")}: ${player.name}") },
)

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
