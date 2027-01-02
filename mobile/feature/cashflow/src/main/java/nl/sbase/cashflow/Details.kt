package nl.sbase.cashflow

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import kotlin.String
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

/** Whether fields are in a folded part inside a window, where they need a lighter tone to stand out. */
val LocalFieldFill = staticCompositionLocalOf<Color?> { null }

/** A part that is folded with its value in view. It stays open by itself while [force] is true, such as for an error in it. */
@Composable
fun Disclosure(
    label: String,
    /** Null when there is nothing to fill in. */
    value: String?,
    modifier: Modifier = Modifier,
    look: Look? = null,
    attention: String? = null,
    force: Boolean = false,
    fill: Color = rowFill(),
    ink: Color = Sb.colors.text,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val isOpen = open || force
    Foldable(isOpen, { open = !isOpen }, modifier, fill, {
        if (look != null) RowIcon(look)
        val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.4.em)
        Text(label, style = style.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1)
        Text(
            attention ?: if (isOpen || value == null) "" else value.ifEmpty { t("cashflow.notFilledIn") }, Modifier.weight(1f),
            style = style.copy(fontWeight = if (attention != null) FontWeight.Medium else FontWeight.Normal, textAlign = TextAlign.End),
            color = if (attention != null) Sb.colors.danger else Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }, content)
}

/** A row that opens what is under it. The content comes up like a row of a list; there is no height to wait for. */
@Composable
fun Foldable(
    isOpen: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, fill: Color = rowFill(), header: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, if (Sb.reducedMotion) snap() else tween(450, easing = Motion.Pop), label = "chevron")
    Column(modifier.fillMaxWidth().background(fill)) {
        Row(
            Modifier.rowTap(fill = fill, onTap = onToggle).semantics { stateDescription = t(if (isOpen) "cashflow.app.opened" else "cashflow.app.folded") }
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            header()
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        }
        if (isOpen) CompositionLocalProvider(LocalFieldFill provides if (LocalInWindow.current) Sb.colors.line else null) {
            Column(
                Modifier.fillMaxWidth().comesIn(Entrance.Row, always = true).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), content = content,
            )
        }
    }
}

/** A fact can be pressed when it leads somewhere, or copied. */
data class Fact(
    val label: String, val value: String?, val danger: Boolean = false, val icon: ImageVector? = null, val copies: Boolean = false, val onClick: (() -> Unit)? = null,
)

/** Label and value, one per row. What is empty is left out. */
@Composable
fun Facts(facts: List<Fact>, modifier: Modifier = Modifier) {
    val shown = facts.filterNot { it.value.isNullOrBlank() }
    if (shown.isNotEmpty()) Group(modifier) { for (fact in shown) FactRow(fact) }
}

@Composable
private fun FactRow(fact: Fact) {
    val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    Row(
        (if (fact.onClick != null) Modifier.rowTap(onTap = fact.onClick) else Modifier.fillMaxWidth().background(rowFill()))
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (fact.icon != null) Icon(fact.icon, null, Modifier.padding(top = 2.dp).size(16.dp), tint = Sb.colors.muted)
        Text(fact.label, style = style, color = Sb.colors.muted)
        Text(
            fact.value!!, Modifier.weight(1f), style = style.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
            color = if (fact.danger) Sb.colors.danger else Sb.colors.text,
        )
        if (fact.copies) CopyBadge(fact.label, fact.value, fact.onClick)
    }
}

/** The facts inside a folded part: plain lines, without a surface of their own. */
@Composable
fun FactLines(facts: List<Fact>) = Column(Modifier.fillMaxWidth()) {
    val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    for (fact in facts) if (!fact.value.isNullOrBlank()) Row(
        Modifier.fillMaxWidth().then(if (fact.onClick != null) Modifier.tap(scale = 1f, onTap = fact.onClick) else Modifier).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(fact.label, style = style, color = Sb.colors.muted)
        Text(
            fact.value, Modifier.weight(1f), style = style.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
            color = if (fact.danger) Sb.colors.danger else Sb.colors.text,
        )
        if (fact.copies) CopyBadge(fact.label, fact.value, fact.onClick)
        else if (fact.onClick != null) Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
    }
}

/** Two sheets of paper that turn into a check for a moment. */
@Composable
private fun CopyBadge(label: String, value: String, onCopy: (() -> Unit)?) {
    var copied by remember(value) { mutableIntStateOf(0) }
    LaunchedEffect(copied) {
        if (copied == 0) return@LaunchedEffect
        delay(2_000)
        copied = 0
    }
    Box(
        Modifier.size(44.dp, 24.dp).tap(shape = CircleShape) {
            copied++
            onCopy?.invoke()
        }.semantics { contentDescription = t("cashflow.copyValue", "label" to label) },
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (copied > 0) Icon(Lucide.Check, null, Modifier.comesIn(Entrance.Popped, always = true).size(16.dp), tint = Sb.colors.accent)
        else Icon(Lucide.Copy, null, Modifier.size(16.dp), tint = Sb.colors.muted)
    }
}
