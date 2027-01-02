package nl.sbase.recipes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.recipes.IngredientMatch
import nl.sbase.recipes.IngredientRow
import nl.sbase.recipes.RECIPE_UNITS
import nl.sbase.recipes.RecipesDocs
import nl.sbase.recipes.StepRow
import nl.sbase.recipes.editable
import nl.sbase.recipes.matching
import nl.sbase.recipes.mostUsed
import nl.sbase.recipes.moved
import nl.sbase.recipes.parseIngredient
import nl.sbase.recipes.search
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem
import nl.sbase.core.ui.Tw

/** Names that go with what is typed: at once from the recipes on the phone, then from the server when there is a connection. */
@Composable
internal fun rememberIngredientNames(typed: String, others: List<String>): List<String> {
    val core = LocalCore.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val known by produceState(emptyList<String>()) {
        val rows = core.store.peek(RecipesDocs.recipes).orEmpty()
        value = RecipesDocs.details(core.store, rows).values.flatMap { recipe -> recipe.ingredients.map { it.name } }.mostUsed()
    }
    val query = typed.trim()
    val remote by produceState(emptyList<String>(), query, online) {
        value = emptyList()
        if (query.length < 2 || !online) return@produceState
        delay(200)
        value = try {
            core.api.get<List<IngredientMatch>>("/ingredients/search?q=${android.net.Uri.encode(query)}").map { it.name }
        } catch (_: ApiException) {
            emptyList()
        }
    }
    return remember(known, remote, query, others) { matching((known + remote).distinct() - others.toSet(), query, 6) }
}

/** `ingredient-enter` and `ingredient-exit` of `recipe-form.tsx`. */
private val RowEnter = Entrance(250, Motion.EaseOut, y = (-8).dp, scaleX = 0.97f, scaleY = 0.97f)
private const val ROW_EXIT = 200
private const val ROW_STAGGER = 30

@Composable
internal fun IngredientsCard(
    rows: List<IngredientRow>, problems: Map<String, String>, wanted: String?, onWanted: (String?) -> Unit, onEdit: ((List<IngredientRow>) -> List<IngredientRow>) -> Unit,
) {
    val haptics = rememberHaptics()
    val opening = remember { rows.mapIndexed { index, row -> row.id to index * ROW_STAGGER }.toMap() }
    fun add(after: Int = Int.MAX_VALUE) {
        val row = IngredientRow(UUID.randomUUID().toString())
        onEdit { it.toMutableList().apply { add((after.toLong() + 1).coerceAtMost(size.toLong()).toInt(), row) } }
        onWanted(row.id)
    }
    FormCard(t("Ingredients")) {
        if (rows.isEmpty()) NoRows(t("No ingredients yet."))
        ReorderableColumn(rows, { from, to -> onEdit { it.moved(from, to) } }, Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), onMove = { haptics.tick() }) { index, row, dragging ->
            key(row.id) {
                ReorderableItem {
                    val name = row.name.ifBlank { t("Ingredient") }
                    FormRow(dragging, opening[row.id] ?: 0, Modifier.longPressDraggableHandle(onDragStarted = { haptics.lift() }), onRemove = { onEdit { list -> list.filter { it.id != row.id } } }) { remove ->
                        IngredientFields(
                            row, rows.filter { it.id != row.id }.map { it.name.trim() }, problems[row.id], wanted == row.id, { onWanted(null) }, remove,
                            moves = { MoveButtons(name, index, rows.size) { by -> onEdit { it.moved(index, index + by) } } }, onNext = { add(index) },
                        ) { next -> onEdit { list -> list.map { if (it.id == row.id) next(it) else it } } }
                    }
                }
            }
        }
        AddButton(t("Add ingredient")) { add() }
    }
}

