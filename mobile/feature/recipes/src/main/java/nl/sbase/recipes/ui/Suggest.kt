package nl.sbase.recipes.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.tap
import nl.sbase.recipes.search

/** Below the field, or above it when there is no room, and never off the screen. */
private class Below(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = anchorBounds.left.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width - gap))
        val under = anchorBounds.bottom + gap
        val fits = under + popupContentSize.height <= windowSize.height || anchorBounds.top < popupContentSize.height + gap
        return IntOffset(x, if (fits) under else anchorBounds.top - gap - popupContentSize.height)
    }
}

internal class Suggestion(val text: String, val detail: String? = null, val flag: String? = null, val selected: Boolean = false, val quiet: Boolean = false, val pick: () -> Unit)

/** The list under a field while typing. The field keeps the focus and the keyboard. Put it in the same box as the field. */
@Composable
internal fun SuggestList(items: List<Suggestion>, width: Dp, tall: Boolean = false) {
    if (items.isEmpty()) return
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    Popup(remember(gap) { Below(gap) }, properties = PopupProperties(focusable = false)) {
        Column(
            Modifier.width(width).heightIn(max = if (tall) 224.dp else 192.dp).clip(shape).background(Sb.colors.surface).border(1.dp, Sb.colors.line, shape)
                .verticalScroll(rememberScrollState()),
        ) {
            for (item in items) Row(
                Modifier.fillMaxWidth().background(if (item.selected) Sb.colors.accent.copy(alpha = 0.1f) else Color.Transparent)
                    .tap(label = item.text, scale = 1f, shape = RectangleShape, onTap = item.pick).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.flag != null) Text(item.flag, Modifier.clearAndSetSemantics { }, style = Sb.type.heading.copy(fontSize = 18.sp))
                val ink = if (item.selected) Sb.colors.accent else if (item.quiet) Sb.colors.muted else Sb.colors.text
                Text(item.text, Modifier.weight(1f), style = Sb.type.text, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.detail != null) Text(item.detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
            }
        }
    }
}

/**
 * The search of the web header: an icon in the bar that grows into a field. The list below follows what is typed. Search on the keyboard
 * closes the field and keeps the result; the icon closes it and shows everything again.
 */
@Composable
internal fun SearchAction(query: String, onChange: (String) -> Unit, placeholder: String, suggestions: List<Suggestion> = emptyList()) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (open) 176.dp else 44.dp, tween(if (Sb.reducedMotion) 0 else 200, easing = Motion.EaseOut), label = "search")
    LaunchedEffect(open) { if (open) runCatching { focus.requestFocus() } }
    Box {
        Row(Modifier.width(width).clipToBounds(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            SbIconButton(Lucide.Search, t("Search"), {
                if (open) onChange("")
                open = !open
            }, tint = Sb.colors.muted, size = 44.dp, iconSize = 18.dp)
            if (open) BasicTextField(
                query, onChange,
                Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = placeholder },
                singleLine = true, textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = 16.sp), cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { open = false }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(placeholder, style = Sb.type.text.copy(fontSize = 16.sp), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
        }
        if (open && focused) SuggestList(suggestions, 240.dp, tall = true)
    }
}

/** What is being searched for, with a way back to everything. */
@Composable
internal fun SearchedFor(query: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t("Search results for \"{q}\"", "q" to query.trim()), Modifier.weight(1f, fill = false), style = Sb.type.text, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinkText(t("Clear"), onClear, small = true)
    }
}

@Composable
internal fun LinkText(text: String, onClick: () -> Unit, small: Boolean = false) {
    Box(Modifier.heightIn(min = 44.dp).tap(scale = 1f, onTap = onClick).padding(horizontal = 4.dp), Alignment.Center) {
        Text(text, style = if (small) Sb.type.small else Sb.type.text, color = Sb.colors.accent, textDecoration = TextDecoration.Underline)
    }
}
