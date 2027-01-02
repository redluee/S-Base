package nl.sbase.minor.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.tap

/**
 * A window in the middle of the page, as the web opens every form and detail of this module. With [unsaved] a press next
 * to it or the back gesture asks first; the buttons in the window never ask. [head] takes the place of the title.
 */
@Composable
internal fun Window(
    onClose: () -> Unit,
    title: String,
    icon: ImageVector? = null,
    tint: Color = LocalInk.current.brand,
    unsaved: Boolean = false,
    width: Dp = 672.dp,
    size: Int = 16,
    padding: Dp = 16.dp,
    gap: Dp = 16.dp,
    fixed: Boolean = false,
    head: (@Composable RowScope.() -> Unit)? = null,
    extra: @Composable RowScope.() -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = LocalInk.current
    val confirm = rememberConfirm()
    val leave = { if (unsaved) confirm(t("app.discardTitle"), t("app.discardText"), t("app.discard"), true, onClose) else onClose() }
    SbModal(leave) {
        val scroll = rememberScrollState()
        Column(
            Modifier.widthIn(max = width).fillMaxWidth().clip(Outer).background(ink.zinc900).border(1.dp, ink.zinc800, Outer)
                .then(if (fixed) Modifier else Modifier.verticalScroll(scroll)).padding(padding).semantics { paneTitle = title },
            Arrangement.spacedBy(gap),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (head != null) head() else {
                    if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = tint)
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = type(size, 700), color = ink.white)
                }
                extra()
                Shut(onClose)
            }
            if (fixed) Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), Arrangement.spacedBy(gap), content = content) else content()
            if (footer != null) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Line(color = ink.edge)
                footer()
            }
        }
    }
}

@Composable
internal fun Shut(onClose: () -> Unit) {
    val ink = LocalInk.current
    Box(
        Modifier.size(44.dp).tap(shape = Control, onTap = onClose).background(ink.zinc900.copy(alpha = 0.8f), Control).border(1.dp, ink.edge, Control)
            .semantics { contentDescription = t("app.close") },
        Alignment.Center,
    ) { Icon(Lucide.X, null, Modifier.size(16.dp), tint = ink.zinc400) }
}

/** The buttons below a form: [left] for what is rare, "cancel" and the green one on the right. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FormButtons(
    onCancel: () -> Unit,
    save: String,
    onSave: () -> Unit,
    icon: ImageVector? = Lucide.Check,
    enabled: Boolean = true,
    look: Look = Look.Brand,
    left: (@Composable RowScope.() -> Unit)? = null,
) = FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    Row(verticalAlignment = Alignment.CenterVertically) { left?.invoke(this) }
    Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
        Push(t("app.cancel"), onCancel, look = Look.Plain)
        Push(save, onSave, look = look, icon = icon, enabled = enabled, padding = 16.dp)
    }
}
