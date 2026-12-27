package app.nightsky.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.Grid
import app.nightsky.core.HomePage
import app.nightsky.core.HomePages
import app.nightsky.core.PageSlot
import app.nightsky.core.Spot
import app.nightsky.ui.Red
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What the finger holds. */
sealed interface Held {
    /** [from] is the place it leaves; null when it comes from the app list or from an app's menu. */
    class App(val item: HomeItem, val from: Spot?) : Held
    /** [grab] is where the finger is on it, [size] its size, both in pixels. */
    class Widget(val slot: PageSlot, val page: String, val size: Size, val grab: Offset) : Held
}

/** Where it would land if the finger let go now. */
sealed interface Aim {
    data class Apps(val spot: Spot, val index: Int) : Aim
    data class Cell(val page: String, val slot: PageSlot) : Aim
    data object Bin : Aim
    data object Full : Aim
}

/** The menu of a held app, at the place of its icon. */
class MenuFor(val item: HomeItem, val from: Spot?, val at: Rect)

/** Where a row of apps is, and how many it shows. */
data class Strip(val at: Rect, val count: Int)

/**
 * The finger's hold on one thing of the home screen: hold and let go opens its menu, hold and move carries it.
 * It lives above the pages, the app list and the menus, so it goes on while those come and go. Nothing is saved
 * before the finger lifts; until then the pages only show what would be saved.
 */
@Stable
class HomeDrag {
    var held by mutableStateOf<Held?>(null)
        private set
    var moving by mutableStateOf(false)
        private set
    var at by mutableStateOf(Offset.Zero)
        private set
    /** The held widget as it looked, because its own page can go out of view. */
    var picture by mutableStateOf<ImageBitmap?>(null)
    var menu by mutableStateOf<MenuFor?>(null)

    val lines = mutableStateMapOf<String, Strip>()
    val grids = mutableStateMapOf<String, Rect>()
    var bottom by mutableStateOf<Strip?>(null)
    var pages by mutableStateOf(Rect.Zero)
    var bin by mutableStateOf(Rect.Zero)

    var home: LayoutCoordinates? = null
    /** The finger on the home screen's window; null when none is down, as with a screen reader. */
    var finger: Offset? = null
    /** Told what was let go, and whether it was carried. */
    var released: (Held, Boolean) -> Unit = { _, _ -> }
    private var start = Offset.Zero
    private var fromMenu = false
    private var done = false

    /** Measured by hand: Compose calls an empty place, like a page without widgets, no place at all. */
    fun bounds(c: LayoutCoordinates): Rect = home?.takeIf { it.isAttached && c.isAttached }?.let { Rect(it.localPositionOf(c, Offset.Zero), c.size.toSize()) } ?: Rect.Zero
    /** A place inside a menu, which is a window of its own, as a place on the home screen. */
    fun fromScreen(c: LayoutCoordinates, p: Offset): Offset = home?.takeIf { it.isAttached && c.isAttached }?.screenToLocal(c.localToScreen(p)) ?: at

    fun holdApp(item: HomeItem, from: Spot?, c: LayoutCoordinates?) {
        if (held != null) return
        menu = MenuFor(item, from, c?.let(::bounds) ?: Rect.Zero)
        finger?.let { hold(Held.App(item, from), it) }
    }

    fun holdWidget(slot: PageSlot, page: String, c: LayoutCoordinates?) {
        val p = finger ?: return
        val r = c?.let(::bounds) ?: return
        if (held == null) hold(Held.Widget(slot, page, r.size, p - r.topLeft), p)
    }

    fun holdShortcut(item: HomeItem, p: Offset) { if (held == null) { hold(Held.App(item, null), p); fromMenu = true } }

    private fun hold(what: Held, p: Offset) { held = what; start = p; at = p; moving = false; fromMenu = false; done = false; picture = null }

    fun move(p: Offset, slop: Float) {
        if (held == null || done) return
        at = p
        if (moving || (p - start).getDistance() <= slop) return
        moving = true
        // A shortcut's own menu gets the finger's moves, so it stays, unseen, until the end.
        if (!fromMenu) menu = null
    }

