package nl.sbase.minecraft.ui

import nl.sbase.core.ui.TwScale
import nl.sbase.core.ui.TwLight
import nl.sbase.core.ui.TwDark
import nl.sbase.core.ui.Accents
import androidx.compose.runtime.ReadOnlyComposable
import nl.sbase.core.ui.LastKnown
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import java.time.format.DateTimeFormatter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FieldLabel
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Identity
import nl.sbase.minecraft.MinecraftApi
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.cleanTypedSlug

/** The scale of the palette around the caller, so that the console and the map stay dark all over. */
internal val tw: TwScale @Composable @ReadOnlyComposable get() = if (Sb.colors.isLight) TwLight else TwDark

/** Tailwind colours that only this module uses. */
internal object Mc {
    private val isLight @Composable @ReadOnlyComposable get() = Sb.colors.isLight

    @Composable @ReadOnlyComposable private fun themed(dark: Long, light: Long) = Color(if (isLight) light else dark)

    val sky500 @Composable @ReadOnlyComposable get() = themed(0xFF00A6F4, 0xFF0069A8)
    val sky950 @Composable @ReadOnlyComposable get() = themed(0xFF052F4A, 0xFFDFF2FE)
    val cyan950 @Composable @ReadOnlyComposable get() = themed(0xFF053345, 0xFFCEFAFE)
    val red200 @Composable @ReadOnlyComposable get() = themed(0xFFFFC9C9, 0xFF82181A)
    val red950 @Composable @ReadOnlyComposable get() = themed(0xFF460809, 0xFFFFE2E2)
    val rose200 @Composable @ReadOnlyComposable get() = themed(0xFFFFCCD3, 0xFF8B0836)
    val rose300 @Composable @ReadOnlyComposable get() = themed(0xFFFFA1AD, 0xFF9C0034)
    val rose500 @Composable @ReadOnlyComposable get() = themed(0xFFFF2056, 0xFFC9003B)
    val rose950 @Composable @ReadOnlyComposable get() = themed(0xFF4D0218, 0xFFFFE4E6)
    val indigo400 @Composable @ReadOnlyComposable get() = themed(0xFF7C86FF, 0xFF432DD7)
    /** The background of the console and of the map, which stay dark. */
    val screen = Color(0xFF0C0C0C)
    val edge @Composable @ReadOnlyComposable get() = tw.white.copy(alpha = 0.1f)
    val thin @Composable @ReadOnlyComposable get() = tw.white.copy(alpha = 0.05f)

    /** What lies deeper than its card: black on black, a light tonal block on white. */
    @Composable @ReadOnlyComposable fun sunk(alpha: Float) = if (isLight) Sb.colors.inset else Color.Black.copy(alpha = alpha)
}

@Composable
internal fun rememberApi(): MinecraftApi = LocalCore.current.let { core -> remember(core) { MinecraftApi(core) } }

/** Without a connection: how old the state on the screen is, and why the buttons do nothing. */
@Composable
internal fun LastKnown(state: DocState<*>, modifier: Modifier = Modifier) = LastKnown(state, t("minecraft.app.needsConnection"), modifier)

private val SHORT = DateTimeFormatter.ofPattern("dd-MM-yyyy, HH:mm")

/** `dateStyle: "short", timeStyle: "short"` of the web. */
internal fun stamp(value: String?): String = Dates.moment(value)?.atZone(Dates.zone)?.format(SHORT) ?: "-"

/** A card of this module: `rounded-2xl bg-zinc-900 border-white/10`. */
@Composable
internal fun Panel(modifier: Modifier = Modifier, padding: Dp = 24.dp, gap: Dp = 0.dp, fill: Color = tw.zinc900, edge: Color = Mc.edge, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, edge, shape).padding(padding), Arrangement.spacedBy(gap), content = content)
}

/** A part of a card that is darker than the card. */
@Composable
internal fun Modifier.well(alpha: Float = 0.2f, edge: Color = Mc.thin): Modifier =
    clip(RoundedCornerShape(14.dp)).background(Mc.sunk(alpha)).border(1.dp, edge, RoundedCornerShape(14.dp))

@Composable
internal fun Line(color: Color = Mc.thin) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))

internal enum class Look(val weight: Int) {
    Brand(700), Dark(600), Raised(600), Wipe(700);

    val fill: Color
        @Composable get() = when (this) {
            Brand -> Sb.colors.accent
            Dark -> tw.zinc900
            Raised -> tw.zinc800
            Wipe -> Color(0xFFEC003F)
        }
    val ink: Color
        @Composable get() = when (this) {
            Brand -> Sb.colors.onAccent
            Dark, Raised -> tw.zinc200
            Wipe -> Color.White
        }
    val edge: Color @Composable get() = if (this == Dark) Mc.edge else Color.Transparent
}

