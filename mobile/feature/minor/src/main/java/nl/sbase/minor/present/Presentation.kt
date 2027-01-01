package nl.sbase.minor.present

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.StickyNote
import com.composables.icons.lucide.X
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.SprintFull
import nl.sbase.minor.StoryType
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyType
import nl.sbase.minor.ui.Violet
import nl.sbase.minor.ui.sprintName
import nl.sbase.minor.ui.typeColor

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** The whole screen, without bars, that stays on. Everything goes back to how it was when leaving. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    val activity = LocalContext.current.activity()
    DisposableEffect(view, activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val orientation = activity.requestedOrientation
        view.keepScreenOn = true
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            bars.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = orientation
        }
    }
}

@Composable
fun PresentationScreen(id: Long) {
    val core = LocalCore.current
    val actions = rememberActions()
    val state by rememberDocById(id, MinorDocs::sprint)
    val types by rememberDoc(MinorDocs.types)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Loaded(state, { actions.refresh(MinorDocs.sprint(core.store.currentId(id))) }) { Show(it, types.data ?: DEFAULT_STORY_TYPES) }
    }
}

private enum class Panel { Overview, Criteria, Editor }

@Composable
private fun Show(sprint: SprintFull, types: List<StoryType>) {
    FullScreen()
    val back = LocalBack.current
    val context = LocalContext.current
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val stories = sprint.stories.filter(::isPresented)
    val pager = rememberPagerState { stories.size + 2 }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var notes by rememberSaveable { mutableStateOf(false) }
    var image by remember { mutableStateOf<SlideLink?>(null) }
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    val story = stories.getOrNull(pager.currentPage - 1)
    val accent = story?.let { typeColor(storyType(it.storyTypeCode, types)) } ?: Violet
    val focus = remember { FocusRequester() }
    fun go(page: Int) {
        if (page !in 0 until pager.pageCount) return
        touched++
        scope.launch { pager.animateScrollToPage(page) }
    }

    LaunchedEffect(touched, controls, panel, pager.currentPage) {
        if (!controls || panel != null) return@LaunchedEffect
        delay(3500)
        controls = false
    }
    LaunchedEffect(pager.settledPage) { haptics.tick() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler(image != null) { image = null }

    Box(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            val step = when (event.key) {
                Key.DirectionRight, Key.PageDown, Key.Spacebar, Key.MediaNext -> 1
                Key.DirectionLeft, Key.PageUp, Key.MediaPrevious -> -1
                else -> return@onPreviewKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) go(pager.currentPage + step)
            true
        }.pointerInput(Unit) { detectTapGestures { controls = !controls } },
    ) {
        Backdrop(accent, story?.storyTypeCode ?: if (pager.currentPage == 0) "INTRO" else "OUTRO")
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            when (page) {
                0 -> IntroSlide(sprint, stories, types, accent) { go(1) }
                stories.size + 1 -> OutroSlide(accent)
                else -> stories.getOrNull(page - 1)?.let { shown ->
                    StorySlide(shown, types, { image = it }, { minor.open(it.url, it.title) }, { panel = Panel.Criteria })
                }
            }
        }
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SbIconButton(Lucide.X, t("minor.stopPresenting"), back)
                    Text(sprintName(sprint.head), Modifier.weight(1f).padding(horizontal = 4.dp), style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (story != null) {
                        if (slideOf(story).notes.isNotEmpty()) SbIconButton(Lucide.StickyNote, t("minor.notes"), { notes = !notes }, tint = if (notes) accent else Sb.colors.text)
                        if (story.criteria.isNotEmpty()) SbIconButton(Lucide.ListChecks, t("Criteria"), { panel = Panel.Criteria })
                        SbIconButton(Lucide.Pencil, t("Presentatie bewerken"), { panel = Panel.Editor })
                    }
                    val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                    SbIconButton(Lucide.RotateCw, t("minor.turn"), {
                        touched++
                        context.activity()?.requestedOrientation = if (sideways) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    })
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SbIconButton(Lucide.ChevronLeft, t("Vorige"), { go(pager.currentPage - 1) }, enabled = pager.currentPage > 0)
                    SbIconButton(Lucide.LayoutGrid, t("minor.overview"), { panel = Panel.Overview })
                    Text("${pager.currentPage + 1} / ${pager.pageCount}", style = Sb.type.label)
                    SbIconButton(Lucide.ChevronRight, t("Volgende"), { go(pager.currentPage + 1) }, enabled = pager.currentPage < pager.pageCount - 1)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter)) {
            if (notes && story != null) slideOf(story).notes.ifEmpty { null }?.let {
                Text(it, Modifier.fillMaxWidth().background(Color(0xE6101010)).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = if (controls) 84.dp else 20.dp), style = Sb.type.text)
            }
            val progress by animateFloatAsState((pager.currentPage + 1f) / pager.pageCount, label = "progress")
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x22FFFFFF)).drawBehind { drawRect(accent, size = size.copy(width = size.width * progress)) })
        }
        image?.let { Lightbox(it, { image = null }) { minor.open(it.url, it.title) } }
    }

    when (panel) {
        Panel.Overview -> OverviewSheet(sprint, stories, types, pager.currentPage, { panel = null }, ::go)
        Panel.Criteria -> if (story != null) CriteriaSheet(story) { panel = null }
        Panel.Editor -> if (story != null) SlideEditor(story) { panel = null }
        null -> Unit
    }
}

