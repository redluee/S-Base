package nl.sbase.minecraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SlidersVertical
import com.composables.icons.lucide.Swords
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.Property
import nl.sbase.minecraft.Section

/** `text-lg font-display font-bold` */
@Composable
private fun cardTitle() = Sb.type.heading.copy(fontSize = 18.sp, fontFamily = Sb.type.display.fontFamily, fontWeight = FontWeight.Bold)

/** `animate-in fade-in` */
private val FADE = Entrance(150, Motion.Ease)

@Composable
internal fun SavedPill() {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.enter(FADE).clip(shape).background(Tw.emerald500.copy(alpha = 0.1f)).border(1.dp, Tw.emerald500.copy(alpha = 0.2f), shape).padding(horizontal = 12.dp, vertical = 6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Lucide.Check, null, Modifier.size(14.dp), tint = Tw.emerald400)
        Text(t("Saved successfully!"), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Tw.emerald400)
    }
}

@Composable
internal fun RunningBanner() = Panel(padding = 16.dp, fill = Tw.amber500.copy(alpha = 0.1f), edge = Tw.amber500.copy(alpha = 0.2f)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Lucide.TriangleAlert, null, Modifier.size(20.dp), tint = Tw.amber400)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(t("Server is running"), style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Tw.amber200)
            Text(t("minecraft.properties.runningHint"), style = Sb.type.small, color = Tw.amber300.copy(alpha = 0.8f))
        }
    }
}

/** The tabs and the search field. */
@Composable
internal fun Filter(section: String?, onSection: (String?) -> Unit, custom: Int, query: String, onQuery: (String) -> Unit) = Panel(padding = 8.dp, gap = 8.dp) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(4.dp)) {
        SectionTab(t("All"), Lucide.SlidersVertical, section == null) { onSection(null) }
        for (one in Section.entries) SectionTab(t(one.short), ICONS.getValue(one), section == one.name) { onSection(one.name) }
        SectionTab("${t("Custom Properties")} ($custom)", Lucide.Plus, section == CUSTOM) { onSection(CUSTOM) }
    }
    SbField(
        query, onQuery, t("Search properties..."), Modifier.fillMaxWidth(), placeholder = t("Search properties..."), showLabel = false, fill = Color.Black.copy(alpha = 0.4f),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        leading = { Icon(Lucide.Search, null, Modifier.size(16.dp), tint = Tw.zinc500) },
        trailing = if (query.isEmpty()) null else ({ SbIconButton(Lucide.X, t("app.clear"), { onQuery("") }, tint = Tw.zinc400, size = 40.dp, iconSize = 16.dp) }),
    )
}

internal val ICONS = mapOf(Section.General to Lucide.Settings, Section.Gameplay to Lucide.Swords, Section.World to Lucide.Globe, Section.Performance to Lucide.Gauge)

@Composable
private fun SectionTab(text: String, icon: ImageVector, chosen: Boolean, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(14.dp)).background(if (chosen) Sb.colors.accent else Color.Transparent).tap(role = Role.Tab, scale = 1f, onTap = onTap).semantics { selected = chosen }
        .heightIn(min = 44.dp).padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val ink = if (chosen) Tw.zinc950 else Tw.zinc400
    Icon(icon, null, Modifier.size(14.dp), tint = ink)
    Text(text, style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1)
}

/** The fields of one part, under a title with its own icon. */
@Composable
internal fun SectionCard(section: Section, content: @Composable ColumnScope.() -> Unit) = Panel(gap = 24.dp) {
    val rules = section == Section.Gameplay
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val color = when (section) {
                Section.General -> Tw.sky400
                Section.Gameplay -> Sb.colors.accent
                Section.World -> Tw.emerald400
                Section.Performance -> Mc.indigo400
            }
            Icon(if (rules) Lucide.Gamepad2 else ICONS.getValue(section), null, Modifier.size(20.dp), tint = color)
            Text(t(section.title), Modifier.semantics { heading() }, style = if (rules) Sb.type.title.copy(fontWeight = FontWeight.Bold) else cardTitle(), color = if (rules) Tw.zinc200 else Tw.zinc100)
        }
        if (!rules) Line(Mc.edge)
    }
    content()
}