    fun up() {
        val h = held ?: return
        if (done) return
        released(h, moving)
        if (moving) done = true else end()
    }

    /** Lets go of everything. After a drop this waits until the new order is on the screen. */
    fun end() {
        if (fromMenu && moving) menu = null
        held = null; moving = false; picture = null; fromMenu = false; done = false
    }

    /** [apps] and [dock] are what the current page and the bottom row show without the held one's new place. */
    fun aim(page: HomePage?, apps: List<String>, dock: List<String>, gap: Float, slots: (String) -> List<PageSlot>): Aim? {
        val h = held
        if (h == null || !moving) return null
        if (bin.contains(at)) return Aim.Bin
        when (h) {
            is Held.App -> {
                val entry = h.item.entry
                fun land(spot: Spot, list: List<String>, max: Int, index: Int) =
                    if (HomePages.fits(list, entry, max)) Aim.Apps(spot, index.coerceAtMost((list - entry).size)) else Aim.Full
                bottom?.takeIf { at.y >= it.at.top }?.let { return land(Spot.Bottom, dock, HomePages.MAX_DOCK, HomePages.placeAt(at.x, it.at.left, it.at.width, it.count)) }
                val line = page?.let { lines[it.id] } ?: return null
                return land(Spot.Page(page.id), apps, HomePages.MAX_APPS, HomePages.placeAt(at.y, line.at.top, line.at.height, line.count))
            }
            is Held.Widget -> {
                val grid = page?.let { grids[it.id] } ?: return null
                if (at.y > pages.bottom || grid.width <= 0f) return null
                val there = slots(page.id).filter { it.id != h.slot.id }
                if (there.size >= PageSlot.MAX_ON_PAGE) return Aim.Full
                val step = (grid.width + gap) / PageSlot.COLUMNS
                val corner = at - h.grab - grid.topLeft
                val y = (corner.y / step).roundToInt().coerceAtMost(there.maxOfOrNull { it.bottom } ?: 0)
                return Aim.Cell(page.id, Grid.inside(h.slot.copy(x = (corner.x / step).roundToInt(), y = y)))
            }
        }
    }

    /** Whether [entry] at [spot] is the held one: where it was, or where it would land. */
    fun isHeld(entry: String, spot: Spot, aim: Aim?): Boolean {
        val h = held as? Held.App ?: return false
        return moving && h.item.entry == entry && (h.from == spot || (aim as? Aim.Apps)?.spot == spot)
    }
}

/** What a place shows while something is carried over it: the list as it would be saved. */
fun HomeDrag.preview(items: List<HomeItem>, spot: Spot, aim: Aim?): List<HomeItem> {
    val held = (held as? Held.App)?.item ?: return items
    val index = (aim as? Aim.Apps)?.takeIf { it.spot == spot }?.index ?: return items
    val by = items.associateBy { it.entry }
    return HomePages.place(items.map { it.entry }, held.entry, index).map { by[it] ?: held }
}

/** Follows the finger before anything on the pages does. While something is held, nothing else gets the touch. */
fun Modifier.follows(drag: HomeDrag) = pointerInput(drag) {
    awaitPointerEventScope {
        var id: PointerId? = null
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == id } ?: e.changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
            // Android took the touch away, for example for a call or the home gesture.
            val taken = !c.pressed && c.isConsumed
            id = c.id.takeIf { c.pressed }
            drag.finger = c.position.takeIf { c.pressed }
            if (drag.held == null) continue
            if (c.pressed) drag.move(c.position, viewConfiguration.touchSlop) else if (taken) drag.end() else drag.up()
            e.changes.forEach { it.consume() }
        }
    }
}

/** True once the finger was held still; false when it lifted or moved first. Seen before the content sees it. */
suspend fun AwaitPointerEventScope.heldStill(down: PointerInputChange): Boolean = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
    while (true) {
        val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        if (e == null || !e.pressed || (e.position - down.position).getDistance() > viewConfiguration.touchSlop) break
    }
} == null