/** The links and buttons that have their own colours in this module. The others are an `SbButton`. */
@Composable
internal fun McButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    look: Look = Look.Brand,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    tint: Color = look.ink,
) {
    val shape = RoundedCornerShape(10.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier.graphicsLayer {
            alpha = if (enabled && !busy) 1f else 0.5f
            translationY = if (pressed) 1.dp.toPx() else 0f
        }.clip(shape).background(look.fill).border(1.dp, look.edge, shape)
            .clickable(source, null, enabled && !busy, role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (busy) Spin(16.dp, look.ink) else if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(text, style = Sb.type.text.copy(fontWeight = FontWeight(look.weight), lineHeight = 1.2.em), color = look.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Spin(size: Dp, color: Color) {
    val turn = if (Sb.reducedMotion) null else rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "spin")
    Icon(Lucide.LoaderCircle, null, Modifier.size(size).graphicsLayer { rotationZ = turn?.value ?: 0f }, tint = color)
}

/** An icon in a coloured square. */
@Composable
internal fun IconTile(icon: ImageVector, size: Dp, color: Color, ink: Color = color, radius: Dp = 14.dp, glow: Dp = 0.dp) = Box(
    Modifier.size(size).drawBehind {
        if (glow > 0.dp) drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), center, this.size.width / 2 + glow.toPx()), this.size.width / 2 + glow.toPx(),
        )
    }.clip(RoundedCornerShape(radius)).background(color.copy(alpha = 0.15f)).border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(radius)),
    Alignment.Center,
) { Icon(icon, null, Modifier.size(size / 2), tint = ink) }

/** [large] is the one in the header of a server. */
@Composable
internal fun StatusBadge(online: Boolean, text: String = t(if (online) "Online" else "Offline"), large: Boolean = false, small: Boolean = false) {
    val shape = RoundedCornerShape(if (large || small) 10.dp else 8.dp)
    val color = if (online) tw.emerald400 else tw.zinc400
    val wide = large || small
    Row(
        Modifier.clip(shape).background(if (online) tw.emerald500.copy(alpha = 0.1f) else tw.zinc800)
            .border(1.dp, if (online) tw.emerald500.copy(alpha = 0.2f) else if (wide) Mc.edge else Mc.thin, shape)
            .padding(horizontal = if (wide) 12.dp else 8.dp, vertical = if (wide) 6.dp else 4.dp),
        Arrangement.spacedBy(if (wide) 8.dp else 6.dp), Alignment.CenterVertically,
    ) {
        StatusDot(online, if (wide) 8.dp else 6.dp)
        val style = if (large) Sb.type.text.copy(fontWeight = FontWeight.Bold) else if (small) Sb.type.small.copy(fontWeight = FontWeight.Bold) else tinyText(600)
        Text(text, style = style, color = color, maxLines = 1)
    }
}

/** `animate-pulse` */
@Composable
internal fun rememberPulse(on: Boolean): State<Float>? =
    if (!on || Sb.reducedMotion) null
    else rememberInfiniteTransition(label = "pulse").animateFloat(1f, 0.5f, infiniteRepeatable(tween(1_000, easing = PULSE), RepeatMode.Reverse), label = "pulse")

@Composable
private fun StatusDot(online: Boolean, size: Dp) {
    val pulse = rememberPulse(online)
    Box(Modifier.size(size).graphicsLayer { alpha = pulse?.value ?: 1f }.background(if (online) tw.emerald400 else tw.zinc500, CircleShape))
}

private val PULSE = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

/** `text-[10px]` */
@Composable
internal fun tinyText(weight: Int) = Sb.type.tiny.copy(fontSize = 10.sp, lineHeight = 1.5.em, fontWeight = FontWeight(weight))

/** `text-[11px] font-mono` */
@Composable
internal fun monoText(size: Int = 11) = Sb.type.mono.copy(fontSize = size.sp, lineHeight = 1.5.em)

@Composable
internal fun Tag(text: String, color: Color? = null, edge: Boolean = true, weight: Int = 700) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        text, Modifier.clip(shape).background(color?.copy(alpha = 0.1f) ?: if (edge) tw.zinc800 else Mc.sunk(0.4f))
            .border(1.dp, if (!edge) Color.Transparent else color?.copy(alpha = 0.2f) ?: Mc.thin, shape).padding(horizontal = 8.dp, vertical = 4.dp),
        style = tinyText(weight), color = color ?: if (edge) tw.zinc300 else tw.zinc400, maxLines = 1,
    )
}

