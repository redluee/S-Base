package nl.sbase.minecraft.ui

import android.service.quicksettings.Tile
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Terminal
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Collector
import nl.sbase.minecraft.DEFAULT_JAVA_ARGS
import nl.sbase.minecraft.JavaArgs
import nl.sbase.minecraft.MEMORY_SIZES
import nl.sbase.minecraft.MEMORY_TAGS
import nl.sbase.minecraft.jarName

/** Memory and garbage collection, and the command that comes out of it. */
@Composable
internal fun MemoryPicker(line: String, engine: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    var args by remember { mutableStateOf(JavaArgs.parse(line)) }
    if (args.line() != line.trim() && JavaArgs.parse(line) != args) args = JavaArgs.parse(line)
    fun set(next: JavaArgs) {
        args = next
        onChange(next.line())
    }
    val byHand = { if (args.custom == null) set(JavaArgs(custom = args.line())) }

    Column(Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.6f }, Arrangement.spacedBy(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Head(
                Lucide.Cpu, t("RAM Allocation"), if (args.custom != null) t("Custom") else "${args.gigabytes}G RAM (-Xms${args.gigabytes}G -Xmx${args.gigabytes}G)",
                t("Select standard memory allocation or customize Java arguments for optimal server performance."),
            )
            val sizes: List<Int?> = MEMORY_SIZES + null
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pair in sizes.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    for (size in pair) {
                        val chosen = if (size == null) args.custom != null else args.custom == null && args.gigabytes == size
                        Tile(chosen, enabled, Modifier.weight(1f).fillMaxHeight(), 10.dp, { if (size == null) byHand() else set(args.copy(gigabytes = size, custom = null)) }) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(if (size == null) t("Custom") else "$size GB", style = Sb.type.text.copy(fontFamily = Sb.type.display.fontFamily, fontWeight = FontWeight.Bold), color = Tw.zinc100)
                                if (size == null) Icon(Lucide.Sparkles, null, Modifier.size(12.dp), tint = Sb.colors.accent)
                                else MEMORY_TAGS[size]?.let { SizeTag(t(it), chosen, size == 4) }
                            }
                            if (size == null) Text(t("Custom Java Args"), style = tinyText(400), color = Tw.zinc400)
                            else Text("-Xmx${size}G", style = monoText(10), color = Tw.zinc400)
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Head(
                Lucide.Zap, t("Garbage Collector & Performance"), if (args.custom != null) t("Custom") else t(args.collector.title),
                t("Optimized GC flags prevent tick stutter and maintain consistent 20 TPS."),
            )
            val ways: List<Collector?> = Collector.entries + null
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (way in ways) {
                    val chosen = if (way == null) args.custom != null else args.custom == null && args.collector == way
                    Tile(chosen, enabled, Modifier.fillMaxWidth(), 12.dp, { if (way == null) byHand() else set(args.copy(collector = way, custom = null)) }) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                            if (way == Collector.Aikar) Icon(Lucide.ShieldCheck, null, Modifier.size(14.dp), tint = Sb.colors.accent)
                            Text(t(way?.title ?: "Custom"), Modifier.weight(1f), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc100)
                            way?.badge?.let { CollectorTag(t(it), if (way == Collector.Aikar) Sb.colors.accent else Mc.sky500) }
                        }
                        Text(t(way?.text ?: "Custom Java Args"), Modifier.padding(top = 2.dp), style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal), color = Tw.zinc400)
                    }
                }
            }
        }
        val plain = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done)
        if (args.custom == null) SbField(
            args.extra, { set(args.copy(extra = it)) }, "${t("Additional Java Arguments")} (${t("Optional")})", enabled = enabled, textStyle = Sb.type.mono.copy(fontSize = 16.sp),
            placeholder = "-Duser.timezone=Europe/Amsterdam", hint = t("RAM and GC optimizations are configured automatically. Add extra JVM flags here."), keyboard = plain,
        ) else SbField(
            args.custom!!, { set(args.copy(custom = it)) }, t("Custom Java Arguments"), enabled = enabled, singleLine = false, minLines = 1, maxLines = 12, textStyle = Sb.type.mono.copy(fontSize = 16.sp),
            placeholder = "-Xms4G -Xmx4G", hint = t("Include -Xms and -Xmx memory flags and any custom JVM parameters."), keyboard = plain.copy(imeAction = ImeAction.Default),
        )
        Preview(args, engine)
    }
}