private class Blob(val top: Float, val left: Float, val size: Float, val alpha: Float)

private val BACKDROPS = listOf(
    Blob(.18f, .18f, 680f, .44f) to Blob(.76f, .80f, 720f, .36f),
    Blob(.16f, .82f, 700f, .48f) to Blob(.78f, .16f, 640f, .38f),
    Blob(.74f, .78f, 720f, .46f) to Blob(.20f, .28f, 620f, .38f),
    Blob(.45f, .86f, 680f, .48f) to Blob(.15f, .14f, 620f, .38f),
    Blob(.80f, .48f, 700f, .48f) to Blob(.15f, .70f, 620f, .38f),
    Blob(.50f, .12f, 660f, .45f) to Blob(.18f, .76f, 720f, .38f),
    Blob(.68f, .24f, 680f, .46f) to Blob(.26f, .76f, 700f, .36f),
    Blob(.16f, .50f, 680f, .46f) to Blob(.76f, .82f, 680f, .36f),
)

private fun backdropOf(code: String) = when (code.uppercase()) {
    "INTRO" -> 0
    "US" -> 1
    "RS" -> 2
    "LS" -> 3
    "BUG", "FIX" -> 4
    "TECH", "SPIKE" -> 5
    "OUTRO" -> 6
    else -> 1 + code.uppercase().fold(0) { hash, char -> (hash * 31 + char.code) % BACKDROPS.size } % (BACKDROPS.size - 1)
}

/** Two slow clouds of light in the colour of the story. */
@Composable
private fun Backdrop(accent: Color, code: String) {
    val color by animateColorAsState(accent, tween(900), label = "accent")
    val (first, second) = BACKDROPS[backdropOf(code)]
    val move = tween<Float>(900)
    val places = listOf(first, second).map { blob ->
        listOf(animateFloatAsState(blob.left, move, label = "x"), animateFloatAsState(blob.top, move, label = "y"))
    }
    val calm = Sb.reducedMotion
    val drift = if (calm) null else rememberInfiniteTransition(label = "drift")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Spacer(Modifier.fillMaxSize().drawBehind {
        val turn = drift?.value ?: 0f
        listOf(first, second).forEachIndexed { index, blob ->
            val sign = if (index == 0) 1 else -1
            val center = Offset(
                size.width * places[index][0].value + sign * cos(turn) * 26.dp.toPx(), size.height * places[index][1].value + sin(turn) * 22.dp.toPx(),
            )
            val radius = blob.size.dp.toPx() / 2
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = blob.alpha * 0.75f), color.copy(alpha = blob.alpha * 0.25f), Color.Transparent), center, radius), radius, center)
        }
    })
}