@Composable
internal fun EngineTags(engine: String, version: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Tag(t(if (engine == "fabric") "Fabric" else "Vanilla").uppercase(), if (engine == "fabric") tw.amber400 else tw.emerald400)
    if (version.isNotEmpty()) Tag("V$version")
}

/** Name, version and so on with a dot between them. */
@Composable
internal fun Facts(vararg facts: @Composable () -> Unit) = FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(4.dp)) {
    facts.forEachIndexed { index, fact ->
        fact()
        if (index < facts.lastIndex) Text("•", style = Sb.type.small, color = tw.zinc400)
    }
}

/** What a part shows when there is nothing in it. */
@Composable
internal fun NothingHere(icon: ImageVector, text: String, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) =
    Panel(modifier, 48.dp, fill = tw.zinc900.copy(alpha = 0.5f)) {
        Icon(icon, null, Modifier.align(Alignment.CenterHorizontally).size(48.dp), tint = tw.zinc600)
        Text(text, Modifier.fillMaxWidth().padding(top = 16.dp), style = Sb.type.title, color = tw.zinc400, textAlign = TextAlign.Center)
        more()
    }

/** One of a row of tabs with an icon. [solid] fills the chosen one with the accent. */
@Composable
internal fun IconTab(text: String, icon: ImageVector?, chosen: Boolean, modifier: Modifier = Modifier, solid: Boolean = false, count: Int? = null, onTap: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(10.dp)).background(if (!chosen) Color.Transparent else if (solid) Sb.colors.accent else tw.zinc800)
        .tap(role = Role.Tab, scale = 1f, onTap = onTap).semantics { selected = chosen }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    val ink = if (!chosen) tw.zinc400 else if (solid) Sb.colors.onAccent else Sb.colors.accent
    if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = ink)
    Text(text, if (solid) Modifier.weight(1f, fill = false) else Modifier, style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (count != null) Text("$count", Modifier.background(Mc.sunk(0.3f), CircleShape).padding(horizontal = 8.dp, vertical = 1.dp), style = tinyText(700), color = ink)
}

/** A dialog in the middle with its own title, as the web has in this module. */
@Composable
internal fun McDialog(title: String, onClose: () -> Unit, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) = SbModal(onClose) {
    Panel(Modifier.widthIn(max = 448.dp), gap = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = Sb.colors.accent)
            Text(title, Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontWeight = FontWeight.Bold))
        }
        content()
    }
}

@Composable
internal fun IdentityFields(identity: Identity, onChange: (Identity) -> Unit) {
    SbField(
        identity.name, { onChange(identity.named(it.take(64))) }, t("Server name"), placeholder = t("Mijn Minecraft Server"),
        keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    SbField(
        identity.slug, { onChange(identity.slugged(it)) }, t("Server slug"), placeholder = t("mijn-server"),
        error = if (identity.slug.isNotEmpty() && cleanTypedSlug(identity.slug).length < 3) t("3-32 tekens (alleen kleine letters, cijfers en koppeltekens)") else null,
        hint = t("Slug must be 3-32 chars, lowercase, hyphens only."),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    )
}

/** The newest version is chosen until the user picks one. Without the list a version can be typed. */
@Composable
internal fun VersionAndEngine(chosen: () -> String, onVersion: (String) -> Unit, engine: String, onEngine: (String) -> Unit) {
    val versions by rememberDoc(MinecraftDocs.versions)
    val list = versions.data.orEmpty()
    val version = chosen()
    // Asked again in the effect: an import may just have found the version in the folder.
    LaunchedEffect(list) { if (chosen().isEmpty()) list.firstOrNull()?.let(onVersion) }
    if (list.isNotEmpty()) SelectField(version, (if (version in list || version.isEmpty()) list else listOf(version) + list).map { it to it }, onVersion, t("Game version"))
    else SbField(
        version, { onVersion(it.trim().take(32)) }, t("Game version"), placeholder = "1.21.1",
        hint = if (versions.isLoading) t("minecraft.app.loading") else t("minecraft.app.versionsMissing"),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
    Column {
        FieldLabel(t("Engine"))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            for ((option, color) in listOf("vanilla" to tw.emerald500, "fabric" to tw.amber500)) {
                val on = engine == option
                val shape = RoundedCornerShape(10.dp)
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(shape).background(if (on) color else Sb.colors.inset).border(1.dp, if (on) color else Sb.colors.field, shape)
                        .tap(role = Role.RadioButton, scale = 1f) { onEngine(option) }.semantics { selected = on },
                    Alignment.Center,
                ) { Text(t(if (option == "fabric") "Fabric" else "Vanilla"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = if (on) Accents.inkOn(color) else tw.white) }
            }
        }
    }
}
