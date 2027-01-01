package nl.sbase.lists.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.ListItem
import nl.sbase.lists.ListOption
import nl.sbase.lists.Limits
import nl.sbase.lists.OptionLook
import nl.sbase.lists.Verdict
import nl.sbase.lists.domainOf
import nl.sbase.lists.optionLook
import nl.sbase.lists.orderOptions
import nl.sbase.lists.parseWishInput
import nl.sbase.lists.priceInputValue
import nl.sbase.lists.resolvePrice
import nl.sbase.lists.shownTitle

/** Variants of a wish next to each other. Choosing one lifts it out and dims the rest. */
@Composable
fun OptionsSection(item: ListItem, color: Color) {
    val here = LocalHere.current
    val options = orderOptions(here.index.optionsOf(item.id))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("lists.wishlist.optionsTitle") + if (options.isEmpty()) "" else " (${options.size})", style = Sb.type.title)
        Text(t("lists.wishlist.optionsHint"), style = Sb.type.small, color = Sb.colors.muted)
        LazyRow(
            state = rememberLazyListState(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp, horizontal = 2.dp),
        ) {
            items(options, key = { it.id }, contentType = { "option" }) { OptionCard(it, options, color, Modifier.animateItem()) }
            item("add") { AddOption(item.id, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun OptionCard(option: ListOption, all: List<ListOption>, color: Color, modifier: Modifier) {
    val actions = LocalHere.current.actions
    val haptics = rememberHaptics()
    val look = optionLook(option, all)
    val strength by animateFloatAsState(if (look == OptionLook.Dimmed || look == OptionLook.Rejected) 0.55f else 1f, label = "option")
    var open by rememberSaveable { mutableStateOf(false) }
    var bad by remember { mutableStateOf(false) }
    val set = { verdict: String ->
        if (verdict == Verdict.CHOSEN) haptics.confirm() else haptics.tick()
        actions.patch(Entity.OPTIONS, option.id, "verdict" to verdict)
    }
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Column(
        modifier.width(272.dp).graphicsLayer { alpha = strength }.clip(shape)
            .background(if (look == OptionLook.Chosen) color.copy(alpha = 0.1f) else Sb.colors.inset)
            .border(if (look == OptionLook.Chosen) 2.dp else 1.dp, if (look == OptionLook.Chosen) color else Sb.colors.line, shape)
            .animateContentSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (option.imageUrl != null && !open) {
            SbImage(option.imageUrl, option.shownTitle, Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(10.dp)).background(Sb.colors.raised))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (look == OptionLook.Chosen) Icon(Lucide.Check, t("lists.wishlist.chosen"), Modifier.size(18.dp), tint = color)
            Text(
                option.shownTitle, Modifier.weight(1f), style = Sb.type.title, maxLines = 3, overflow = TextOverflow.Ellipsis,
                textDecoration = if (look == OptionLook.Rejected) TextDecoration.LineThrough else null,
            )
            SbIconButton(
                Lucide.Trash2, t("lists.wishlist.optionDelete", "title" to option.shownTitle), { actions.remove(Entity.OPTIONS, option.id) },
                tint = Sb.colors.muted, iconSize = 18.dp,
            )
        }
        PriceField(
            priceInputValue(option.priceCents), t("lists.wishlist.price"), { text ->
                val price = resolvePrice(text, "")
                bad = price.bad != null
                if (!bad && price.min != option.priceCents) actions.patch(Entity.OPTIONS, option.id, "priceCents" to price.min)
            },
            error = if (bad) t("lists.invalidPrice") else null,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (look) {
                OptionLook.Chosen -> Choice(t("lists.wishlist.unchoose"), Lucide.Undo2, Modifier.weight(1f)) { set(Verdict.OPEN) }
                OptionLook.Rejected -> Choice(t("lists.wishlist.restore"), Lucide.Undo2, Modifier.weight(1f)) { set(Verdict.OPEN) }
                else -> {
                    Choice(t("lists.wishlist.choose"), Lucide.Check, Modifier.weight(1f), color) { set(Verdict.CHOSEN) }
                    Choice(t("lists.wishlist.reject"), Lucide.Ban, Modifier.weight(1f)) { set(Verdict.REJECTED) }
                }
            }
        }
        val turn by animateFloatAsState(if (open) 180f else 0f, label = "details")
        val facts = listOfNotNull(t("lists.wishlist.details"), domainOf(option.url), t("lists.wishlist.hasNote").takeIf { option.note.isNotBlank() })
        Row(
            Modifier.fillMaxWidth().tap { open = !open }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
            Text(facts.joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (open) {
            LineField(option.shownTitle, t("lists.wishlist.optionTitle"), { actions.patch(Entity.OPTIONS, option.id, "title" to it) }, wraps = true)
            LinkField(Entity.OPTIONS, option.id, option.url) { actions.patch(Entity.OPTIONS, option.id, "url" to it) }
            NotesField(option.note, { actions.patch(Entity.OPTIONS, option.id, "note" to it) }, t("lists.wishlist.optionNote"))
            ImageField(Entity.OPTIONS, option.id, option.imageUrl, option.shownTitle)
        }
    }
}

@Composable
private fun Choice(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, color: Color? = null, onClick: () -> Unit) {
    val ink = if (color != null) Sb.colors.onAccent else Sb.colors.text
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    Row(
        modifier.tap(shape = shape, onTap = onClick).background(color ?: Sb.colors.raised, shape).heightIn(min = 48.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = ink)
        Text(text, style = Sb.type.label, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddOption(itemId: String, modifier: Modifier) {
    val actions = LocalHere.current.actions
    var text by rememberSaveable { mutableStateOf("") }
    val submit = {
        val input = parseWishInput(text)
        if (input.title.isNotBlank()) {
            actions.createOption(itemId, input)
            text = ""
        }
    }
    Column(
        modifier.width(272.dp).border(1.dp, Sb.colors.line, RoundedCornerShape(Sb.colors.cardRadius)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SbField(
            text, { text = it.take(Limits.TITLE) }, t("lists.wishlist.optionAdd"), placeholder = t("lists.wishlist.optionPlaceholder"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { submit() }),
        )
        SbButton(t("lists.wishlist.optionAdd"), submit, Modifier.fillMaxWidth(), icon = Lucide.Plus, enabled = text.isNotBlank())
    }
}
