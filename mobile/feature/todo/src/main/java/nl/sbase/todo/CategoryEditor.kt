package nl.sbase.todo

import nl.sbase.core.ui.Accents
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** `CategoryCreator` of `todo/manage-category.tsx`. */
@Composable
internal fun ColumnScope.Creator(firstColor: String, onCreate: (name: String, color: String, icon: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(firstColor) }
    var icon by rememberSaveable { mutableStateOf(DEFAULT_ICON) }
    val focus = remember { FocusRequester() }
    fun create() = cleanName(name)?.let { onCreate(it, color, icon) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(icon, todoColor(color), large = true)
        NameBox(name.isEmpty(), Modifier.weight(1f)) { style ->
            BasicTextField(
                name, { if (it.length <= NAME_MAX) name = it },
                Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = t("todo.manage.categoryName") },
                singleLine = true, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { create() }),
            )
        }
    }
    Appearance(color, icon, { color = it }, { icon = it })
    val ready = cleanName(name) != null
    Box(
        Modifier.fillMaxWidth().tap(enabled = ready, shape = RoundedCornerShape(14.dp), scale = 0.98f) { create() }.graphicsLayer { alpha = if (ready) 1f else 0.3f }
            .background(Sb.colors.accent, RoundedCornerShape(14.dp)).heightIn(min = 44.dp),
        contentAlignment = Alignment.Center,
    ) { Text(t("todo.manage.create"), style = Sb.type.label, color = Sb.colors.onAccent) }
}

@Composable
internal fun ColumnScope.Editor(category: TodoCategory, projects: List<TodoProject>, actions: TodoActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(category.icon, todoColor(category.color), large = true)
        if (category.isSystem) Row(
            Modifier.heightIn(min = 44.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(category.displayName, style = NameStyle)
            Icon(Lucide.Lock, null, Modifier.size(14.dp), tint = Sb.colors.muted)
        } else NameBox(false, Modifier.weight(1f)) { style ->
            SavedName(category.name, t("todo.manage.categoryName"), style) { actions.submit(TodoChanges.updateCategory(category, "name" to it)) }
        }
    }
    Appearance(
        category.color, category.icon,
        { if (it != category.color) actions.submit(TodoChanges.updateCategory(category, "color" to it)) },
        { if (it != category.icon) actions.submit(TodoChanges.updateCategory(category, "icon" to it)) },
    )
    Projects(category, projects, actions)
}

private val NameStyle @Composable get() = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 28.sp, color = Sb.colors.text)

