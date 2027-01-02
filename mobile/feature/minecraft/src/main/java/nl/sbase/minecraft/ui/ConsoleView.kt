package nl.sbase.minecraft.ui

import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.SendHorizontal
import com.composables.icons.lucide.Terminal
import kotlinx.coroutines.launch
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap

private val SUGGESTIONS = listOf("list", "say ", "whitelist add ", "time set day", "weather clear", "save-all", "tp ", "give ")

/** The height of the console and of the list of players. */
internal val PANEL_HEIGHT = 500.dp

/** The line at the top of a box that scrolls by itself. */
@Composable
internal fun PanelHead(icon: ImageVector, title: String, count: String? = null) = Column {
    Row(Modifier.fillMaxWidth().background(tw.zinc900).heightIn(min = 44.dp).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = tw.zinc400)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = tw.zinc400)
        if (count != null) Text(
            count, Modifier.clip(RoundedCornerShape(4.dp)).background(tw.zinc800).padding(horizontal = 8.dp, vertical = 2.dp),
            style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = tw.zinc300,
        )
    }
    Line(Mc.edge)
}

/** The last lines of the log. Follows along unless the user scrolled up. */
@Composable
internal fun ConsoleView(slug: String, lines: List<String>, running: Boolean, full: Boolean, modifier: Modifier = Modifier) =
    SbTheme(SignalDark) { Log(slug, lines, running, full, modifier) }

@Composable
private fun Log(slug: String, lines: List<String>, running: Boolean, full: Boolean, modifier: Modifier) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val api = rememberApi()
    val canType = rememberOnline() && running && full
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var command by rememberSaveable { mutableStateOf("") }
    val sent = remember { mutableStateListOf<String>() }
    // Index 0 is the newest line, at the bottom.
    val atEnd by remember { derivedStateOf { list.firstVisibleItemIndex <= 1 } }
    LaunchedEffect(lines) { if (atEnd && !list.isScrollInProgress) list.scrollToItem(0) }

    fun send() {
        val text = command.trim()
        if (text.isEmpty()) return
        command = ""
        haptics.tick()
        actions.live {
            try {
                api.command(slug, text)
                sent.remove(text)
                sent.add(0, text)
            } catch (error: ApiException) {
                if (command.isEmpty()) command = text
                throw error
            }
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().height(PANEL_HEIGHT).clip(shape).background(Mc.screen).border(1.dp, Mc.edge, shape)) {
        PanelHead(Lucide.Terminal, t("Console"))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (lines.isEmpty()) Text(t("minecraft.app.noLines"), Modifier.align(Alignment.Center), style = Sb.type.small, color = tw.zinc500)
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(16.dp), reverseLayout = true, verticalArrangement = Arrangement.Top) {
                    items(lines.asReversed()) { line -> Text(line, Modifier.fillMaxWidth(), style = monoText().copy(lineHeight = 1.375.em), color = colorOf(line)) }
                }
            }
            if (!atEnd) SbIconButton(
                Lucide.ArrowDown, t("minecraft.app.toEnd"), { scope.launch { list.animateScrollToItem(0) } },
                Modifier.align(Alignment.BottomEnd).padding(8.dp), fill = tw.zinc800, size = 44.dp, iconSize = 16.dp,
            )
        }
        Line(Mc.edge)
        Column(Modifier.fillMaxWidth().background(tw.zinc900).padding(8.dp), Arrangement.spacedBy(8.dp)) {
            if (canType) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                for (text in (sent.take(5) + SUGGESTIONS).distinct()) Box(
                    Modifier.heightIn(min = 44.dp).tap(scale = 1f) { command = text }, Alignment.Center,
                ) { Text(text.trim(), Modifier.clip(RoundedCornerShape(8.dp)).background(tw.zinc800).padding(horizontal = 10.dp, vertical = 6.dp), style = monoText(), color = tw.zinc300) }
            }
            SbField(
                command, { command = it.take(500) }, t("Type a command..."), Modifier.fillMaxWidth(), placeholder = t("Type a command..."), showLabel = false, enabled = canType,
                textStyle = Sb.type.mono.copy(fontSize = 16.sp),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Send),
                actions = KeyboardActions { send() },
                trailing = if (command.isBlank()) null else ({ SbIconButton(Lucide.SendHorizontal, t("minecraft.app.send"), ::send, enabled = canType, size = 40.dp, iconSize = 18.dp) }),
            )
        }
    }
}

@Composable
private fun colorOf(line: String): Color = when {
    "ERROR" in line || "FATAL" in line || "Exception" in line -> tw.red400
    "WARN" in line -> tw.amber300
    else -> tw.zinc300
}