@Composable
internal fun StepsCard(rows: List<StepRow>, wanted: String?, onWanted: (String?) -> Unit, onEdit: ((List<StepRow>) -> List<StepRow>) -> Unit) {
    val haptics = rememberHaptics()
    fun add(after: Int) {
        val row = StepRow(UUID.randomUUID().toString())
        onEdit { it.toMutableList().apply { add((after + 1).coerceAtMost(size), row) } }
        onWanted(row.id)
    }
    FormCard(t("Steps")) {
        if (rows.isEmpty()) NoRows(t("No steps yet."))
        ReorderableColumn(rows, { from, to -> onEdit { it.moved(from, to) } }, Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), onMove = { haptics.tick() }) { index, row, dragging ->
            key(row.id) {
                ReorderableItem {
                    val name = "${t("Step")} ${index + 1}"
                    RowFrame(dragging, Modifier.longPressDraggableHandle(onDragStarted = { haptics.lift() })) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            StepNumber(index + 1, 28.dp, Modifier.draggableHandle(onDragStarted = { haptics.lift() }).semantics { contentDescription = t("recipes.grip", "name" to name) })
                            StepText(name, row.description, wanted == row.id, { onWanted(null) }, { add(index) }, Modifier.weight(1f)) { text ->
                                onEdit { list -> list.map { if (it.id == row.id) it.copy(description = text) else it } }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                RemoveButton(name) { onEdit { list -> list.filter { it.id != row.id } } }
                                MoveButtons(name, index, rows.size) { by -> onEdit { it.moved(index, index + by) } }
                            }
                        }
                    }
                }
            }
        }
        AddButton(t("Add step")) { add(rows.lastIndex) }
    }
}

@Composable
private fun NoRows(text: String) =
    Text(text, Modifier.fillMaxWidth().padding(vertical = 24.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)

@Composable
private fun AddButton(text: String, onClick: () -> Unit) = SbButton(text, onClick, Modifier.fillMaxWidth().padding(top = 12.dp), ButtonKind.Outline, Lucide.Plus)

/** Hold a row anywhere outside its fields to move it. */
@Composable
private fun RowFrame(dragging: Boolean, handle: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    val line = Sb.colors.line
    Box(
        handle.fillMaxWidth().background(if (dragging) Sb.colors.raised else Color.Transparent, shape).background(Tw.white.copy(alpha = 0.02f), shape)
            .border(1.dp, line.copy(alpha = line.alpha / 2), shape).padding(8.dp),
    ) { content() }
}

/** A row that drops in and leaves as on the web. */
@Composable
private fun FormRow(dragging: Boolean, delay: Int, handle: Modifier, onRemove: () -> Unit, content: @Composable (remove: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    val gone = remember { Animatable(0f) }
    Box(
        Modifier.enter(RowEnter, delay).graphicsLayer {
            alpha = 1 - gone.value
            translationY = -8.dp.toPx() * gone.value
            scaleX = 1 - 0.03f * gone.value
            scaleY = scaleX
        },
    ) {
        RowFrame(dragging, handle) {
            content {
                scope.launch {
                    if (!calm) gone.animateTo(1f, tween(ROW_EXIT, easing = Motion.EaseOut))
                    onRemove()
                }
            }
        }
    }
}

@Composable
private fun RemoveButton(name: String, onClick: () -> Unit) =
    SbIconButton(Lucide.X, t("recipes.removeRow", "name" to name), onClick, tint = Sb.colors.muted, size = 44.dp, iconSize = 14.dp)

@Composable
private fun MoveButtons(name: String, index: Int, count: Int, onMove: (Int) -> Unit) {
    val ink = Sb.colors.muted.copy(alpha = 0.6f)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val first = index == 0
        val last = index == count - 1
        SbIconButton(Lucide.ChevronUp, t("recipes.moveUp", "name" to name), { onMove(-1) }, Modifier.alpha(if (first) 0.5f else 1f), ink, enabled = !first, size = 44.dp, iconSize = 16.dp)
        SbIconButton(Lucide.ChevronDown, t("recipes.moveDown", "name" to name), { onMove(1) }, Modifier.alpha(if (last) 0.5f else 1f), ink, enabled = !last, size = 44.dp, iconSize = 16.dp)
    }
}

/** "400 g penne" in the name is understood too. Next on the keyboard goes to the amount, and from there to a new row. */
@Composable
private fun IngredientFields(
    row: IngredientRow, others: List<String>, problem: String?, takesFocus: Boolean, onFocused: () -> Unit, onRemove: () -> Unit,
    moves: @Composable () -> Unit, onNext: () -> Unit, onChange: ((IngredientRow) -> IngredientRow) -> Unit,
) {
    val haptics = rememberHaptics()
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    var typed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    // What is typed, so an amount may be half finished.
    var quantity by rememberSaveable { mutableStateOf(editable(row.quantity)) }
    val atAmount = problem != null && row.name.isNotBlank() && row.quantity <= 0
    LaunchedEffect(takesFocus) {
        if (!takesFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { (if (atAmount) amountFocus else nameFocus).requestFocus() }
        onFocused()
    }
    fun understand() {
        if (!typed) return
        typed = false
        val parsed = parseIngredient(row.name) ?: return
        quantity = editable(parsed.quantity)
        onChange { it.copy(name = parsed.name, quantity = parsed.quantity, unit = parsed.unit ?: it.unit) }
    }
    val suggestions = if (focused && typed) rememberIngredientNames(row.name, others) else emptyList()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            BoxWithConstraints(Modifier.weight(1f)) {
                SbField(
                    row.name, { text ->
                        typed = true
                        onChange { it.copy(name = text) }
                    },
                    t("Ingredient"),
                    Modifier.focusRequester(nameFocus).onFocusChanged {
                        if (focused && !it.isFocused) understand()
                        focused = it.isFocused
                    },
                    placeholder = t("Ingredient"), error = problem.takeIf { !atAmount }, showLabel = false,
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), actions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
                )
                SuggestList(suggestions.map { name ->
                    Suggestion(name) {
                        typed = false
                        haptics.tick()
                        onChange { it.copy(name = name) }
                        amountFocus.requestFocus()
                    }
                }, maxWidth)
            }
            OptionalButton(row.isOptional) { onChange { it.copy(isOptional = !it.isOptional) } }
            RemoveButton(row.name.ifBlank { t("Ingredient") }, onRemove)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
            SbField(
                quantity, { text ->
                    quantity = text
                    onChange { it.copy(quantity = Numbers.parse(text)?.takeIf { value -> value.isFinite() } ?: 0.0) }
                },
                t("Quantity"), Modifier.weight(1f).focusRequester(amountFocus), placeholder = t("Qty"), error = problem.takeIf { atAmount }, showLabel = false,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next), actions = KeyboardActions(onNext = { onNext() }),
            )
            val units = if (row.unit in RECIPE_UNITS) RECIPE_UNITS else RECIPE_UNITS + row.unit
            Choice(row.unit, units.map { it to t(it) }, { unit -> onChange { it.copy(unit = unit) } }, t("Unit"), Modifier.weight(1.2f))
            moves()
        }
    }
}

