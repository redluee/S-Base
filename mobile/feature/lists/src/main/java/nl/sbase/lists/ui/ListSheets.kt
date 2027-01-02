package nl.sbase.lists.ui

import nl.sbase.core.ui.Accents
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.Limits
import nl.sbase.lists.ListsChanges
import nl.sbase.lists.SList
import nl.sbase.lists.Style
import nl.sbase.lists.normalizeLine

/** Makes a list, or changes the one with [id] right away. `shared/list-sheet.tsx` */
@Composable
internal fun ListSheet(id: String?, startKind: String?, origin: Origin?, onClose: () -> Unit, onCreated: (SList) -> Unit) {
    val here = LocalHere.current
    val list = id?.let { here.index.list(it) }
    if (id != null && list == null) return LaunchedEffect(Unit) { onClose() }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    SbSheet(onClose, scrolls = false, origin = origin) { close ->
        val chosen = kind
        when {
            list != null -> EditList(list, close)
            chosen == null -> Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SheetBody {
                    SheetHeading(t("lists.sheet.kindTitle"))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { KindCards(ListLook.color(freeColor(here.index.lists))) { kind = it } }
                }
            }
            else -> NewList(chosen, { kind = null }) {
                onCreated(it)
                close()
            }
        }
    }
}

/** The first colour that no list has yet. */
private fun freeColor(lists: List<SList>) = ListLook.colors.keys.toList().let { all -> all.firstOrNull { free -> lists.none { it.color == free } } ?: all[lists.size % all.size] }

@Composable
internal fun KindCards(color: Color, onPick: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    for (kind in Kind.all) Row(
        Modifier.fillMaxWidth().tap(shape = shape, scale = 0.98f) { onPick(kind) }.background(Sb.colors.text.copy(alpha = 0.04f), shape).ring(shape, 0.08f).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KindArt.of(kind), null, Modifier.size(96.dp, 72.dp), tint = color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t("lists.kind.$kind"), style = RowTitle.copy(fontWeight = FontWeight.Medium, lineHeight = 1.5.em))
            Text(t("lists.kind.$kind.hint"), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}

@Composable
private fun ColumnScope.NewList(kind: String, onBack: () -> Unit, onDone: (SList) -> Unit) {
    val here = LocalHere.current
    var name by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf(Style.PLAIN) }
    var color by rememberSaveable { mutableStateOf(freeColor(here.index.lists)) }
    var icon by rememberSaveable { mutableStateOf("folder") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { focus.requestFocus() }
    }
    val create = {
        val clean = normalizeLine(name)
        if (clean.isNotEmpty()) {
            val id = ListsChanges.newId()
            val chosen = style.takeIf { kind == Kind.COLLECTION }
            here.actions.createList(id, clean, kind, chosen, color, icon)
            onDone(SList(id = id, name = clean, kind = kind, style = chosen, color = color, icon = icon))
        }
    }
    val tone = ListLook.color(color)
    ListForm(t("lists.sheet.new"), kind, tone, onBack, name = {
        PlainField(
            name, { name = it.take(Limits.NAME) }, t("lists.sheet.name"), Modifier.fillMaxWidth().focusRequester(focus), t("lists.sheet.namePlaceholder.$kind"), height = 48.dp,
            radius = 14.dp, onDone = create,
        )
    }) {
        if (kind == Kind.COLLECTION) StylePicker(style, tone) { style = it }
        Appearance(color, icon, { color = it }, { icon = it })
    }
    val ready = normalizeLine(name).isNotEmpty()
    MainButton(t("lists.sheet.create"), tone, ready, create)
}

@Composable
private fun ColumnScope.EditList(list: SList, close: () -> Unit) {
    val here = LocalHere.current
    val confirm = rememberConfirm()
    val patch = { field: String, value: String -> here.actions.patch(Entity.LISTS, list.id, field to value) }
    ListForm(t("lists.sheet.edit"), list.kind, list.tone, null, name = {
        LineField(list.name, t("lists.sheet.name"), { patch("name", it) }, Modifier.fillMaxWidth(), Limits.NAME, height = 48.dp, radius = 14.dp)
    }) {
        if (list.kind == Kind.COLLECTION) StylePicker(list.style ?: Style.PLAIN, list.tone, null)
        Appearance(list.color, list.icon, { patch("color", it) }, { patch("icon", it) })
    }
    MainButton(t("lists.sheet.done"), list.tone, true, close)
    Pill(t("lists.sheet.delete"), {
        confirm(t("lists.sheet.deleteTitle", "name" to list.name), t("lists.sheet.deleteBody", "count" to here.index.itemsOf(list.id).size)) {
            here.actions.remove(Entity.LISTS, list.id)
            close()
        }
    }, Modifier.padding(top = 8.dp).outset(start = 4.dp, end = 4.dp).fillMaxWidth(), color = Tw.red400)
}

