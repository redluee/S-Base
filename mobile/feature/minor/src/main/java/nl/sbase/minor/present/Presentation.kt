package nl.sbase.minor.present

import nl.sbase.minor.ui.tw
import nl.sbase.minor.ui.LocalInk
import nl.sbase.core.ui.SystemIcons
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import nl.sbase.core.ui.icons.ListChecks
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.PenLine
import com.composables.icons.lucide.StickyNote
import kotlin.math.abs
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.enter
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
import nl.sbase.minor.ui.Themed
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
    Themed(light = false) {
        SystemIcons(onLight = false)
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Loaded(state, { actions.refresh(MinorDocs.sprint(core.store.currentId(id))) }) { Show(it, types.data ?: DEFAULT_STORY_TYPES) }
        }
    }
}

private enum class Open { Overview, Criteria, Editor }

/** How long the controls stay after the last touch. */
private const val IDLE = 3500L

@Composable
private fun Show(sprint: SprintFull, types: List<StoryType>) {
    FullScreen()
    val back = LocalBack.current
    val context = LocalContext.current
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val stories = sprint.stories.filter(::isPresented)
    val last = stories.size + 1
    var at by rememberSaveable { mutableIntStateOf(0) }
    val index = at.coerceAtMost(last)
    var open by rememberSaveable { mutableStateOf<Open?>(null) }
    var notes by rememberSaveable { mutableStateOf(false) }
    var image by remember { mutableStateOf<SlideLink?>(null) }
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    val story = stories.getOrNull(index - 1)
    val ink = LocalInk.current
    val accent = story?.let { ink.typeColor(storyType(it.storyTypeCode, types)) } ?: ink.brand
    val focus = remember { FocusRequester() }
    fun go(slide: Int) {
        touched++
        controls = true
        if (slide !in 0..last || slide == index) return
        at = slide
        haptics.tick()
    }
    val step by rememberUpdatedState { by: Int -> go(index + by) }

    LaunchedEffect(touched, controls, open) {
        if (!controls || open != null) return@LaunchedEffect
        delay(IDLE)
        controls = false
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            val by = when (event.key) {
                Key.DirectionRight, Key.PageDown, Key.Spacebar, Key.MediaNext -> 1
                Key.DirectionLeft, Key.PageUp, Key.MediaPrevious -> -1
                else -> return@onPreviewKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) step(by)
            true
        }.pointerInput(Unit) { detectTapGestures { controls = !controls } }.pointerInput(Unit) {
            var moved = 0f
            detectHorizontalDragGestures({ moved = 0f }, { if (abs(moved) > 50.dp.toPx()) step(if (moved < 0) 1 else -1) }) { change, by ->
                change.consume()
                moved += by
            }
        },
    ) {
        Backdrop(accent, story?.storyTypeCode ?: if (index == 0) "INTRO" else "OUTRO")
        // A new slide fades in; the old one is gone at once.
        key(story?.id ?: index) {
            Box(Modifier.fillMaxSize().enter(Entrance(if (story == null) 300 else 200, Motion.Ease), key = story?.id ?: index)) {
                if (story != null) StorySlide(story, types, { image = it }, { minor.open(it.url, it.title) }, { open = Open.Criteria })
                else if (index == 0) IntroSlide(sprint, stories, types) { go(1) } else OutroSlide()
            }
        }
        Progress(if (last > 0) index.toFloat() / last else 0f, accent)
        val fade = tween<Float>(if (Sb.reducedMotion) 0 else 300, easing = Motion.InOut)
        AnimatedVisibility(controls, Modifier.fillMaxWidth(), fadeIn(fade), fadeOut(fade)) {
            val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            TopBar(sprint, { open = Open.Overview }, {
                touched++
                context.activity()?.requestedOrientation = if (sideways) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }, back)
        }
        val written = story?.let { slideOf(it).notes }.orEmpty()
        Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (notes && written.isNotEmpty()) Notes(written) { notes = false }
            AnimatedVisibility(controls, enter = fadeIn(fade), exit = fadeOut(fade)) {
                BottomBar(index, last, accent, ::go, { open = Open.Overview }) {
                    if (story == null) return@BottomBar
                    BarButton(Lucide.ListChecks, t("Acceptatie- & Kwaliteitscriteria bekijken (C)"), if (open == Open.Criteria) ink.brand else null) { open = Open.Criteria }
                    BarButton(Lucide.PenLine, t("Show & Tell content bewerken")) { open = Open.Editor }
                    if (written.isNotEmpty()) BarButton(Lucide.StickyNote, t("Presentator notities tonen/verbergen"), if (notes) tw.amber400 else null) {
                        touched++
                        notes = !notes
                    }
                }
            }
        }
    }

    image?.let { Lightbox(it, { image = null }) { minor.open(it.url, it.title) } }
    when (open) {
        Open.Overview -> OverviewWindow(sprint, stories, types, index, { open = null }, ::go)
        Open.Criteria -> if (story != null) CriteriaWindow(story, storyType(story.storyTypeCode, types)) { open = null }
        Open.Editor -> if (story != null) SlideEditor(story) { open = null }
        null -> Unit
    }
}
