package nl.sbase.lists.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.store.doc
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.ListsDocs
import nl.sbase.lists.Onto
import nl.sbase.lists.TileRect
import nl.sbase.lists.columnsFor
import nl.sbase.lists.distribute
import nl.sbase.lists.moveOnto
import nl.sbase.lists.targetAt

private val Settle = CubicBezierEasing(0.22f, 1.2f, 0.36f, 1f)
private const val SETTLE = 260
private const val LIFTED = 1.03f
private val EDGE = 72.dp

/** Dragging a tile over the wall; the others wait for where it is dropped. `home/use-grid-reorder.ts` */
@Stable
private class WallDrag(private val scope: CoroutineScope) {
    /** Where each tile lies on the wall. */
    val places = HashMap<String, Rect>()
    var held by mutableStateOf<String?>(null)
    var target by mutableStateOf<String?>(null)
    var offset by mutableStateOf(Offset.Zero)
    private var settling by mutableStateOf<Pair<String, Offset>?>(null)
    private val settle = Animatable(1f)
    private var start = Offset.Zero
    private var finger = Offset.Zero
    var near = 0f

    /** [at] inside the tile. */
    fun start(id: String, at: Offset) {
        held = id
        start = at
        move(at)
    }

    fun move(at: Offset) {
        finger = at
        offset = at - start
        val id = held ?: return
        val on = onWall ?: return
        target = targetAt(places.map { (key, it) -> TileRect(key, it.left, it.top, it.width, it.height) }, id, on.x, on.y, near)
    }

    fun scrolled(by: Float) = move(finger + Offset(0f, by))
    val onWall get() = held?.let { places[it]?.topLeft?.plus(finger) }

    fun end(calm: Boolean, commit: Boolean, ids: List<String>): Pair<String, Onto>? {
        val id = held ?: return null
        val move = target?.takeIf { commit }?.let { moveOnto(ids, id, it) }
        if (move != null && !calm) {
            settling = id to (places[id]?.topLeft ?: Offset.Zero) + offset
            scope.launch {
                settle.snapTo(0f)
                settle.animateTo(1f, tween(SETTLE, easing = LinearEasing))
                settling = null
            }
        }
        held = null
        target = null
        return move?.let { id to it }
    }

    fun GraphicsLayerScope.draw(id: String) {
        val gone = settling?.takeIf { it.first == id }
        if (held == id) {
            translationX = offset.x
            translationY = offset.y
            scaleX = LIFTED
        } else if (gone != null) {
            val left = 1 - Settle.transform(settle.value)
            val now = places[id]?.topLeft ?: gone.second
            translationX = (gone.second.x - now.x) * left
            translationY = (gone.second.y - now.y) * left
            scaleX = 1 + (LIFTED - 1) * left
        }
        scaleY = scaleX
    }

    fun isAbove(id: String) = held == id || settling?.first == id
}

/** Every list as a tile that shows what is going on in it. Holding a tile moves it. */
@Composable
internal fun ListsWall() {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val refresh = rememberActions()
    val doc by rememberDoc(ListsDocs.snapshot)
    val lists by rememberUpdatedState(here.index.lists)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    val drag = remember { WallDrag(scope) }
    val density = LocalDensity.current
    drag.near = with(density) { 80.dp.toPx() }
    PullRefresh(doc.refreshing, { refresh.refresh(ListsDocs.snapshot) }) {
        if (lists.isEmpty()) return@PullRefresh FirstList()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val columns = columnsFor(maxWidth.value)
            val height = constraints.maxHeight
            LaunchedEffect(drag.held) {
                val edge = with(density) { EDGE.toPx() }
                while (drag.held != null) {
                    withFrameNanos { }
                    val y = (drag.onWall ?: continue).y - scroll.value
                    val speed = if (y < edge) -(edge - y) / edge else if (y > height - edge) (y - height + edge) / edge else 0f
                    if (speed != 0f) drag.scrolled(scroll.scrollBy(speed.coerceIn(-1f, 1f) * with(density) { 12.dp.toPx() }))
                }
            }
            var wall by remember { mutableStateOf<LayoutCoordinates?>(null) }
            Row(
                Modifier.widthIn(max = 1_100.dp).fillMaxSize().verticalScroll(scroll).onPlaced { wall = it }
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = PageEnd).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (column in distribute(lists, columns)) Column(
                    Modifier.weight(1f).zIndex(if (column.any { drag.isAbove(it.id) }) 1f else 0f), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (list in column) key(list.id) {
                        DisposableEffect(list.id) {
                            onDispose {
                                drag.places.remove(list.id)
                                here.ui.places.remove(list.id)
                            }
                        }
                        val source = remember { MutableInteractionSource() }
                        Box(
                            Modifier.zIndex(if (drag.isAbove(list.id)) 1f else 0f).onGloballyPositioned { at ->
                                here.ui.places[list.id] = at.boundsInWindow(clipBounds = false)
                                wall?.takeIf { it.isAttached }?.let { drag.places[list.id] = it.localBoundingBoxOf(at, clipBounds = false) }
                            }.clickable(source, null, role = Role.Button) { here.ui.list = list.id }.pointerInput(list.id) {
                                detectDragGesturesAfterLongPress(
                                    {
                                        haptics.lift()
                                        drag.start(list.id, it)
                                    },
                                    {
                                        drag.end(calm, true, lists.map { it.id })?.let { (id, to) ->
                                            haptics.tick()
                                            here.actions.move(Entity.LISTS, id, to.afterId, to.beforeId)
                                        }
                                    },
                                    { drag.end(calm, false, emptyList()) },
                                ) { change, _ ->
                                    change.consume()
                                    drag.move(change.position)
                                }
                            }.graphicsLayer { with(drag) { draw(list.id) } },
                        ) { Tile(list, if (drag.held == list.id) 0.25f else if (drag.target == list.id) 0.4f else 0f, source) }
                    }
                }
            }
        }
        val anchor = rememberOriginAnchor()
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(end = 16.dp, bottom = 20.dp), contentAlignment = Alignment.BottomEnd) {
            val accent = Sb.colors.accent
            AddFab(t("lists.new"), accent, here.ui.sheet == "", anchor) { here.ui.create(from = anchor.take(28.dp, accent)) }
        }
    }
}

private val Press = Entrance(300, Motion.Out, y = 6.dp)

/** `home/empty-state.tsx` */
@Composable
private fun FirstList() {
    val ui = LocalHere.current.ui
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).enter(Press).padding(horizontal = 16.dp).padding(top = 40.dp, bottom = 40.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(t("lists.empty.title"), Modifier.semantics { heading() }, style = DisplayText.copy(fontSize = 24.sp, lineHeight = 32.sp), textAlign = TextAlign.Center)
        Text(t("lists.empty.hint"), Modifier.padding(top = 8.dp, bottom = 32.dp).widthIn(max = 290.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (kind in Kind.all) {
                val anchor = rememberOriginAnchor()
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.anchor(anchor).fillMaxWidth().tap(shape = shape, scale = 0.98f) { ui.create(kind, anchor.take(18.dp)) }.background(Sb.colors.surface, shape).ring(shape)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(KindArt.of(kind), null, Modifier.size(96.dp, 72.dp), tint = ListLook.color(kindTones.getValue(kind)))
                    Text(t("lists.kind.$kind"), style = Sb.type.title.copy(fontSize = 16.sp, lineHeight = 24.sp))
                    Text(t("lists.kind.$kind.hint"), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private val kindTones = mapOf(Kind.WISHLIST to "pink", Kind.CHECKLIST to "teal", Kind.COLLECTION to "amber")
