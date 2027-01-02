package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import kotlin.String
import kotlinx.serialization.Serializable
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap

/** A file as the form knows it: what the server has, or a copy on the phone that still has to be sent. */
@Serializable
data class Attached(val url: String, val name: String, val local: LocalFile? = null) {
    val isPdf get() = isPdf(name) || local?.mime == "application/pdf"
}

/** A receipt or contract: take a photo, pick one, or choose a PDF. Works without a connection. */
@Composable
fun AttachmentField(file: Attached?, onChange: (Attached?) -> Unit, label: String, fallbackName: String, onlyPdf: Boolean = false, showLabel: Boolean = true) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    var showing by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { picked ->
        if (onlyPdf && picked.mime != "application/pdf") notices.error(t("Alleen PDF-bestanden zijn toegestaan."))
        else onChange(Attached(picked.url, picked.name, picked))
    }
    val choose = { if (onlyPdf) picker.file(arrayOf("application/pdf")) else choosing = true }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showLabel) FieldName(label, optional = true)
        if (file == null) ChooseFile(t(if (onlyPdf) "cashflow.pdfHint" else "cashflow.receiptHint"), choose)
        else ChosenFile(file, { showing = true }, choose) { onChange(null) }
    }
    if (choosing) FileSourceSheet(picker, { choosing = false }, arrayOf("application/pdf", "image/*"))
    if (showing && file != null) DocumentDialog(file.name, { attachment(core, file.url, file.name.ifBlank { fallbackName }) }) { showing = false }
}

@Composable
private fun ChooseFile(hint: String, onChoose: () -> Unit) {
    val line = if (LocalFieldFill.current == null) Sb.colors.line else FinColors.ring
    Row(
        Modifier.fillMaxWidth().tap(scale = 0.96f, onTap = onChoose).dashed(line, 14.dp, 2.dp, 6.dp, 4.dp).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Upload, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        Column(Modifier.weight(1f)) {
            Text(t("cashflow.chooseFile"), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium))
            Text(hint, style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}

@Composable
private fun ChosenFile(file: Attached, onShow: () -> Unit, onReplace: () -> Unit, onRemove: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(LocalFieldFill.current ?: Sb.colors.raised, RoundedCornerShape(14.dp)).padding(start = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier.weight(1f).tap(label = file.name, onTap = onShow).heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (file.isPdf) Icon(Lucide.FileText, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        else SbImage(file.url, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
        Text(file.name, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    TextAction(t("cashflow.replaceFile"), onClick = onReplace)
    SbIconButton(Lucide.Trash2, t("cashflow.removeFile", "name" to file.name), onRemove, tint = Sb.colors.danger, iconSize = 16.dp, size = 44.dp)
}

/** A dashed edge: something that is not there yet. */
fun Modifier.dashed(color: Color, radius: Dp, width: Dp, dash: Dp, gap: Dp) = drawBehind {
    val edge = width.toPx()
    drawRoundRect(
        color, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), CornerRadius(radius.toPx()),
        Stroke(edge, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx()))),
    )
}
