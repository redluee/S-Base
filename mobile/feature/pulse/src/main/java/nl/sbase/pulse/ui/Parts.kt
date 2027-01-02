package nl.sbase.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FullWindow
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap

internal val Small = RoundedCornerShape(10.dp)
internal val Soft = Color.White.copy(alpha = 0.1f)
internal val Border = Color.White.copy(alpha = 0.2f)

/** `text-[0.8rem] font-medium`: the names of the figures and of the parts of an account. */
internal val caption @Composable get() = Sb.type.text.copy(fontSize = 12.8.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.01.em)

@Composable
internal fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Soft))

@Composable
internal fun Head(text: String, detail: String? = null) = Row(Modifier.semantics { heading() }, Arrangement.spacedBy(8.dp)) {
    Text(text, Modifier.alignByBaseline(), style = Sb.type.title.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
    if (detail != null) Text(detail, Modifier.alignByBaseline(), style = Sb.type.text.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
}

/** The outline button of the web, with red letters. */
@Composable
internal fun RedButton(text: String, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) = Row(
    Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }.tap(enabled = enabled, shape = Small, onTap = onClick).background(Sb.colors.inset)
        .border(1.dp, Sb.colors.field, Small).heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.danger)
    Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.danger)
}

/** What [Asking] shows. */
internal class Question(val title: String, val text: String, val button: String, val icon: ImageVector, val danger: Boolean, val action: () -> Unit)

/** `components/ui/alert-dialog.tsx`: it is there at once, without moving. */
@Composable
internal fun Asking(question: Question, onClose: () -> Unit) = FullWindow(onClose, blur = 4.dp) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { onClose() } }, Alignment.Center) {
        Column(
            Modifier.padding(horizontal = 14.dp).widthIn(max = 384.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }
                .background(Tw.zinc900, shape).border(1.dp, Soft, shape).verticalScroll(rememberScrollState()).padding(24.dp).semantics { paneTitle = question.title },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(question.icon, null, Modifier.size(16.dp), tint = if (question.danger) Sb.colors.danger else Sb.colors.text)
                Text(question.title, Modifier.semantics { heading() }, style = Sb.type.title.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            }
            Text(question.text, Modifier.padding(top = 12.dp, bottom = 24.dp), style = Sb.type.text, color = Sb.colors.muted)
            FlowRow(
                Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                SbButton(t("app.cancel"), onClose, kind = ButtonKind.Ghost)
                SbButton(question.button, {
                    onClose()
                    question.action()
                }, kind = if (question.danger) ButtonKind.Destroy else ButtonKind.Primary)
            }
        }
    }
}
