package nl.sbase.lists.ui

import nl.sbase.core.ui.Accents
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Limits
import nl.sbase.lists.ListItem
import nl.sbase.lists.ListOption
import nl.sbase.lists.OptionLook
import nl.sbase.lists.Verdict
import nl.sbase.lists.domainOf
import nl.sbase.lists.optionLook
import nl.sbase.lists.orderOptions
import nl.sbase.lists.parseWishInput
import nl.sbase.lists.priceInputValue
import nl.sbase.lists.resolvePrice
import nl.sbase.lists.shownTitle

private val WIDTH = 252.dp
private const val SLIDE = 380

/** Variants of a wish next to each other. Choosing one brings it to the front and dims the rest. */
@Composable
internal fun OptionsSection(item: ListItem, color: Color) {
    val here = LocalHere.current
    val options = orderOptions(here.index.optionsOf(item.id))
    val calm = Sb.reducedMotion
    Column {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FieldLabel(t("lists.wishlist.optionsTitle"), Modifier.semantics { heading() })
            if (options.isNotEmpty()) Text(options.size.toString(), style = Sb.type.small, color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.6f))
        }
        Text(t("lists.wishlist.optionsHint"), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp), style = Sb.type.small, color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.8f))
        val state = rememberLazyListState()
        LazyRow(
            Modifier.outset(start = 16.dp, end = 16.dp), state, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        ) {
            items(options, { it.id }, { "option" }) { option ->
                OptionCard(option, options, color, if (calm) Modifier else Modifier.animateItem(null, tween(SLIDE, easing = Motion.EaseOut), null))
            }
            item("add") { AddOption(item.id) }
        }
    }
}

@Composable
private fun OptionCard(option: ListOption, all: List<ListOption>, color: Color, modifier: Modifier) {
    val actions = LocalHere.current.actions
    val haptics = rememberHaptics()
    val look = optionLook(option, all)
    val chosen = look == OptionLook.Chosen
    val slow = tween<Color>(if (Sb.reducedMotion) 0 else 300, easing = Motion.InOut)
    val faded = if (Sb.colors.isLight) 0.85f else 0.55f
    val strength by animateFloatAsState(if (look == OptionLook.Dimmed || look == OptionLook.Rejected) faded else 1f, if (Sb.reducedMotion) snap() else tween(300, easing = Motion.InOut), label = "option")
    val fill by animateColorAsState(if (chosen) color.copy(alpha = 0.1f) else Sb.colors.text.copy(alpha = 0.04f), slow, label = "optionFill")
    val edge by animateColorAsState(if (chosen) color else Sb.colors.text.copy(alpha = 0.06f), slow, label = "optionEdge")
    var open by rememberSaveable { mutableStateOf(false) }
    var bad by remember { mutableStateOf(false) }
    val set = { verdict: String ->
        if (verdict == Verdict.CHOSEN) haptics.confirm() else haptics.tick()
        actions.patch(Entity.OPTIONS, option.id, "verdict" to verdict)
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.width(WIDTH).graphicsLayer { alpha = strength }.background(fill, shape).border(if (chosen) 2.dp else 1.dp, edge, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (option.imageUrl != null && !open) Photo(option.imageUrl, option.shownTitle, Modifier.fillMaxWidth().aspectRatio(1.6f), 10.dp)
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (chosen) Box(
                Modifier.padding(top = 12.dp).size(16.dp).background(color, CircleShape).semantics { contentDescription = t("lists.wishlist.chosen") }, contentAlignment = Alignment.Center,
            ) { Icon(BoldCheck, null, Modifier.size(12.dp), tint = Accents.inkOn(color)) }
            val rejected = look == OptionLook.Rejected
            LineField(
                option.shownTitle, t("lists.wishlist.optionTitle"), { actions.patch(Entity.OPTIONS, option.id, "title" to it) }, Modifier.weight(1f),
                style = FieldText.copy(
                    fontWeight = FontWeight.Medium, color = if (rejected) Sb.colors.muted else Sb.colors.text, textDecoration = if (rejected) TextDecoration.LineThrough else null,
                ),
                height = 40.dp, fill = 0f, inset = 0.dp, pad = 8.dp, maxLines = 6,
            )
            SbIconButton(
                Lucide.Trash2, t("lists.wishlist.optionDelete", "title" to option.shownTitle), { actions.remove(Entity.OPTIONS, option.id) },
                tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
            )
        }
        PriceField(priceInputValue(option.priceCents), t("lists.wishlist.price"), { text ->
            val price = resolvePrice(text, "")
            bad = price.bad != null
            if (!bad && price.min != option.priceCents) actions.patch(Entity.OPTIONS, option.id, "priceCents" to price.min)
        }, isWrong = bad)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val quiet = Sb.colors.text
            if (chosen) Choice(t("lists.wishlist.unchoose"), Lucide.Undo2, Modifier.weight(1f), quiet.copy(alpha = 0.08f)) { set(Verdict.OPEN) }
            else {
                val rejected = look == OptionLook.Rejected
                Choice(t("lists.wishlist.choose"), Lucide.Check, Modifier.weight(1f), color, Accents.inkOn(color)) { set(Verdict.CHOSEN) }
                Choice(
                    t(if (rejected) "lists.wishlist.restore" else "lists.wishlist.reject"), if (rejected) Lucide.Undo2 else Lucide.Ban, Modifier.weight(1f), quiet.copy(alpha = 0.06f),
                ) { set(if (rejected) Verdict.OPEN else Verdict.REJECTED) }
            }
        }
        Details(option, open) { open = !open }
        if (open) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkField(Entity.OPTIONS, option.id, option.url) { actions.patch(Entity.OPTIONS, option.id, "url" to it) }
            NotesField(option.note, { actions.patch(Entity.OPTIONS, option.id, "note" to it) }, t("lists.wishlist.optionNote"))
            ImageField(Entity.OPTIONS, option.id, option.imageUrl, option.shownTitle)
        }
    }
}

@Composable
private fun Details(option: ListOption, open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, if (Sb.reducedMotion) snap() else tween(200, easing = Motion.InOut), label = "details")
    val facts = listOfNotNull(t("lists.wishlist.details"), domainOf(option.url), t("lists.wishlist.hasNote").takeIf { option.note.isNotBlank() })
    Row(
        Modifier.fillMaxWidth().tap(scale = 1f, onTap = onToggle).heightIn(min = 44.dp).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        Text(facts.joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Choice(text: String, icon: ImageVector, modifier: Modifier, fill: Color, ink: Color = Sb.colors.text, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.tap(shape = shape, onTap = onClick).background(fill, shape).heightIn(min = 44.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = ink)
        Text(text, style = Sb.type.label, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddOption(itemId: String) {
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
        Modifier.width(WIDTH).ring(RoundedCornerShape(14.dp), 0.15f).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlainField(text, { text = it.take(Limits.TITLE) }, t("lists.wishlist.optionAdd"), Modifier.fillMaxWidth(), t("lists.wishlist.optionPlaceholder"), onDone = submit)
        val ready = text.isNotBlank()
        Box(Modifier.graphicsLayer { alpha = if (ready) 1f else 0.4f }) {
            Choice(t("lists.wishlist.optionAdd"), Lucide.Plus, Modifier.fillMaxWidth(), Sb.colors.text.copy(alpha = 0.06f), onClick = submit)
        }
    }
}