@Composable
private fun Head(icon: ImageVector, title: String, now: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.accent)
        Text(title, Modifier.weight(1f), style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em), color = Tw.zinc100)
        Text(now, Modifier.widthIn(max = 104.dp), style = monoText(), color = Tw.zinc400)
    }
    Text(text, style = Sb.type.small, color = Tw.zinc400)
}

@Composable
private fun Tile(chosen: Boolean, enabled: Boolean, modifier: Modifier, padding: Dp, onTap: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.heightIn(min = 44.dp).clip(shape).background(if (chosen) Sb.colors.accent.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.3f))
            .border(1.dp, if (chosen) Sb.colors.accent else Mc.edge, shape).tap(enabled, role = Role.RadioButton, shape = shape, scale = 1f, onTap = onTap).semantics { selected = chosen }.padding(padding),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), content = content,
    )
}

@Composable
private fun SizeTag(text: String, chosen: Boolean, recommended: Boolean) = Text(
    text,
    Modifier.clip(RoundedCornerShape(4.dp)).background(if (chosen) Sb.colors.accent else if (recommended) Sb.colors.accent.copy(alpha = 0.2f) else Tw.zinc800).padding(horizontal = 6.dp, vertical = 2.dp),
    style = tinyText(700).copy(fontSize = 9.sp), color = if (chosen) Tw.zinc950 else if (recommended) Sb.colors.accent else Tw.zinc400, maxLines = 1,
)

@Composable
private fun CollectorTag(text: String, color: Color) = Text(
    text, Modifier.clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.2f)).padding(horizontal = 6.dp, vertical = 2.dp),
    style = tinyText(700).copy(fontSize = 9.sp), color = color, maxLines = 1,
)

@Composable
private fun Preview(args: JavaArgs, engine: String) = Column(Modifier.fillMaxWidth().well(0.5f, Mc.edge).padding(12.dp), Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Terminal, null, Modifier.size(12.dp), tint = Sb.colors.accent)
        Text(t("Launch Command Preview"), Modifier.weight(1f), style = Sb.type.tiny.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc400)
        val active = if (args.custom != null) null else when (args.collector) {
            Collector.Aikar -> Lucide.ShieldCheck to "Aikar Flags Active"
            Collector.Zgc -> Lucide.Zap to "GenZGC Active"
            Collector.Standard -> null
        }
        if (active != null) {
            val color = if (args.collector == Collector.Zgc) Tw.sky400 else Sb.colors.accent
            Icon(active.first, null, Modifier.size(12.dp), tint = color)
            Text(t(active.second), style = tinyText(500), color = color)
        }
    }
    val brand = Sb.colors.accent
    val command = remember(args, engine, brand) {
        buildAnnotatedString {
            withStyle(SpanStyle(Tw.emerald400, fontWeight = FontWeight.Bold)) { append("java ") }
            withStyle(SpanStyle(brand.copy(alpha = 0.9f))) { append(args.line().ifEmpty { DEFAULT_JAVA_ARGS }) }
            withStyle(SpanStyle(Tw.sky400)) { append(" -jar ${jarName(engine)} nogui") }
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Text(
        command, Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Mc.thin, shape).heightIn(max = 112.dp).verticalScroll(rememberScrollState()).padding(10.dp),
        style = monoText(), color = Tw.zinc300,
    )
}