/** What moves under the buttons of the sheet. */
@Composable
private fun ColumnScope.ListForm(title: String, kind: String, color: Color, onBack: (() -> Unit)?, name: @Composable () -> Unit, rest: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f, fill = false).outset(start = 4.dp, top = 8.dp, end = 4.dp).verticalScroll(rememberScrollState()).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) SbIconButton(Lucide.ArrowLeft, t("lists.sheet.back"), onBack, Modifier.outset(start = 8.dp), tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            Text(title, Modifier.weight(1f).semantics { heading() }, style = DisplayText)
            Icon(KindArt.of(kind), null, Modifier.size(96.dp, 72.dp), tint = color)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FieldLabel(t("lists.sheet.name"))
            name()
        }
        rest()
    }
}

@Composable
private fun MainButton(text: String, color: Color, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.padding(top = 12.dp).outset(start = 4.dp, end = 4.dp).fillMaxWidth().tap(enabled = enabled, shape = CircleShape, onTap = onClick).graphicsLayer { alpha = if (enabled) 1f else 0.3f }
        .background(color, CircleShape).heightIn(min = 44.dp),
    contentAlignment = Alignment.Center,
) { Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Accents.inkOn(color)) }

/** Without [onPick] it only tells what the list is; the style cannot change afterwards. */
@Composable
private fun StylePicker(value: String, color: Color, onPick: ((String) -> Unit)?) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.semantics { contentDescription = t("lists.sheet.style") }.graphicsLayer { alpha = if (onPick == null) 0.6f else 1f }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in Style.all.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (style in pair) {
                val on = value == style
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(on, remember { MutableInteractionSource() }, null, enabled = onPick != null, role = Role.RadioButton) { onPick?.invoke(style) }
                        .then(
                            if (on) Modifier.background(color.copy(alpha = 0.14f), shape).border(2.dp, color, shape)
                            else Modifier.background(Sb.colors.text.copy(alpha = 0.04f), shape).ring(shape, 0.08f),
                        ).padding(12.dp),
                ) {
                    Text(t("lists.style.$style"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
                    Text(t("lists.style.$style.hint"), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
        }
    }
}

/** `motion/palette-picker.tsx` and `motion/icon-picker.tsx`. */
@Composable
private fun Appearance(color: String, icon: String, onColor: (String) -> Unit, onIcon: (String) -> Unit) {
    val haptics = rememberHaptics()
    val ring = Sb.colors.text.copy(alpha = 0.8f)
    Column(Modifier.semantics { contentDescription = t("lists.sheet.color") }) {
        for (row in ListLook.colors.entries.chunked(5)) Row(Modifier.fillMaxWidth()) {
            for ((name, tone) in row) {
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).selectable(name == color, source, null, role = Role.RadioButton) {
                        haptics.tick()
                        onColor(name)
                    }.semantics { contentDescription = t("todo.color.$name") },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.pressable(source, 0.9f).size(28.dp).background(tone, CircleShape), contentAlignment = Alignment.Center) {
                        if (name == color) {
                            Box(Modifier.requiredSize(36.dp).border(2.dp, ring, CircleShape))
                            Icon(BoldCheck, null, Modifier.size(14.dp), tint = Accents.inkOn(tone))
                        }
                    }
                }
            }
            repeat(5 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
    Column(Modifier.semantics { contentDescription = t("lists.sheet.icon") }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val tone = ListLook.color(color)
        val shape = RoundedCornerShape(14.dp)
        for (row in ListLook.icons.entries.chunked(6)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((name, image) in row) Box(
                Modifier.weight(1f).aspectRatio(1f).selectable(name == icon, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                    haptics.tick()
                    onIcon(name)
                }.then(if (name == icon) Modifier.background(tone.copy(alpha = 0.16f), shape).ring(shape, 0.45f, tone) else Modifier)
                    .semantics { contentDescription = t("todo.icon.$name") },
                contentAlignment = Alignment.Center,
            ) { Icon(image, null, Modifier.size(20.dp), tint = if (name == icon) tone else Sb.colors.muted) }
            repeat(6 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