/** Lets a shortcut be pulled out of its app's menu onto the home screen. [still]: held, but not moved. */
@Composable
fun Modifier.pullsOut(drag: HomeDrag, item: HomeItem, still: () -> Unit): Modifier {
    val touch = LocalHapticFeedback.current
    val rest by rememberUpdatedState(still)
    var here by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { here = it }.pointerInput(drag, item.entry) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!heldStill(down)) return@awaitEachGesture
            val c = here ?: return@awaitEachGesture
            touch.performHapticFeedback(HapticFeedbackType.LongPress)
            drag.holdShortcut(item, drag.fromScreen(c, down.position))
            var lifted = false
            try {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val f = e.changes.firstOrNull { it.id == down.id } ?: break
                    val taken = f.isConsumed
                    e.changes.forEach { it.consume() }
                    if (f.pressed) { drag.move(drag.fromScreen(c, f.position), viewConfiguration.touchSlop); continue }
                    if (taken) break
                    lifted = true
                    if (!drag.moving) rest()
                    drag.up()
                    break
                }
            } finally {
                if (!lifted) drag.end()
            }
        }
    }
}

/** Glides to a new place instead of jumping there, while [on]. [within] is what the place is measured in; else the parent. */
@Composable
fun Modifier.glide(on: Boolean, within: () -> LayoutCoordinates? = { null }): Modifier {
    val scope = rememberCoroutineScope()
    val moves by rememberUpdatedState(on)
    var goal by remember { mutableStateOf(IntOffset.Zero) }
    var shown by remember { mutableStateOf<Animatable<IntOffset, *>?>(null) }
    return onPlaced { c ->
        goal = (within()?.takeIf { it.isAttached }?.localPositionOf(c, Offset.Zero) ?: c.positionInParent()).round()
        val a = shown ?: Animatable(goal, IntOffset.VectorConverter).also { shown = it }
        val to = goal
        if (a.targetValue != to) scope.launch { if (moves) a.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow)) else a.snapTo(to) }
    }.offset { if (moves) shown?.let { it.value - goal } ?: IntOffset.Zero else IntOffset.Zero }
}

/** The place at the top to let something go: taken off, or, when it is new here, not added. */
@Composable
fun BoxScope.Bin(drag: HomeDrag, aim: Aim?) = AnimatedVisibility(
    drag.moving, Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it }, exit = ExitTransition.None,
) {
    val new = (drag.held as? Held.App)?.let { it.from == null } ?: false
    val over = aim == Aim.Bin
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).onGloballyPositioned { drag.bin = drag.bounds(it) }
                .background(if (over) Red else Color(0xFF222222), CircleShape),
            Alignment.Center,
        ) { Text(stringResource(if (new) R.string.drag_cancel else R.string.drag_remove), color = if (over) Color.Black else Color.White, style = MaterialTheme.typography.titleMedium) }
        if (aim == Aim.Full) Text(
            stringResource(R.string.drag_full), Modifier.background(Color.White, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
            color = Color(0xFF111111), style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** What is held, under the finger and above everything. */
@Composable
fun Carried(gate: Gate, drag: HomeDrag) {
    val h = drag.held
    if (!drag.moving || h == null) return
    val density = LocalDensity.current
    when (h) {
        is Held.App -> {
            val lift = with(density) { Offset(32.dp.toPx(), 52.dp.toPx()) }
            Box(Modifier.offset { (drag.at - lift).round() }) { ItemIcon(h.item, remember(h) { gate.isAsleep(h.item.app.pkg) }, 64) }
        }
        is Held.Widget -> {
            val size = with(density) { Modifier.size(h.size.width.toDp(), h.size.height.toDp()) }
            Box(Modifier.offset { (drag.at - h.grab).round() }.then(size).alpha(0.9f)) {
                drag.picture?.let { Image(it, null, Modifier.fillMaxSize()) }
                    ?: Box(Modifier.fillMaxSize().background(Color(0xCC333333), RoundedCornerShape(24.dp)))
            }
        }
    }
}
