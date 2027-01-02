package nl.sbase.lists.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import nl.sbase.core.app.LocalCore
import nl.sbase.core.ui.Markdown
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.lists.Kind

internal data class NoteBlock(val kind: Kind, val items: List<String>) {
    enum class Kind { Text, Bullets, Numbers }
}

private val BULLET = Regex("^\\s*[-*]\\s+(.*)$")
private val NUMBER = Regex("^\\s*\\d+[.)]\\s+(.*)$")

/** `motion/markdown-parser.ts`: lines are paragraphs, lines with a mark become one list. */
internal fun noteBlocks(source: String): List<NoteBlock> = buildList {
    for (line in source.lines()) {
        if (line.isBlank()) continue
        val bullet = BULLET.find(line)?.groupValues?.get(1)
        val number = if (bullet == null) NUMBER.find(line)?.groupValues?.get(1) else null
        val kind = if (bullet != null) NoteBlock.Kind.Bullets else if (number != null) NoteBlock.Kind.Numbers else NoteBlock.Kind.Text
        val last = lastOrNull()
        val text = bullet ?: number ?: line.trim()
        if (kind != NoteBlock.Kind.Text && last?.kind == kind) this[lastIndex] = last.copy(items = last.items + text)
        else add(NoteBlock(kind, listOf(text)))
    }
}

/** Notes are written by people and other apps, so their links go through the check of the app. */
@Composable
internal fun NoteText(source: String, modifier: Modifier = Modifier, color: Color = Sb.colors.text) {
    val core = LocalCore.current
    val context = LocalContext.current
    val links = remember(core, context) { object : UriHandler { override fun openUri(uri: String) = core.files.browse(context, uri) } }
    val blocks = remember(source) { noteBlocks(source) }
    val style = Sb.type.text.copy(lineHeight = 1.625.em)
    CompositionLocalProvider(LocalUriHandler provides links) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (block in blocks) Column {
                block.items.forEachIndexed { index, item ->
                    if (block.kind == NoteBlock.Kind.Text) Markdown(item, style = style, color = color)
                    else Row {
                        val bullets = block.kind == NoteBlock.Kind.Bullets
                        Text(if (bullets) "•" else "${index + 1}.", Modifier.width(20.dp).padding(end = if (bullets) 7.dp else 3.dp), style = style.copy(textAlign = TextAlign.End), color = color, maxLines = 1, softWrap = false)
                        Markdown(item, style = style, color = color)
                    }
                }
            }
        }
    }
}
