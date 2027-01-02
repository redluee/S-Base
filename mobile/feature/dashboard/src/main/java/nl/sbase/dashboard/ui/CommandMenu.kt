package nl.sbase.dashboard.ui

import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.Squircle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import nl.sbase.core.ui.icons.Settings
import com.composables.icons.lucide.X
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FullWindow
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.enter
import nl.sbase.dashboard.Command
import nl.sbase.dashboard.commandsFor
import nl.sbase.dashboard.filterCommands
import nl.sbase.dashboard.show

/** Opens any module or page by name. The first result stands out: the search key opens it. */
@Composable
internal fun CommandMenu(modules: List<AppModule>, onClose: () -> Unit, onOpen: (Command) -> Unit) = FullWindow(onClose, blur = 4.dp) {
    var query by remember { mutableStateOf("") }
    val commands = remember(modules) { commandsFor(modules) }
    val results = remember(commands, query) { filterCommands(commands, query) }
    val list = rememberLazyListState()
    val name = t("dashboard.search.open")
    LaunchedEffect(query) { list.scrollToItem(0) }
    val veil = if (Sb.colors.isLight) Sb.colors.backdrop else Color.Black.copy(alpha = 0.8f)
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Box(Modifier.fillMaxSize().enter(Entrance(200, Motion.Out)).background(veil).pointerInput(Unit) { detectTapGestures { onClose() } })
        val shape = RoundedCornerShape(18.dp)
        val pick: (Command) -> Unit = {
            onClose()
            onOpen(it)
        }
        Column(
            Modifier.safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = maxOf(16.dp, maxHeight * 0.12f), bottom = 16.dp)
                .widthIn(max = 576.dp).fillMaxWidth().enter(Entrance(150, Motion.Ease, y = (-8).dp, scaleX = 0.95f, scaleY = 0.95f))
                .clip(shape).background(Sb.colors.surface).border(1.dp, Sb.colors.line, shape).pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = name },
        ) {
            QueryField(query, { query = it }) { results.firstOrNull()?.let(pick) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.line))
            if (results.isEmpty()) Text(
                t("dashboard.search.empty", "query" to query.trim()), Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 40.dp),
                style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center,
            ) else LazyColumn(Modifier.fillMaxWidth().heightIn(max = minOf(416.dp, this@BoxWithConstraints.maxHeight * 0.6f)).weight(1f, fill = false), list, PaddingValues(8.dp)) {
                itemsIndexed(results, { _, command -> command.id }) { index, command -> CommandRow(command, index == 0) { pick(command) } }
            }
        }
    }
}

@Composable
private fun QueryField(query: String, onChange: (String) -> Unit, onGo: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    val placeholder = t("dashboard.search.placeholder")
    val style = Sb.type.text.copy(color = Sb.colors.text, fontSize = 16.sp, lineHeight = 24.sp)
    BasicTextField(
        query, onChange, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = placeholder },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Sb.colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        decorationBox = { field ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Lucide.Search, null, Modifier.size(18.dp), tint = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, style = style, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (query.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, tint = Sb.colors.muted, iconSize = 16.dp)
            }
        },
    )
}

@Composable
private fun CommandRow(command: Command, first: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (first || pressed) Sb.colors.raised else Color.Transparent)
            .clickable(source, null, role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val module = command.module
        if (module != null) ModuleBadge(module, size = 32.dp)
        else Box(Modifier.size(32.dp).background(Tw.white.copy(alpha = 0.1f), Squircle(12.8.dp)), Alignment.Center) {
            Icon(if (command.href == "/sync") Lucide.RefreshCw else Lucide.Settings, null, Modifier.size(16.dp), tint = Sb.colors.text)
        }
        Column(Modifier.weight(1f)) {
            Text(command.label, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(command.hint, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (module?.external == true) Icon(Lucide.ArrowUpRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
    }
}
