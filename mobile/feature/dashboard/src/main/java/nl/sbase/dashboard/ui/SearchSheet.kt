package nl.sbase.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.CornerDownLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.X
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.Command
import nl.sbase.dashboard.commandsFor
import nl.sbase.dashboard.filterCommands

/** Opens any module or page by name; what the command menu is on the web. The search key opens the first result. */
@Composable
internal fun SearchSheet(modules: List<AppModule>, onClose: () -> Unit, onOpen: (Command) -> Unit) {
    var query by remember { mutableStateOf("") }
    val commands = remember(modules) { commandsFor(modules) }
    val results = remember(commands, query) { filterCommands(commands, query) }
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }
    SbSheet(onClose, scrolls = false) { close ->
        val pick: (Command) -> Unit = {
            close()
            onOpen(it)
        }
        QueryField(query, { query = it }) { results.firstOrNull()?.let(pick) }
        LazyColumn(Modifier.fillMaxWidth().height(420.dp).weight(1f, fill = false), list) {
            if (results.isEmpty()) item {
                Text(t("dashboard.search.empty", "query" to query.trim()), Modifier.padding(vertical = 24.dp), style = Sb.type.text, color = Sb.colors.muted)
            }
            itemsIndexed(results, { _, command -> command.id }) { index, command -> CommandRow(command, index == 0 && query.isNotBlank()) { pick(command) } }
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
    BasicTextField(
        query, onChange, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = placeholder },
        singleLine = true,
        textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = 17.sp),
        cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(Sb.colors.raised).padding(start = 18.dp, end = 4.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.Search, null, Modifier.size(20.dp), tint = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, style = Sb.type.text.copy(fontSize = 17.sp), color = Sb.colors.muted, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, iconSize = 18.dp)
            }
        },
    )
}

@Composable
private fun CommandRow(command: Command, first: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().tap(shape = shape, onTap = onClick).background(if (first) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        val module = command.module
        if (module != null) ModuleBadge(module, size = 38.dp)
        else Box(Modifier.size(38.dp).background(Sb.colors.raised, RoundedCornerShape(11.dp)), Alignment.Center) {
            Icon(if (command.href == "/sync") Lucide.RefreshCw else Lucide.Settings, null, Modifier.size(19.dp), tint = Sb.colors.text)
        }
        Box(Modifier.weight(1f)) {
            androidx.compose.foundation.layout.Column {
                Text(command.label, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(command.hint, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (first) Icon(Lucide.CornerDownLeft, null, Modifier.size(18.dp), tint = Sb.colors.muted)
        else if (module?.external == true) Icon(Lucide.ArrowUpRight, null, Modifier.size(18.dp), tint = Sb.colors.muted)
    }
}
