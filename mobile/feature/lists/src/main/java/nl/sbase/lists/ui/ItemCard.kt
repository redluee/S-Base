package nl.sbase.lists.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.Limits
import nl.sbase.lists.ListItem
import nl.sbase.lists.PriceEntry
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.Style
import nl.sbase.lists.Verdict
import nl.sbase.lists.domainOf
import nl.sbase.lists.formatPrice
import nl.sbase.lists.parsePage
import nl.sbase.lists.priceInputValue
import nl.sbase.lists.resolvePrice
import nl.sbase.lists.shownTitle

/** The open item, as long as it exists. */
@Composable
internal fun OpenItem(itemId: String, motion: CardMotion, origin: () -> Offset, onClosed: () -> Unit) {
    val here = LocalHere.current
    val item = here.index.item(itemId)
    val list = here.index.list(item?.listId)
    if (item == null || list == null) return LaunchedEffect(Unit) { onClosed() }
    BlockCard(item.shownTitle, motion, { here.ui.places[itemId]?.takeIf { !it.isEmpty }?.translate(-origin()) }, onClosed) { close -> ItemCard(item, list, close, Modifier.verticalScroll(rememberScrollState())) }
}

/** Everything about one item. What is changed is saved at once, so there is no button for that. */
@Composable
internal fun ItemCard(item: ListItem, list: SList, onClose: () -> Unit = {}, modifier: Modifier = Modifier) {
    val actions = LocalHere.current.actions
    val patch = { field: String, value: Any? -> actions.patch(Entity.ITEMS, item.id, field to value) }
    Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 16.dp, end = 12.dp).size(12.dp).background(list.tone, CircleShape))
            LineField(
                item.shownTitle, t("lists.card.title"), { patch("title", it) }, Modifier.weight(1f).padding(end = 4.dp),
                style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 28.sp, color = Sb.colors.text), fill = 0f, inset = 0.dp, pad = 8.dp, maxLines = 12,
            )
            SbIconButton(Lucide.X, t("lists.card.close"), onClose, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
        }
        when (list.kind) {
            Kind.WISHLIST -> WishHead(item, list)
            Kind.COLLECTION -> CollectionHead(item, list)
        }
        if (list.kind == Kind.WISHLIST) ImageField(Entity.ITEMS, item.id, item.imageUrl, item.shownTitle)
        if (list.kind != Kind.CHECKLIST) LinkField(Entity.ITEMS, item.id, item.url) { patch("url", it) }
        NotesField(item.note, { patch("note", it) })
        when (list.kind) {
            Kind.WISHLIST -> OptionsSection(item, list.tone)
            Kind.CHECKLIST -> Part(item)
            else -> {
                if (list.style == Style.LINKS) LinkTools(item)
                if (list.style == Style.LINKS || list.style == Style.PLAIN) Group(item)
            }
        }
        HeaderButton(t("app.delete"), {
            onClose()
            actions.remove(Entity.ITEMS, item.id)
        }, Modifier.align(Alignment.End), Lucide.Trash2, label = t("lists.row.delete", "title" to item.shownTitle))
    }
}