/** The lines that have no field of their own. */
@Composable
internal fun CustomCard(keys: List<String>, count: Int, properties: Map<String, String>, enabled: Boolean, lock: Lock?, onChange: (String, String?) -> Unit) = Panel(gap = 24.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.SlidersVertical, null, Modifier.size(20.dp), tint = Tw.purple400)
            Text(t("Custom Properties"), Modifier.weight(1f).semantics { heading() }, style = cardTitle(), color = Tw.zinc100)
            if (lock == null) Text(t("minecraft.properties.count", "count" to count), style = Sb.type.small, color = Tw.zinc400) else LockBadge(lock)
        }
        Line(Mc.edge)
    }
    AddForm(enabled) { key, value -> onChange(key, value) }
    if (keys.isEmpty()) Box(
        Modifier.fillMaxWidth().drawBehind {
            drawRoundRect(Mc.edge, cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
        }.padding(24.dp),
        Alignment.Center,
    ) { Text(t("No custom properties added."), style = Sb.type.small, color = Tw.zinc500, textAlign = TextAlign.Center) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (key in keys) Column(Modifier.fillMaxWidth().well(0.4f, Mc.edge).padding(12.dp), Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(key, Modifier.weight(1f).clearAndSetSemantics { }, style = monoText(), color = Sb.colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SbIconButton(Lucide.Trash2, "${t("Delete")} $key", { onChange(key, null) }, tint = Tw.zinc500, enabled = enabled, size = 44.dp, iconSize = 14.dp)
            }
            SbField(
                properties[key].orEmpty(), { onChange(key, it.take(256)) }, key, showLabel = false, enabled = enabled, textStyle = Sb.type.mono.copy(fontSize = 16.sp),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
        }
    }
}

@Composable
private fun AddForm(enabled: Boolean, onAdd: (String, String) -> Unit) = Column(Modifier.fillMaxWidth().well(0.3f, Mc.edge).padding(16.dp), Arrangement.spacedBy(12.dp)) {
    var key by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    val add = {
        if (key.isNotEmpty()) {
            onAdd(key, value.trim())
            key = ""
            value = ""
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Plus, null, Modifier.size(14.dp), tint = Sb.colors.accent)
        Text(t("Add Property"), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc200)
    }
    SbField(
        key, { typed -> key = typed.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it in "._-" }.take(64) }, t("Property Key (e.g. generate-settings)"),
        placeholder = t("Property Key (e.g. generate-settings)"), showLabel = false, enabled = enabled, textStyle = Sb.type.mono.copy(fontSize = 16.sp),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
    )
    SbField(
        value, { value = it.take(256) }, t("Property Value"), placeholder = t("Property Value"), showLabel = false, enabled = enabled, textStyle = Sb.type.mono.copy(fontSize = 16.sp),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done), actions = KeyboardActions { add() },
    )
    McButton(t("Add"), add, Modifier.fillMaxWidth(), Look.Raised, enabled = enabled && key.isNotEmpty())
}

@Composable
internal fun DangerCard(slug: String, server: McServer?, online: Boolean) {
    val api = rememberApi()
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var open by remember { mutableStateOf(false) }
    var withFiles by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Panel(gap = 24.dp, fill = Mc.rose950.copy(alpha = 0.2f), edge = Mc.rose500.copy(alpha = 0.3f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.TriangleAlert, null, Modifier.size(20.dp), tint = Tw.rose400)
            Column(Modifier.weight(1f)) {
                Text(t("Danger Zone"), Modifier.semantics { heading() }, style = cardTitle(), color = Mc.rose200)
                Text(t("Irreversible actions that affect this server."), style = Sb.type.small, color = Mc.rose300.copy(alpha = 0.7f))
            }
        }
        Line(Mc.rose500.copy(alpha = 0.2f))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t("Delete Server"), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc100)
            Text(t("Permanently remove this server from the overview and optionally delete world and configuration files."), style = Sb.type.small, color = Tw.zinc400)
            McButton(t("Delete Server"), { open = true }, Modifier.padding(top = 12.dp), Look.Wipe, Lucide.Trash2, enabled = online && server != null)
        }
    }
    if (open && server != null) {
        var typed by remember { mutableStateOf("") }
        SbSheet({ open = false }, title = "${t("Delete Server")}: ${server.displayName}") {
            SbSwitch(t("minecraft.app.alsoFiles"), withFiles, { withFiles = it }, detail = t("minecraft.delete.filesHint"))
            if (withFiles) SbField(
                typed, { typed = it }, t("minecraft.app.typeSlug", "slug" to slug),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
            )
            SbButton(t(if (withFiles) "minecraft.delete.filesWipe" else "Delete Server"), {
                busy = true
                actions.live({ busy = false }) {
                    api.delete(slug, withFiles)
                    open = false
                    navigate(HOME)
                }
            }, Modifier.fillMaxWidth(), ButtonKind.Destroy, Lucide.Trash2, enabled = !withFiles || typed.trim() == slug, busy = busy)
        }
    }
}
