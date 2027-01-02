package nl.sbase.photos

import nl.sbase.core.ui.TwScale
import nl.sbase.core.ui.TwLight
import nl.sbase.core.ui.TwDark
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.tap

/** The Tailwind scale of the palette around the caller, so that what stays dark, such as the viewer or a cover, is dark all over. */
internal val tw: TwScale @Composable @ReadOnlyComposable get() = if (Sb.colors.isLight) TwLight else TwDark

/** `shared/icon-button.tsx`: the buttons of this module, which are not those of the other modules. */
enum class Tone { Primary, Neutral, Outline, Danger }

@Composable
fun ActionButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Tone = Tone.Neutral, icon: ImageVector? = null, enabled: Boolean = true, description: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(10.dp)
    val ink = when (tone) {
        Tone.Primary -> Sb.colors.onAccent
        Tone.Danger -> Sb.colors.danger
        else -> tw.white
    }
    val fill = when (tone) {
        Tone.Primary -> Sb.colors.accent
        Tone.Neutral -> if (pressed) tw.zinc700 else Sb.colors.raised
        Tone.Outline -> tw.white.copy(alpha = if (pressed) 0.1f else 0f)
        Tone.Danger -> Sb.colors.danger.copy(alpha = if (pressed) 0.1f else 0f)
    }
    val edge = when (tone) {
        Tone.Outline -> tw.white.copy(alpha = 0.2f)
        Tone.Danger -> Sb.colors.danger.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    Row(
        modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.5f }.clip(shape).background(fill).border(1.dp, edge, shape)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = ink)
        if (text.isNotEmpty()) Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An underlined link with a touch area of 44dp. */
@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = tw.white) = Box(
    modifier.heightIn(min = 44.dp).tap(shape = RoundedCornerShape(4.dp), scale = 1f, role = Role.Button, onTap = onClick), Alignment.CenterStart,
) { Text(text, style = Sb.type.text, color = color, textDecoration = TextDecoration.Underline) }

/** `shared/sheet-dialog.tsx`: a window in the middle of the page. */
@Composable
fun PhotoDialog(onClose: () -> Unit, title: String, scrolls: Boolean = true, unsaved: Boolean = false, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val confirm = rememberConfirm()
    fun leave() = if (unsaved) confirm(t("app.discardTitle"), t("app.discardText"), t("app.discard")) { onClose() } else onClose()
    SbModal(::leave) {
        val shape = RoundedCornerShape(18.dp)
        val limit = LocalConfiguration.current.screenHeightDp.dp * 0.85f
        Column(
            Modifier.widthIn(max = 512.dp).fillMaxWidth().heightIn(max = limit).clip(shape).background(Sb.colors.surface).border(1.dp, tw.white.copy(alpha = 0.1f), shape).padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = Sb.type.heading, color = tw.white)
                SbIconButton(Lucide.X, t("photos.close"), ::leave, size = 44.dp, iconSize = 20.dp)
            }
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)) { content(onClose) }
        }
    }
}

/** `shared/states.tsx` */
@Composable
fun Loading(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(vertical = 40.dp), Alignment.Center) { Spinner(24.dp, tw.zinc400) }

@Composable
fun Spinner(size: Dp, color: Color, modifier: Modifier = Modifier) {
    val turn = if (Sb.reducedMotion) null else rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "spin")
    Icon(Lucide.LoaderCircle, t("photos.loading"), modifier.size(size).graphicsLayer { rotationZ = turn?.value ?: 0f }, tint = color)
}

@Composable
fun LoadFailed(error: ApiException?, onRetry: () -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(vertical = 24.dp), Arrangement.spacedBy(12.dp)) {
    val text = if (error == null || error.isOffline) t("app.notOnPhone") else error.message ?: t("photos.loadFailed")
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.text, color = Sb.colors.danger)
    ActionButton(t("photos.retry"), onRetry, tone = Tone.Outline)
}

@Composable
fun Nothing(title: String, modifier: Modifier = Modifier, text: String? = null, action: (@Composable () -> Unit)? = null) =
    Column(modifier.widthIn(max = 380.dp).padding(vertical = 40.dp), Arrangement.spacedBy(8.dp), Alignment.Start) {
        Text(title, Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp), color = tw.white)
        if (text != null) Text(text, style = Sb.type.text, color = tw.zinc400)
        if (action != null) Box(Modifier.padding(top = 8.dp)) { action() }
    }

/** A photo with words over its darker lower part. */
@Composable
fun CoverCard(asset: Asset?, modifier: Modifier = Modifier, shade: Brush = photoShade, inset: PaddingValues = PaddingValues(16.dp), words: @Composable ColumnScope.() -> Unit) = SbTheme(SignalDark) {
    Box(modifier) {
        if (asset != null) AssetImage(asset, Modifier.fillMaxSize(), "screen") else Box(Modifier.fillMaxSize().background(Sb.colors.raised))
        Box(Modifier.fillMaxSize().background(shade))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(inset), content = words)
    }
}

/** The same icon with its shape filled, which Lucide has no icons for. */
val ImageVector.filled: ImageVector
    get() = solid.getOrPut(name) {
        ImageVector.Builder("$name.filled", defaultWidth, defaultHeight, viewportWidth, viewportHeight).apply {
            for (node in root) if (node is VectorPath) addPath(
                node.pathData, fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = node.strokeLineWidth,
                strokeLineCap = node.strokeLineCap, strokeLineJoin = node.strokeLineJoin,
            )
        }.build()
    }
private val solid = HashMap<String, ImageVector>()

/** A label in grey, as this module writes them. The field itself has the same name for screen readers. */
@Composable
fun QuietLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(bottom = 6.dp).clearAndSetSemantics { }, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em), color = Sb.colors.muted)

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = Sb.type.title.copy(fontWeight = FontWeight.SemiBold))

/** A round choice with an edge. */
@Composable
fun OutlinePill(text: String, onTap: () -> Unit, chosen: Boolean = false) = Box(
    Modifier.heightIn(min = 44.dp).clip(CircleShape).background(if (chosen) Sb.colors.raised else Color.Transparent).border(1.dp, tw.white.copy(alpha = 0.1f), CircleShape)
        .tap(shape = CircleShape, scale = 1f, onTap = onTap).semantics { selected = chosen }.padding(horizontal = 16.dp),
    Alignment.Center,
) { Text(text, style = Sb.type.text) }

@Composable
fun Pills(modifier: Modifier = Modifier, content: @Composable () -> Unit) = FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { content() }