@Composable
private fun OptionalButton(selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val quick = tween<Color>(200, easing = Motion.InOut)
    val accent = Sb.colors.accent
    val fill by animateColorAsState(accent.copy(alpha = if (selected) 0.1f else 0f), quick, label = "optional")
    val edge by animateColorAsState(if (selected) accent else Sb.colors.line.copy(alpha = 0.06f), quick, label = "optionalEdge")
    val ink by animateColorAsState(if (selected) accent else Sb.colors.muted, quick, label = "optionalInk")
    val glow by animateFloatAsState(if (selected) 1f else 0f, tween(200, easing = Motion.InOut), label = "optionalGlow")
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(44.dp).drawBehind {
            if (glow > 0f) drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.28f * glow), Color.Transparent), center, size.width * 0.85f), size.width * 0.85f)
        }.tap(shape = shape, scale = 1f) {
            haptics.tick()
            onClick()
        }.background(Sb.colors.surface).background(fill).border(1.dp, edge, shape).semantics {
            contentDescription = t("Optional")
            this.selected = selected
        },
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.CircleDashed, null, Modifier.size(16.dp), tint = ink) }
}

/** The step is typed in the list itself. The next-key adds the following step. */
@Composable
private fun StepText(name: String, text: String, takesFocus: Boolean, onFocused: () -> Unit, onNext: () -> Unit, modifier: Modifier, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(takesFocus) {
        if (!takesFocus) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus.requestFocus() }
        onFocused()
    }
    val style = Sb.type.title.copy(fontWeight = FontWeight.Normal, lineHeight = 1.625.em)
    BasicTextField(
        text, onChange, modifier.focusRequester(focus).semantics { contentDescription = name },
        textStyle = style.copy(color = Sb.colors.text), cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { onNext() }),
        decorationBox = { field ->
            Box(Modifier.background(Sb.colors.inset, RoundedCornerShape(Sb.colors.controlRadius)).fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
                if (text.isEmpty()) Text("$name...", style = style, color = Sb.colors.muted)
                field()
            }
        },
    )
}
