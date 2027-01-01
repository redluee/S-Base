package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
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

/** Everything about one item. What is changed is saved at once, so there is no button for that. */
@Composable
fun ItemSheet(itemId: String, onClose: () -> Unit) {
    val here = LocalHere.current
    val item = here.index.item(itemId)
    val list = here.index.list(item?.listId)
    if (item == null || list == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    SbSheet(
        onClose = onClose,
        title = list.name,
        actions = { RemoveButton(item.shownTitle) { here.actions.remove(Entity.ITEMS, item.id) } },
    ) { ItemCard(item, list) }
}

@Composable
private fun RemoveButton(title: String, onClick: () -> Unit) =
    SbIconButton(Lucide.Trash2, t("lists.row.delete", "title" to title), onClick, tint = Sb.colors.muted, iconSize = 20.dp)

/** The content of [ItemSheet]. */
@Composable
fun ItemCard(item: ListItem, list: SList) {
    val here = LocalHere.current
    val actions = here.actions
    val patch = { field: String, value: Any? -> actions.patch(Entity.ITEMS, item.id, field to value) }
    val groups = here.index.groupsOf(list.id)
    val isQuote = list.style == Style.QUOTES
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LineField(item.shownTitle, t("lists.card.title"), { patch("title", it) }, wraps = true, style = if (isQuote) null else Sb.type.heading)
        when (list.kind) {
            Kind.WISHLIST -> WishFields(item, list)
            Kind.COLLECTION -> CollectionFields(item, list)
        }
        if (list.kind == Kind.WISHLIST) ImageField(Entity.ITEMS, item.id, item.imageUrl, item.shownTitle)
        if (list.kind != Kind.CHECKLIST) LinkField(Entity.ITEMS, item.id, item.url) { patch("url", it) }
        if (list.style == Style.LINKS) LinkTools(item)
        NotesField(item.note, { patch("note", it) })
        if (list.kind == Kind.WISHLIST) OptionsSection(item, list.tone)
        if (groups.isNotEmpty() && list.kind == Kind.CHECKLIST) {
            GroupChips(
                groups, item.groupId, t("lists.checklist.loose"), t("lists.checklist.card.group"), list.tone,
                { if (it.schedule == "always") it.name else "${it.name} · ${t("lists.schedule.${it.schedule}")}" },
            ) { actions.setGroup(item.id, it) }
        }
        if (groups.isNotEmpty() && (list.style == Style.PLAIN || list.style == Style.LINKS)) {
            GroupChips(groups, item.groupId, t("lists.collection.plain.ungrouped"), t("lists.collection.card.group"), list.tone) { actions.setGroup(item.id, it) }
        }
    }
}

@Composable
private fun WishFields(item: ListItem, list: SList) {
    val here = LocalHere.current
    val groups = here.index.groupsOf(list.id)
    var bad by remember { mutableStateOf<PriceEntry.Bad?>(null) }
    val save = { min: String, max: String ->
        val price = resolvePrice(min, max)
        bad = price.bad
        if (price.bad == null && (price.min != item.priceCents || price.max != item.priceMaxCents)) {
            here.actions.patch(Entity.ITEMS, item.id, "priceCents" to price.min, "priceMaxCents" to price.max)
        }
    }
    if (groups.isNotEmpty()) {
        GroupChips(groups, item.groupId, t("lists.wishlist.nobody"), t("lists.wishlist.person"), list.tone) { here.actions.setGroup(item.id, it) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val error = t("lists.invalidPrice")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PriceField(
                priceInputValue(item.priceCents), t("lists.wishlist.price"), { save(it, priceInputValue(item.priceMaxCents)) }, Modifier.weight(1f),
                error.takeIf { bad == PriceEntry.Bad.Min },
            )
            PriceField(
                priceInputValue(item.priceMaxCents), t("lists.wishlist.priceMax"), { save(priceInputValue(item.priceCents), it) }, Modifier.weight(1f),
                error.takeIf { bad == PriceEntry.Bad.Max },
            )
        }
        item.options.firstOrNull { it.verdict == Verdict.CHOSEN }?.priceCents?.let {
            Text(t("lists.wishlist.followsChoice", "price" to formatPrice(it)), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    DoneButton(item, t("lists.wishlist.markDone"))
}

@Composable
private fun DoneButton(item: ListItem, text: String) {
    val actions = LocalHere.current.actions
    val haptics = rememberHaptics()
    if (item.isDone) SbButton(t("lists.wishlist.reopen"), { actions.reopen(item.id) }, icon = Lucide.RotateCcw)
    else SbButton(text, {
        haptics.confirm()
        actions.setStatus(item.id, Status.DONE)
    }, icon = Lucide.Check)
}

@Composable
private fun CollectionFields(item: ListItem, list: SList) {
    val actions = LocalHere.current.actions
    if (list.style == Style.QUOTES || list.style == Style.STAGES) {
        LineField(
            item.author.orEmpty(), t("lists.collection.card.author"), { actions.patch(Entity.ITEMS, item.id, "author" to it.ifEmpty { null }) },
            max = Limits.AUTHOR, placeholder = t("lists.collection.card.authorPlaceholder"), mayBeEmpty = true, capitals = KeyboardCapitalization.Words,
        )
    }
    if (list.style == Style.STAGES || list.style == Style.PLAIN) {
        val shown = if (list.style == Style.PLAIN) listOf(Status.OPEN, Status.DONE) else Status.all
        val status = if (item.status in shown) item.status else Status.OPEN
        Segmented(shown.map { it to t("lists.status.$it") }, status, { if (it != item.status) actions.setStatus(item.id, it) })
    }
    if (list.style == Style.STAGES && item.status == Status.BUSY) PageField(item)
}

@Composable
private fun PageField(item: ListItem) {
    val actions = LocalHere.current.actions
    val focus = LocalFocusManager.current
    val save = { text: String -> parsePage(text).let { if (it != item.page) actions.patch(Entity.ITEMS, item.id, "page" to it) } }
    val draft = rememberDraft(item.page?.toString().orEmpty(), save = save)
    SbField(
        draft.text, { text -> draft.text = text.filter { it.isDigit() }.take(5) }, t("lists.collection.card.page"), Modifier.saves(draft, save),
        placeholder = t("lists.collection.card.pagePlaceholder"),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@Composable
private fun LinkTools(item: ListItem) {
    val browse = rememberBrowse()
    val copy = rememberCopy()
    val url = item.url
    if (url == null) return Text(t("lists.collection.links.noLinkHint"), style = Sb.type.small, color = Sb.colors.muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("lists.collection.links.openDomain", "domain" to (domainOf(url) ?: url)), { browse(url) }, icon = Lucide.ExternalLink, compact = true)
        SbButton(t("lists.collection.links.copyShort"), { copy(url) }, kind = ButtonKind.Outline, icon = Lucide.Copy, compact = true)
    }
}
