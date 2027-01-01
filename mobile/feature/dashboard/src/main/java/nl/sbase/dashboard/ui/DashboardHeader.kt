package nl.sbase.dashboard.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SlidersHorizontal
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SyncHint
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.Signal

@Composable
internal fun TopRow(onEdit: () -> Unit, onCover: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo()
        Spacer(Modifier.weight(1f))
        SyncHint()
        OverflowMenu(
            listOf(MenuItem(t("dashboard.layout.edit"), Lucide.LayoutGrid, onClick = onEdit), MenuItem(t("dashboard.cover.settings"), Lucide.Image, onClick = onCover)),
            t("dashboard.app.menu"), Lucide.SlidersHorizontal,
        )
        SbIconButton(Lucide.Settings, t("dashboard.app.settings"), onSettings)
    }
}

/** The sign of S-Base, from `frontend/public/logo.svg`. */
@Composable
private fun Logo() {
    val color = Color(0xFF00BFA5)
    Canvas(Modifier.size(60.dp, 20.dp).semantics { contentDescription = "S-Base" }) {
        val unit = size.height / 68f
        drawCircle(color, 24.5f * unit, Offset(34f * unit, 34f * unit), style = Stroke(19f * unit))
        drawCircle(color, 34f * unit, Offset(170f * unit, 34f * unit))
        drawRect(color, Offset(67f * unit, 26f * unit), Size(102f * unit, 16f * unit))
    }
}

@Composable
internal fun Greeting(greeting: String, date: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(greeting, Modifier.semantics { heading() }, style = Sb.type.display)
    Text(date, style = Sb.type.text, color = Color.White.copy(alpha = 0.78f))
}

/** The few things that want attention; they scroll sideways when they do not fit. */
@Composable
internal fun Signals(signals: List<Signal>, edge: Dp, onOpen: (String) -> Unit) {
    val label = t("dashboard.signals")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = edge).semantics { contentDescription = label },
        Arrangement.spacedBy(8.dp),
    ) {
        for (signal in signals) {
            val module = Modules.byId(signal.module) ?: continue
            Box(Modifier.heightIn(min = 48.dp), Alignment.Center) {
                Row(
                    Modifier.tap(shape = CircleShape) { onOpen(signal.module) }.background(Color(0xB8101012))
                        .border(1.dp, if (signal.urgent) Sb.colors.danger.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f), CircleShape)
                        .heightIn(min = 40.dp).padding(horizontal = 14.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Icon(module.icon, null, Modifier.size(16.dp), tint = if (signal.urgent) Sb.colors.danger else module.color)
                    Text(signal.text, style = Sb.type.label, maxLines = 1)
                }
            }
        }
    }
}

/** The search within reach of the thumb; while the tiles are being arranged, what belongs to that. */
@Composable
internal fun BoxScope.BottomBar(editing: Boolean, low: Boolean, hint: String, onSearch: () -> Unit, onReset: () -> Unit, onDone: () -> Unit) {
    val calm = Sb.reducedMotion
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            // On a low screen the bar stands in the corner and the page stays in sight behind it.
            .then(if (low) Modifier else Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xD9000000), 1f to Color.Black)))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp),
        if (low) Alignment.BottomEnd else Alignment.Center,
    ) {
        AnimatedContent(
            editing,
            transitionSpec = { if (calm) fadeIn() togetherWith fadeOut() else (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut()) },
            contentAlignment = Alignment.BottomCenter, label = "bottom",
        ) { isEditing ->
            val bar = Modifier.widthIn(max = if (low) 300.dp else 560.dp).fillMaxWidth()
            if (isEditing) Column(
                bar.background(Color(0xFF1E1E21), RoundedCornerShape(24.dp)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp)).padding(12.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
            ) {
                Text(hint, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small, color = Sb.colors.muted)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    SbButton(t("dashboard.layout.reset"), onReset, Modifier.weight(1.3f), compact = true)
                    SbButton(t("dashboard.layout.done"), onDone, Modifier.weight(1f), ButtonKind.Primary)
                }
            } else SearchPill(bar, onSearch)
        }
    }
}

@Composable
private fun SearchPill(modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.tap(label = t("dashboard.search.open"), shape = CircleShape, onTap = onClick).background(Color(0xFF232326))
        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape).heightIn(min = 56.dp).padding(horizontal = 20.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Icon(Lucide.Search, null, Modifier.size(20.dp), tint = Sb.colors.text)
    Text(t("dashboard.search.placeholder"), style = Sb.type.text, color = Sb.colors.muted)
}