@Composable
private fun WishHead(item: ListItem, list: SList) {
    val actions = LocalHere.current.actions
    val groups = LocalHere.current.index.groupsOf(list.id)
    var bad by remember { mutableStateOf<PriceEntry.Bad?>(null) }
    val save = { min: String, max: String ->
        val price = resolvePrice(min, max)
        bad = price.bad
        if (price.bad == null && (price.min != item.priceCents || price.max != item.priceMaxCents)) {
            actions.patch(Entity.ITEMS, item.id, "priceCents" to price.min, "priceMaxCents" to price.max)
        }
    }
    if (groups.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        FieldLabel(t("lists.wishlist.person"), Modifier.padding(end = 4.dp))
        Chip(t("lists.wishlist.nobody"), item.groupId == null, { actions.setGroup(item.id, null) })
        for (group in groups) Chip(group.name, item.groupId == group.id, { actions.setGroup(item.id, group.id) })
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PriceField(
                priceInputValue(item.priceCents), t("lists.wishlist.price"), { save(it, priceInputValue(item.priceMaxCents)) }, Modifier.weight(1f), bad == PriceEntry.Bad.Min,
            )
            PriceField(
                priceInputValue(item.priceMaxCents), t("lists.wishlist.priceMax"), { save(priceInputValue(item.priceCents), it) }, Modifier.weight(1f), bad == PriceEntry.Bad.Max,
            )
        }
        if (bad != null) Text(t("lists.invalidPrice"), Modifier.padding(horizontal = 4.dp), style = Sb.type.small, color = Sb.colors.danger)
        item.options.firstOrNull { it.verdict == Verdict.CHOSEN }?.priceCents?.let {
            Text(t("lists.wishlist.followsChoice", "price" to formatPrice(it)), Modifier.padding(horizontal = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    val haptics = rememberHaptics()
    Pill(
        t(if (item.isDone) "lists.wishlist.reopen" else "lists.wishlist.markDone"),
        {
            haptics.confirm()
            if (item.isDone) actions.reopen(item.id) else actions.setStatus(item.id, Status.DONE)
        },
        icon = if (item.isDone) Lucide.RotateCcw else Lucide.Check,
    )
}

@Composable
private fun CollectionHead(item: ListItem, list: SList) {
    val actions = LocalHere.current.actions
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (list.style == Style.QUOTES || list.style == Style.STAGES) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FieldLabel(t("lists.collection.card.author"), strong = true)
            LineField(
                item.author.orEmpty(), t("lists.collection.card.author"), { actions.patch(Entity.ITEMS, item.id, "author" to it.ifEmpty { null }) }, Modifier.fillMaxWidth(),
                Limits.AUTHOR, t("lists.collection.card.authorPlaceholder"), mayBeEmpty = true, capitals = KeyboardCapitalization.Words,
            )
        }
        if (list.style == Style.STAGES || list.style == Style.PLAIN) {
            val shown = if (list.style == Style.PLAIN) listOf(Status.OPEN, Status.DONE) else Status.all
            val status = if (item.status in shown) item.status else Status.OPEN
            Tabs(shown.map { Tab(it, t("lists.status.$it")) }, status, { actions.setStatus(item.id, it) }, t("lists.collection.card.status"), fill = list.tone.copy(alpha = 0.22f))
        }
        if (list.style == Style.STAGES && item.status == Status.BUSY) PageField(item)
    }
}

internal class Tab(val value: String, val text: String, val count: Int? = null)

/** Equal parts next to each other, `collection/status-picker.tsx` and the tabs of `stages-view.tsx`. */
@Composable
internal fun Tabs(tabs: List<Tab>, selected: String, onSelect: (String) -> Unit, label: String, modifier: Modifier = Modifier, fill: Color = Sb.colors.text.copy(alpha = 0.12f)) {
    val haptics = rememberHaptics()
    val base = Sb.colors.text
    val quick = tween<Color>(150, easing = Motion.InOut)
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = label }.background(base.copy(alpha = 0.04f), RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tab in tabs) {
            val on = tab.value == selected
            val shape = RoundedCornerShape(10.dp)
            val back by animateColorAsState(if (on) fill else fill.copy(alpha = 0f), quick, label = "tab")
            val edge by animateColorAsState(base.copy(alpha = if (on) 0.15f else 0f), quick, label = "tabEdge")
            val ink by animateColorAsState(if (on) base else Sb.colors.muted, quick, label = "tabInk")
            val source = remember { MutableInteractionSource() }
            Row(
                Modifier.weight(1f).pressable(source).background(back, shape).border(1.dp, edge, shape).selectable(on, source, null, role = Role.Tab) {
                    if (!on) {
                        haptics.tick()
                        onSelect(tab.value)
                    }
                }.heightIn(min = 44.dp).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tab.text, Modifier.weight(1f, fill = false), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tab.count != null) Text(tab.count.toString(), style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = if (Sb.colors.isLight) Sb.colors.muted else ink.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun PageField(item: ListItem) {
    val actions = LocalHere.current.actions
    val save = { text: String -> parsePage(text).let { if (it != item.page) actions.patch(Entity.ITEMS, item.id, "page" to it) } }
    val draft = rememberDraft(item.page?.toString().orEmpty(), typing = false, save = save)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(t("lists.collection.card.page"), strong = true)
        PlainField(
            draft.text, { text -> draft.text = text.filter { it.isDigit() }.take(5) }, t("lists.collection.card.page"), Modifier.fillMaxWidth().saves(draft, save),
            t("lists.collection.card.pagePlaceholder"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
    }
}

@Composable
private fun LinkTools(item: ListItem) {
    val browse = rememberBrowse()
    val copy = rememberCopy()
    val url = item.url ?: return Text(t("lists.collection.links.noLinkHint"), style = Sb.type.text, color = Sb.colors.muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(t("lists.collection.links.openDomain", "domain" to (domainOf(url) ?: url)), { browse(url) }, icon = Lucide.ExternalLink)
        CopyButton(t("lists.collection.links.copyLink"), t("lists.collection.links.copyShort")) { copy(url) }
    }
}

@Composable
private fun Group(item: ListItem) {
    val here = LocalHere.current
    val groups = here.index.groupsOf(item.listId).ifEmpty { return }
    val current = item.groupId?.takeIf { here.index.group(it) != null }
    Column {
        FieldLabel(t("lists.collection.card.group"), strong = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(t("lists.collection.plain.ungrouped"), current == null, { here.actions.setGroup(item.id, null) })
            for (group in groups) Chip(group.name, current == group.id, { here.actions.setGroup(item.id, group.id) })
        }
    }
}

@Composable
private fun Part(item: ListItem) {
    val here = LocalHere.current
    val groups = here.index.groupsOf(item.listId).ifEmpty { return }
    Column {
        Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) { FieldLabel(t("lists.checklist.card.group")) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(t("lists.checklist.loose"), item.groupId == null, { here.actions.setGroup(item.id, null) })
            for (group in groups) Chip(group.name, item.groupId == group.id, { here.actions.setGroup(item.id, group.id) }, note = t("lists.schedule.${group.schedule}"))
        }
    }
}
