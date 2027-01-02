package nl.sbase.minor.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CornerDownRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.SquareCheckBig
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.CriterionInput
import nl.sbase.minor.EvidenceInput
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.rememberMinorActions

/** Lines of text with one level of indent. Enter goes on with the next line. [onReset] brings the standard ones back. */
@Composable
internal fun CriteriaEditor(title: String, items: List<CriterionInput>, onChange: (List<CriterionInput>) -> Unit, onReset: (() -> Unit)? = null, about: String? = null) {
    val haptics = rememberHaptics()
    val ink = LocalInk.current
    var focusAt by remember { mutableIntStateOf(-1) }
    fun insert(at: Int, indent: Int) {
        onChange(items.take(at) + CriterionInput(indent = indent) + items.drop(at))
        focusAt = at
    }
    // With an explanation it is a part of its window, without one a block of its own.
    val frame: @Composable (@Composable ColumnScope.() -> Unit) -> Unit =
        if (about != null) { inner -> Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = inner) } else { inner -> Well(padding = 12.dp, gap = 12.dp, content = inner) }
    frame {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (about != null) Icon(Lucide.SquareCheckBig, null, Modifier.size(16.dp), tint = ink.brand)
                Text(title, style = type(14, 700), color = ink.zinc200)
                Count("${items.size}")
            }
            Flow(gap = 16.dp, row = 0.dp) {
                if (onReset != null) TextButton(t("Standaard herladen"), null, onReset, ink.zinc400)
                TextButton(t("Criterium"), Lucide.Plus, { insert(items.size, 0) })
                TextButton(t("Subtaak"), Lucide.CornerDownRight, { insert(items.size, 1) }, ink.brand.copy(alpha = 0.8f))
            }
        }
        if (about != null) Text(about, style = type(11), color = ink.zinc400)
        if (items.isEmpty()) Text(t("Geen criteria opgegeven."), style = type(14).copy(fontStyle = FontStyle.Italic), color = ink.zinc500)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { index, item ->
                key(index) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(focusAt) {
                        if (focusAt == index) {
                            runCatching { focus.requestFocus() }
                            focusAt = -1
                        }
                    }
                    val isSub = item.indent > 0
                    val edge = ink.brand.copy(alpha = 0.4f)
                    Row(
                        if (isSub) Modifier.padding(start = 8.dp).drawBehind { drawRect(edge, size = Size(2.dp.toPx(), size.height)) }.padding(start = 6.dp) else Modifier,
                        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                    ) {
                        Text(if (isSub) "↳" else "${index + 1}.", Modifier.width(20.dp), style = mono(12), color = ink.zinc500, textAlign = TextAlign.Center)
                        Field(
                            item.text, { text -> onChange(items.mapIndexed { at, one -> if (at == index) one.copy(text = text.replace('\n', ' ')) else one }) },
                            t(if (isSub) "Subtaak omschrijving..." else "Criterium omschrijving..."), Modifier.weight(1f).focusRequester(focus),
                            placeholder = t(if (isSub) "Subtaak omschrijving..." else "Criterium omschrijving..."), maxLines = 5, showLabel = false, fill = ink.zinc900,
                            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                            actions = KeyboardActions(onNext = { if (item.text.isNotBlank()) insert(index + 1, item.indent) else defaultKeyboardAction(ImeAction.Next) }),
                        )
                        Glyph(
                            Lucide.CornerDownRight, t(if (isSub) "Terugspringen naar hoofdtaak" else "Inspringen als subtaak"),
                            { haptics.tick(); onChange(items.mapIndexed { at, one -> if (at == index) one.copy(indent = if (isSub) 0 else 1) else one }) },
                            Modifier.width(36.dp).background((if (isSub) ink.brand.copy(alpha = 0.1f) else Color.Transparent).eased(), Small),
                            tint = if (isSub) ink.brand else ink.zinc500,
                        )
                        Glyph(Lucide.X, t("Verwijderen"), { onChange(items.filterIndexed { at, _ -> at != index }) }, Modifier.width(32.dp), ink.zinc500)
                    }
                }
            }
        }
    }
}

/** How many, next to a title. */
@Composable
internal fun Count(text: String) =
    Text(text, Modifier.background(LocalInk.current.zinc900, Small).padding(horizontal = 8.dp, vertical = 2.dp), style = mono(12, 500), color = LocalInk.current.zinc400)

/** A button that is only an icon and a word. */
@Composable
internal fun TextButton(text: String, icon: ImageVector?, onClick: () -> Unit, color: Color = LocalInk.current.brand, size: Dp = 16.dp) = Row(
    Modifier.tap(shape = Small, onTap = onClick).heightIn(min = 44.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(size), tint = color)
    Text(text, style = type(12, 500), color = color)
}

@Composable
internal fun EvidenceEditor(items: List<EvidenceInput>, onChange: ((List<EvidenceInput>) -> List<EvidenceInput>) -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    var adding by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { file ->
        minor.submit(MinorChanges.upload(file))
        onChange { it + EvidenceInput("document", file.name, file.url) }
    }
    fun edit(index: Int, item: EvidenceInput) = onChange { list -> list.mapIndexed { at, one -> if (at == index) item else one } }
    Well(gap = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Bewijsstukken & resultaten (GitHub, Live URL, Document)"), Modifier.weight(1f), style = type(14, 700), color = ink.zinc200)
            TextButton(t("Document"), Lucide.Upload, { adding = true }, size = 14.dp)
            TextButton(t("Link"), Lucide.Plus, { onChange { it + EvidenceInput("github") } }, size = 14.dp)
        }
        items.forEachIndexed { index, item ->
            key(index) {
                Panel(padding = PaddingValues(10.dp), shape = Inner, fill = ink.zinc900.copy(alpha = 0.6f), edge = ink.faint, gap = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Select(
                            item.type, listOf("github", "document", "app", "link").map { it to t(evidenceName(it)) }, { edit(index, item.copy(type = it)) }, t("Type"),
                            Modifier.weight(1f), showLabel = false, fill = ink.zinc900,
                        )
                        Glyph(Lucide.X, t("Verwijderen"), { onChange { list -> list.filterIndexed { at, _ -> at != index } } })
                    }
                    Field(
                        item.title, { edit(index, item.copy(title = it)) }, t("Titel/Omschrijving"), placeholder = t("Titel/Omschrijving"), showLabel = false,
                        fill = ink.zinc900, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    if (item.url.startsWith("local-file:")) Text(t("minor.fileAdded"), style = type(12), color = ink.zinc400)
                    else Field(
                        item.url, { edit(index, item.copy(url = it)) }, t("Link"), placeholder = "https://... of /api/uploads/...", showLabel = false, isMono = true,
                        fill = ink.zinc900, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    )
                }
            }
        }
    }
    if (adding) FileSourceSheet(picker, { adding = false }, DOCUMENT_TYPES)
}
