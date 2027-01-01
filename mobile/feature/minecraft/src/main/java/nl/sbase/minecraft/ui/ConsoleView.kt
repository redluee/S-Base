package nl.sbase.minecraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SendHorizontal
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics

private val SUGGESTIONS = listOf("list", "say ", "whitelist add ", "time set day", "weather clear", "save-all", "tp ", "give ")

/** The last lines of the log. Follows along unless the user scrolled up. */
@Composable
internal fun ConsoleView(slug: String, lines: List<String>, canType: Boolean, full: Boolean, modifier: Modifier = Modifier) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val api = rememberApi()
    val online = rememberOnline()
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var command by rememberSaveable { mutableStateOf("") }
    val sent = remember { mutableStateListOf<String>() }
    // Index 0 is the newest line, at the bottom.
    val atEnd = list.firstVisibleItemIndex <= 1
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
            } catch (error: nl.sbase.core.net.ApiException) {
                if (command.isEmpty()) command = text
                throw error
            }
        }
    }

    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF0B0B0C), RoundedCornerShape(Sb.colors.controlRadius))) {
            if (lines.isEmpty()) Text(t("minecraft.app.noLines"), Modifier.align(Alignment.Center), style = Sb.type.small, color = Sb.colors.muted)
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(12.dp), reverseLayout = true) {
                    items(lines.asReversed()) { line ->
                        Text(line, style = Sb.type.small.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp), color = colorOf(line))
                    }
                }
            }
            if (!atEnd) SbIconButton(
                Lucide.ArrowDown, t("minecraft.app.toEnd"), { scope.launch { list.animateScrollToItem(0) } },
                Modifier.align(Alignment.BottomEnd).padding(8.dp), fill = Sb.colors.raised,
            )
        }
        if (full) {
            if (canType && online) ChipRow(Modifier.padding(top = 8.dp), PaddingValues(0.dp)) {
                for (text in (sent.take(5) + SUGGESTIONS).distinct()) SbChip(text.trim(), false, { command = text })
            }
            SbField(
                command, { command = it.take(500) }, t("Type a command..."), Modifier.padding(top = 4.dp).fillMaxWidth(), enabled = canType && online,
                hint = if (online && !canType) t("minecraft.app.consoleOffline") else null,
                textStyle = Sb.type.text.copy(fontFamily = FontFamily.Monospace, fontSize = 16.sp),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Send),
                actions = KeyboardActions { send() },
                trailing = { SbIconButton(Lucide.SendHorizontal, t("minecraft.app.send"), ::send, enabled = canType && online && command.isNotBlank(), iconSize = 20.dp) },
            )
        }
    }
}

@Composable
private fun colorOf(line: String): Color = when {
    "ERROR" in line || "FATAL" in line || "Exception" in line -> Sb.colors.danger
    "WARN" in line -> Sb.colors.warning
    else -> Color(0xFFC9CCD1)
}
