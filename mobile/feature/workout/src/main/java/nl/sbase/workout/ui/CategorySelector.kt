package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.HeartHandshake
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.workout.EQUIPMENT_BY_CATEGORY

/** What kind of exercise it is and what it is done with. */
data class ExerciseKind(val category: String, val equipment: List<String>, val assisted: Boolean) {
    /** An assisted machine helps by itself. */
    fun plus(item: String) = copy(equipment = equipment + item, assisted = assisted || item == "Assisted Machine")
    fun minus(item: String) = copy(equipment = equipment - item)
    fun within(next: String) = copy(category = next, assisted = assisted && next == "Bodyweight")
}

/** `exercise-category-selector.tsx`: pills with a menu behind them. With [fixed] the category only shows. */
@Composable
fun CategorySelector(kind: ExerciseKind, onChange: (ExerciseKind) -> Unit, modifier: Modifier = Modifier, fixed: Boolean = false) {
    var choosing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf<String?>(null) }
    val accent = Sb.colors.accent
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            KindPill(t(kind.category), Lucide.Folder, on = choosing, iconTint = accent, more = !fixed, onTap = { choosing = true }.takeIf { !fixed })
            SbMenu(choosing, { choosing = false }, EQUIPMENT_BY_CATEGORY.keys.map { item ->
                MenuItem(t(item), Lucide.Check.takeIf { item == kind.category }, selected = item == kind.category) { onChange(kind.within(item)) }
            })
        }
        for (item in kind.equipment) Row(
            Modifier.heightIn(min = 36.dp).background(accent.copy(alpha = 0.1f), CircleShape).border(1.dp, accent.copy(alpha = 0.2f), CircleShape).padding(start = 12.dp, end = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t(item), style = css(12, 600), color = accent, maxLines = 1)
            SbIconButton(Lucide.X, "${t("Remove")}: ${t(item)}", { onChange(kind.minus(item)) }, tint = accent.copy(alpha = 0.7f), size = 36.dp, iconSize = 14.dp)
        }
        if (kind.category == "Bodyweight") KindPill(t("Assisted"), Lucide.HeartHandshake, kind.assisted, muted = true) { onChange(kind.copy(assisted = !kind.assisted)) }
        Box {
            KindPill(t("equipment"), Lucide.Plus, on = adding || group != null, muted = true) { adding = true }
            SbMenu(adding, { adding = false }, EQUIPMENT_BY_CATEGORY.keys.map { item -> MenuItem(t(item)) { group = item } })
            val open = group
            SbMenu(open != null, { group = null }, if (open == null) emptyList() else buildList {
                add(MenuItem(t(open), Lucide.ChevronLeft) { adding = true })
                for (item in EQUIPMENT_BY_CATEGORY.getValue(open)) {
                    val has = item in kind.equipment
                    add(MenuItem(t(item) + if (has) " ✓" else "", enabled = !has) { onChange(kind.plus(item)) })
                }
            })
        }
    }
}

@Composable
private fun KindPill(
    text: String, icon: ImageVector, on: Boolean, iconTint: Color? = null, more: Boolean = false, muted: Boolean = false, onTap: (() -> Unit)?,
) {
    val ink = if (on) Tw.zinc900 else if (muted) Sb.colors.muted else Sb.colors.text
    Row(
        Modifier.then(if (onTap != null) Modifier.tap(shape = CircleShape, onTap = onTap) else Modifier)
            .background(if (on) Sb.colors.accent else Color.White.copy(alpha = 0.05f), CircleShape)
            .border(1.dp, if (on) Sb.colors.accent else Color.White.copy(alpha = 0.16f), CircleShape).heightIn(min = 36.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = if (on) ink else iconTint ?: ink)
        Text(text, style = css(12, 600), color = ink, maxLines = 1)
        if (more) Icon(Lucide.ChevronDown, null, Modifier.size(12.dp), tint = if (on) ink else Sb.colors.muted)
    }
}