@Composable
private fun NameBox(empty: Boolean, modifier: Modifier, field: @Composable (TextStyle) -> Unit) {
    Box(
        modifier.background(Sb.colors.text.copy(alpha = 0.06f), RoundedCornerShape(10.dp)).heightIn(min = 44.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (empty) Text(t("todo.manage.namePlaceholder"), style = NameStyle.copy(fontWeight = FontWeight.Normal), color = Sb.colors.muted, maxLines = 1)
        field(NameStyle)
    }
}

@Composable
private fun SavedName(value: String, label: String, style: TextStyle, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val draft = rememberDraft(value, Unit, ::cleanName, onSave)
    BasicTextField(
        draft.field, { if (it.text.length <= NAME_MAX) draft.field = it },
        modifier.fillMaxWidth().onFocusChanged { draft.focus(it.isFocused) }.semantics { contentDescription = label },
        singleLine = true, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@Composable
private fun SectionLabel(text: String) =
    Text(text, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)

/** `motion/palette-picker.tsx` and `motion/icon-picker.tsx`. */
@Composable
private fun Appearance(color: String, icon: String, onColor: (String) -> Unit, onIcon: (String) -> Unit) {
    val haptics = rememberHaptics()
    val ring = Sb.colors.text.copy(alpha = 0.8f)
    Column {
        SectionLabel(t("todo.manage.color"))
        for (row in TodoPalette.entries.chunked(5)) Row(Modifier.fillMaxWidth()) {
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.padding(bottom = 4.dp).height(20.dp)) { SectionLabel(t("todo.manage.icon")) }
        val tone = todoColor(color)
        val shape = RoundedCornerShape(14.dp)
        for (row in TodoIcons.entries.chunked(6)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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

@Composable
private fun Projects(category: TodoCategory, projects: List<TodoProject>, actions: TodoActions) {
    val core = LocalCore.current
    val confirm = rememberConfirm()
    val keys = remember(core) { StableKeys(core.store) }
    val ids = projects.map { it.id }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(projects) { it.id }
    val stable = remember(ids) { keys.of(ids) }
    val shape = RoundedCornerShape(14.dp)
    val text = Sb.type.text.copy(color = Sb.colors.text)
    Column {
        SectionLabel(t("todo.manage.projects"))
        if (projects.isEmpty() && !category.isSystem) Text(t("todo.manage.noProjects"), Modifier.padding(bottom = 8.dp), style = Sb.type.text, color = Sb.colors.muted)
        if (projects.isNotEmpty()) SlideColumn(
            shown, { stable[it.id] ?: it.id },
            { from, to ->
                val next = ids.toMutableList().apply { add(to, removeAt(from)) }
                order.ids = next
                actions.submit(TodoChanges.reorderProjects(category.id, next))
            },
            Modifier.listCard(shape),
        ) { index, project, lifted ->
            val locked = project.source != null
            Row(
                (if (index > 0 && !lifted) Modifier.lineAbove(12.dp) else Modifier).liftable(lifted, shape).fillMaxWidth().heightIn(min = 48.dp).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    (if (locked) Modifier else handle(atOnce = true).semantics { contentDescription = t("todo.manage.reorder") }).size(44.dp),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (locked) Lucide.Hash else Lucide.GripVertical, null, Modifier.size(16.dp), tint = Sb.colors.muted.copy(alpha = 0.6f)) }
                if (locked) Text(project.name, Modifier.weight(1f).padding(horizontal = 8.dp), style = text, color = Sb.colors.muted)
                else {
                    SavedName(project.name, t("todo.manage.projectName"), text, Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        actions.submit(TodoChanges.renameProject(project, it))
                    }
                    SbIconButton(Lucide.X, t("todo.manage.deleteProject") + ": " + project.name, {
                        confirm(t("todo.manage.deleteProject"), t("todo.manage.deleteProjectConfirm", "name" to project.name)) {
                            actions.submit(TodoChanges.deleteProject(project))
                        }
                    }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp)
                }
            }
        }
        if (category.isSystem) Text(t("todo.manage.systemHelp"), Modifier.padding(top = 12.dp), style = Sb.type.small.copy(lineHeight = 1.625.em), color = Sb.colors.muted)
        else AddProject { actions.submit(TodoChanges.createProject(category.id, it)) }
    }
}

@Composable
private fun AddProject(onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun add() {
        val clean = cleanName(name) ?: return focus.clearFocus()
        onAdd(clean)
        name = ""
    }
    val style = Sb.type.text.copy(color = Sb.colors.text)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(Lucide.Plus, null, Modifier.size(16.dp), tint = Sb.colors.muted) }
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (name.isEmpty()) Text(t("todo.manage.newProject"), style = style, color = Sb.colors.muted)
            BasicTextField(
                name, { if (it.length <= NAME_MAX) name = it },
                Modifier.fillMaxWidth().semantics { contentDescription = t("todo.manage.newProject") },
                singleLine = true, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
        }
        if (cleanName(name) != null) Box(
            Modifier.tap(shape = CircleShape, label = t("todo.manage.newProject")) { add() }.size(44.dp), contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).background(Sb.colors.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(Lucide.ArrowUp, null, Modifier.size(16.dp), tint = Sb.colors.onAccent) }
        }
    }
}
