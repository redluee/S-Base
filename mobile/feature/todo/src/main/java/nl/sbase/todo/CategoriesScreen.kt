package nl.sbase.todo

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private fun summaryOf(category: TodoCategory, data: TodoSnapshot): String {
    val projects = data.projects.count { it.categoryId == category.id }
    return listOfNotNull(
        if (category.isSystem) t("todo.manage.systemShort") else null,
        t("todo.manage.openCount", "count" to data.tasks.count { it.categoryId == category.id }),
        if (projects == 1) t("todo.manage.projectCountOne") else if (projects > 1) t("todo.manage.projectCount", "count" to projects) else null,
    ).joinToString(" · ")
}

/** All categories: hold to reorder, tap to edit. */
@Composable
fun CategoriesScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val haptics = rememberHaptics()
    val live = rememberActions()
    val actions = rememberTodoActions()
    val state by rememberDoc(TodoDocs.snapshot)
    val keys = remember(core) { StableKeys(core.store) }
    SbScreen(t("todo.manage.title")) { bottom ->
        Loaded(state, { live.refresh(TodoDocs.snapshot) }) { data ->
            val ids = data.categories.map { it.id }
            val order = rememberDragOrder(ids)
            val shown = order.sorted(data.categories) { it.id }
            val stable = remember(ids) { keys.of(ids) }
            val back = remember(stable) { stable.entries.associate { (id, key) -> key to id } }
            val list = rememberLazyListState()
            val reorder = rememberReorderableLazyListState(list) { from, to ->
                val moving = back[from.key as? Long] ?: return@rememberReorderableLazyListState
                order.swap(moving, back[to.key as? Long] ?: return@rememberReorderableLazyListState, ids)
                haptics.tick()
            }
            LazyColumn(
                Modifier.fillMaxSize(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, { stable[it.id] ?: it.id }, { "category" }) { category ->
                    ReorderableItem(reorder, stable[category.id] ?: category.id) { lifted ->
                        val lift by animateDpAsState(if (lifted) 12.dp else 0.dp, label = "lift")
                        val shape = RoundedCornerShape(Sb.colors.cardRadius)
                        Row(
                            Modifier.shadow(lift, shape).longPressDraggableHandle(
                                onDragStarted = {
                                    order.dragging = true
                                    haptics.lift()
                                },
                                onDragStopped = {
                                    order.dragging = false
                                    order.ids?.takeIf { it != ids }?.let { actions.submit(TodoChanges.reorderCategories(it)) }
                                },
                            ).clip(shape).background(if (lifted) Sb.colors.raised else Sb.colors.surface)
                                .clickable(role = Role.Button, onClickLabel = t("todo.manage.edit", "name" to category.displayName)) { navigate("/todo/categories/${category.id}") }
                                .heightIn(min = 68.dp).padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryTile(category.icon, todoColor(category.color))
                            Column(Modifier.weight(1f)) {
                                Text(category.displayName, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(summaryOf(category, data), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.subtle)
                        }
                    }
                }
                if (data.categories.none { !it.isSystem }) item("none") {
                    Text(t("todo.manage.empty"), Modifier.padding(16.dp).animateItem(), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
                }
                item("new") {
                    Row(
                        Modifier.fillMaxWidth().animateItem().tap(shape = RoundedCornerShape(Sb.colors.cardRadius)) { navigate("/todo/categories/new") }
                            .border(1.dp, Sb.colors.line, RoundedCornerShape(Sb.colors.cardRadius)).heightIn(min = 60.dp).padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(Lucide.Plus, null, Modifier.size(20.dp), tint = Sb.colors.accent) }
                        Text(t("todo.manage.newCategory"), style = Sb.type.title)
                    }
                }
                if (data.categories.size > 1) item("hint") {
                    Text(t("todo.manage.reorderHint"), Modifier.fillMaxWidth().padding(8.dp), style = Sb.type.small, color = Sb.colors.subtle, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Name, colour, icon and projects of one category; without [id] first the form for a new one. Changes save themselves. */
@Composable
fun CategoryScreen(id: Long?) {
    val core = LocalCore.current
    val back = LocalBack.current
    val live = rememberActions()
    val actions = rememberTodoActions()
    val confirm = rememberConfirm()
    val state by rememberDoc(TodoDocs.snapshot)
    var shownId by rememberSaveable { mutableStateOf(id) }
    val real = shownId?.let { wanted -> remember(wanted) { core.store.realId(wanted) }.collectAsState(core.store.currentId(wanted)).value }
    val category = state.data?.categories?.firstOrNull { it.id == real }
    val title = if (shownId == null) t("todo.manage.newCategory") else category?.displayName.orEmpty()
    SbScreen(title) { bottom ->
        Loaded(state, { live.refresh(TodoDocs.snapshot) }) { data ->
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = bottom.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                if (shownId == null) Creator(nextFreeColor(data.categories)) { name, color, icon ->
                    val change = TodoChanges.createCategory(name, color, icon)
                    actions.submit(change)
                    shownId = change.newId
                }
                if (category != null) {
                    Editor(category, projectsOf(data.projects, category.id), actions)
                    if (!category.isSystem) SbButton(t("todo.manage.deleteCategory"), {
                        val open = data.tasks.count { it.categoryId == category.id }
                        confirm(
                            t("todo.manage.deleteCategory"),
                            if (open > 0) t("todo.manage.deleteCategoryConfirm", "name" to category.name, "count" to open)
                            else t("todo.manage.deleteCategoryConfirmEmpty", "name" to category.name),
                        ) {
                            actions.submit(TodoChanges.deleteCategory(category))
                            back()
                        }
                    }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
                }
            }
        }
    }
}

@Composable
private fun Creator(firstColor: String, onCreate: (name: String, color: String, icon: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(firstColor) }
    var icon by rememberSaveable { mutableStateOf(DEFAULT_ICON) }
    val focus = remember { FocusRequester() }
    fun create() = cleanName(name)?.let { onCreate(it, color, icon) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(icon, todoColor(color), 56.dp)
        NameBox(name.isEmpty(), t("todo.manage.namePlaceholder"), Modifier.weight(1f)) { style ->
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
    SbButton(t("todo.manage.create"), { create() }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = cleanName(name) != null)
}

@Composable
private fun Editor(category: TodoCategory, projects: List<TodoProject>, actions: TodoActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(category.icon, todoColor(category.color), 56.dp)
        if (category.isSystem) {
            Text(category.displayName, style = Sb.type.heading)
            Icon(Lucide.Lock, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        } else NameBox(false, "", Modifier.weight(1f)) { style ->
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

@Composable
private fun NameBox(empty: Boolean, placeholder: String, modifier: Modifier, field: @Composable (TextStyle) -> Unit) {
    val style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 24.sp, color = Sb.colors.text)
    Box(
        modifier.background(Sb.colors.raised, RoundedCornerShape(12.dp)).heightIn(min = 52.dp).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (empty) Text(placeholder, style = style, color = Sb.colors.subtle, maxLines = 1)
        field(style)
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
private fun Appearance(color: String, icon: String, onColor: (String) -> Unit, onIcon: (String) -> Unit) {
    val haptics = rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("todo.manage.color"), style = Sb.type.label, color = Sb.colors.muted)
        FlowRow(maxItemsInEachRow = 5, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            for ((name, tone) in TodoPalette) Box(
                Modifier.size(56.dp).clip(CircleShape).selectable(name == color, role = Role.RadioButton) {
                    haptics.tick()
                    onColor(name)
                }.semantics { contentDescription = t("todo.color.$name") },
                contentAlignment = Alignment.Center,
            ) {
                if (name == color) Box(Modifier.size(46.dp).border(2.dp, tone, CircleShape))
                Box(Modifier.size(34.dp).background(tone, CircleShape), contentAlignment = Alignment.Center) {
                    if (name == color) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Color(0xFF09090B))
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("todo.manage.icon"), style = Sb.type.label, color = Sb.colors.muted)
        val tone = todoColor(color)
        val columns = 7
        for (row in TodoIcons.entries.filter { it.key != SYSTEM_ICON || icon == SYSTEM_ICON }.chunked(columns)) Row(Modifier.fillMaxWidth()) {
            for ((name, image) in row) Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(if (name == icon) tone.copy(alpha = 0.2f) else Color.Transparent)
                        .selectable(name == icon, role = Role.RadioButton) {
                            haptics.tick()
                            onIcon(name)
                        }.semantics { contentDescription = t("todo.icon.$name") },
                    contentAlignment = Alignment.Center,
                ) { Icon(image, null, Modifier.size(21.dp), tint = if (name == icon) tone else Sb.colors.muted) }
            }
            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Projects(category: TodoCategory, projects: List<TodoProject>, actions: TodoActions) {
    val core = LocalCore.current
    val haptics = rememberHaptics()
    val confirm = rememberConfirm()
    val keys = remember(core) { StableKeys(core.store) }
    val ids = projects.map { it.id }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(projects) { it.id }
    val stable = remember(ids) { keys.of(ids) }
    Column {
        Text(t("todo.manage.projects"), style = Sb.type.label, color = Sb.colors.muted)
        Gap(8.dp)
        if (projects.isEmpty() && !category.isSystem) Text(t("todo.manage.noProjects"), Modifier.padding(bottom = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
        Column(Modifier.clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface)) {
            ReorderableColumn(
                shown,
                onSettle = { from, to ->
                    val next = ids.toMutableList().apply { add(to, removeAt(from)) }
                    order.ids = next
                    actions.submit(TodoChanges.reorderProjects(category.id, next))
                },
                onMove = { haptics.tick() },
            ) { index, project, lifted ->
                key(stable[project.id] ?: project.id) {
                    ReorderableItem {
                        Column(Modifier.background(if (lifted) Sb.colors.raised else Sb.colors.surface)) {
                            if (index > 0) HairLine()
                            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                                val locked = project.source != null
                                Box(
                                    (if (locked) Modifier else Modifier.draggableHandle(onDragStarted = { haptics.lift() })).size(48.dp)
                                        .semantics { if (!locked) contentDescription = t("todo.manage.reorder") },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(if (locked) Lucide.Hash else Lucide.GripVertical, null, Modifier.size(17.dp), tint = Sb.colors.subtle) }
                                if (locked) Text(project.name, Modifier.weight(1f), style = Sb.type.text, color = Sb.colors.muted)
                                else {
                                    SavedName(project.name, t("todo.manage.projectName"), Sb.type.text.copy(color = Sb.colors.text), Modifier.weight(1f)) {
                                        actions.submit(TodoChanges.renameProject(project, it))
                                    }
                                    SbIconButton(Lucide.X, t("todo.manage.deleteProject") + ": " + project.name, {
                                        confirm(t("todo.manage.deleteProject"), t("todo.manage.deleteProjectConfirm", "name" to project.name)) {
                                            actions.submit(TodoChanges.deleteProject(project))
                                        }
                                    }, tint = Sb.colors.muted, iconSize = 18.dp)
                                }
                            }
                        }
                    }
                }
            }
            if (!category.isSystem) {
                if (projects.isNotEmpty()) HairLine()
                AddProject { actions.submit(TodoChanges.createProject(category.id, it)) }
            }
        }
        if (category.isSystem) Text(t("todo.manage.systemHelp"), Modifier.padding(top = 12.dp), style = Sb.type.small, color = Sb.colors.muted)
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
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Lucide.Plus, null, Modifier.size(18.dp), tint = Sb.colors.accent) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (name.isEmpty()) Text(t("todo.manage.newProject"), style = Sb.type.text, color = Sb.colors.subtle)
            BasicTextField(
                name, { if (it.length <= NAME_MAX) name = it },
                Modifier.fillMaxWidth().semantics { contentDescription = t("todo.manage.newProject") },
                singleLine = true, textStyle = Sb.type.text.copy(color = Sb.colors.text), cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { add() }),
            )
        }
        if (name.isNotBlank()) SbIconButton(Lucide.ArrowUp, t("app.add"), ::add, tint = Sb.colors.accent, iconSize = 20.dp)
    }
}
