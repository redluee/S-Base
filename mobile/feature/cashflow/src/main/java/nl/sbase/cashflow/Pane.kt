package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.X
import kotlin.String
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet

/**
 * A window of cashflow: what opened it at the top, what is in it, and its buttons, which stay in view at the bottom.
 * With a [lead] it is a record, otherwise a form or a question.
 */
@Composable
fun Pane(
    onClose: () -> Unit,
    title: String,
    subtitle: String? = null,
    lead: (@Composable () -> Unit)? = null,
    unsaved: Boolean = false,
    scrolls: Boolean = true,
    footer: (@Composable RowScope.(close: () -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val visit = remember { Visit() }
    SbSheet(
        onClose, Modifier.semantics { paneTitle = title }, title.takeIf { lead == null }, subtitle.takeIf { lead == null }, unsaved, scrolls = false,
    ) { close ->
        CompositionLocalProvider(LocalInWindow provides true, LocalVisit provides visit) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (lead != null) RecordHead(title, subtitle, lead, close)
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { content(close) }
                if (footer != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { footer(close) }
            }
        }
    }
}

/** It scrolls, though there is nothing to scroll, so that pulling it down closes the window too. */
@Composable
private fun RecordHead(title: String, subtitle: String?, lead: @Composable () -> Unit, close: () -> Unit) = Row(
    Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top,
) {
    Box(Modifier.comesIn(Entrance.Popped)) { lead() }
    Column(Modifier.weight(1f).heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
        Text(title, Modifier.semantics { heading() }, style = Sb.type.sheet, color = FinColors.strong)
        if (subtitle != null) Text(subtitle, style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Sb.colors.muted)
    }
    SbIconButton(Lucide.X, t("app.close"), close, size = 44.dp, iconSize = 16.dp, fill = Sb.colors.raised)
}

/** The one button under an opened record. */
@Composable
fun RowScope.EditButton(onClick: () -> Unit) = SbButton(t("Bewerken"), onClick, Modifier.weight(1f), ButtonKind.Primary, Lucide.Pencil, compact = true)

/** The buttons under a form or a question: leave it, or do it. */
@Composable
fun RowScope.Answers(
    text: String, close: () -> Unit, kind: ButtonKind = ButtonKind.Primary, enabled: Boolean = true, busy: Boolean = false, icon: ImageVector? = null,
    cancel: String = t("Annuleren"), onDo: () -> Unit,
) {
    SbButton(cancel, close, compact = true)
    SbButton(text, onDo, Modifier.weight(1f), kind, icon, enabled, busy, compact = true)
}
