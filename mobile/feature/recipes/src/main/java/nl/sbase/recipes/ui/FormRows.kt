package nl.sbase.recipes.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap
import nl.sbase.recipes.IngredientRow
import nl.sbase.recipes.StepRow
import nl.sbase.recipes.amount
import nl.sbase.recipes.unitText

/** A row that can be dragged by the grip. Screen readers move it with actions instead. */
@Composable
private fun DragRow(name: String, dragging: Boolean, handle: Modifier, onMove: (Int) -> Unit, onRemove: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "lift")
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                scaleX = 1f + 0.02f * lift
                scaleY = 1f + 0.02f * lift
            }
            .clip(RoundedCornerShape(Sb.colors.controlRadius))
            .background(if (dragging) Sb.colors.raised else Sb.colors.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            handle.size(44.dp, 52.dp).semantics {
                contentDescription = t("recipes.grip", "name" to name)
                customActions = listOf(
                    CustomAccessibilityAction(t("recipes.moveUp", "name" to name)) { onMove(-1).let { true } },
                    CustomAccessibilityAction(t("recipes.moveDown", "name" to name)) { onMove(1).let { true } },
                )
            },
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.GripVertical, null, Modifier.size(18.dp), tint = Sb.colors.subtle) }
        content()
        SmallIcon(Lucide.X, t("recipes.removeRow", "name" to name), onRemove)
    }
}

@Composable
internal fun IngredientItem(
    row: IngredientRow,
    error: String?,
    dragging: Boolean,
    handle: Modifier,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onEdit: () -> Unit,
) {
    DragRow(row.name, dragging, handle, onMove, onRemove) {
        Column(Modifier.weight(1f).tap(label = t("app.edit"), onTap = onEdit).heightIn(min = 52.dp).padding(vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${amount(row.quantity)} ${unitText(row.unit)}", Modifier.width(76.dp),
                    style = Sb.type.text, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(row.name, Modifier.weight(1f), style = Sb.type.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (row.isOptional) Icon(Lucide.CircleDashed, t("Optional"), Modifier.size(16.dp), tint = Sb.colors.muted)
            }
            if (error != null) Text(error, style = Sb.type.small, color = Sb.colors.danger)
        }
    }
}

/** The step is typed in the list itself. The next-key adds the following step. */
@Composable
internal fun StepItem(
    index: Int,
    row: StepRow,
    dragging: Boolean,
    takesFocus: Boolean,
    onFocused: () -> Unit,
    handle: Modifier,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onNext: () -> Unit,
    onChange: (String) -> Unit,
) {
    val name = "${t("Step")} ${index + 1}"
    val focus = remember { FocusRequester() }
    LaunchedEffect(takesFocus) {
        if (takesFocus) {
            focus.requestFocus()
            onFocused()
        }
    }
    DragRow(name, dragging, handle, onMove, onRemove) {
        Text("${index + 1}", Modifier.width(22.dp), style = Sb.type.number, color = Sb.colors.accent, textAlign = TextAlign.Center)
        BasicTextField(
            row.description, onChange,
            Modifier.weight(1f).focusRequester(focus).padding(start = 8.dp, top = 15.dp, bottom = 15.dp).semantics { contentDescription = name },
            textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = 16.sp),
            cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            decorationBox = { field ->
                Box {
                    if (row.description.isEmpty()) Text("$name…", style = Sb.type.text.copy(fontSize = 16.sp), color = Sb.colors.subtle)
                    field()
                }
            },
        )
    }
}
