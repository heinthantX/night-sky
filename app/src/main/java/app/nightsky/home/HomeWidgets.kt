package app.nightsky.home

import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import app.nightsky.core.Grid
import app.nightsky.core.PageSlot
import kotlin.math.ceil

/** The widgets of each home page, from any app, Nothing's included. Android's ids are kept here. */
object HomeWidgets {
    const val HOST = 1
    /** A widget is being chosen right now, so its id is not saved yet. */
    @Volatile var choosing = false
    /** Counts every saved change, so the pages read their widgets again. */
    var changes by mutableIntStateOf(0)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("home_widgets", Context.MODE_PRIVATE)
    private fun host(c: Context) = AppWidgetHost(c.applicationContext, HOST)
    fun info(c: Context, id: Int): AppWidgetProviderInfo? = AppWidgetManager.getInstance(c).getAppWidgetInfo(id)

    /** A first size that fits the widget's own wish, in columns and rows of the page. */
    fun size(c: Context, info: AppWidgetProviderInfo?): Pair<Int, Int> {
        if (info == null) return PageSlot.COLUMNS to 1
        val dp = c.resources.displayMetrics.density
        fun cells(px: Int) = ceil(px / dp / CELL).toInt()
        val w = info.targetCellWidth.takeIf { it > 0 } ?: cells(info.minWidth)
        val h = info.targetCellHeight.takeIf { it > 0 } ?: cells(info.minHeight)
        return w.coerceIn(1, PageSlot.COLUMNS) to h.coerceIn(1, PageSlot.MAX_ROWS)
    }

    fun slots(c: Context, page: String): List<PageSlot> {
        val p = prefs(c)
        // Version 1.2 kept one bare id per page.
        (p.all[page] as? Int)?.let { old ->
            val (w, h) = size(c, info(c, old))
            p.edit { remove(page); putString("w_$page", PageSlot.encode(Grid.add(emptyList(), old, w, h))) }
        }
        return PageSlot.decode(p.getString("w_$page", "").orEmpty())
    }

    /** Saves the page's widgets; ids that are no longer used go back to Android. */
    fun save(c: Context, page: String, slots: List<PageSlot>) {
        val gone = slots(c, page).map { it.id } - slots.map { it.id }.toSet()
        prefs(c).edit { if (slots.isEmpty()) remove("w_$page") else putString("w_$page", PageSlot.encode(slots)) }
        gone.forEach { host(c).deleteAppWidgetId(it) }
        changes++
    }

    fun add(c: Context, page: String, id: Int) {
        val (w, h) = size(c, info(c, id))
        save(c, page, Grid.add(slots(c, page), id, w, h))
    }

    /** Puts a widget at its new place, on the same page or another one. Its id stays alive all the time. */
    fun move(c: Context, from: String, to: String, slot: PageSlot) {
        val there = Grid.drop(slots(c, to), slot)
        if (from == to) return save(c, to, there)
        val left = Grid.remove(slots(c, from), slot.id)
        prefs(c).edit { putString("w_$to", PageSlot.encode(there)); if (left.isEmpty()) remove("w_$from") else putString("w_$from", PageSlot.encode(left)) }
        changes++
    }

    /** Frees ids left over from a choice that was never finished. */
    fun tidy(c: Context) {
        if (choosing) return
        val p = prefs(c).all
        val used = p.values.filterIsInstance<Int>() + p.values.filterIsInstance<String>().flatMap { PageSlot.decode(it) }.map { it.id }
        val host = host(c)
        host.appWidgetIds.filter { it !in used }.forEach { host.deleteAppWidgetId(it) }
    }

    /** About one cell of the page, in dp. */
    private const val CELL = 90f
}

val GridGap = 10.dp

/** Measures of the grid at a given width: square cells with the same gap everywhere. */
class Cells(width: Dp) {
    val cell = (width - GridGap * (PageSlot.COLUMNS - 1)) / PageSlot.COLUMNS
    val step = cell + GridGap
    fun long(n: Int) = step * n - GridGap
}

/** The widgets of a page. Hold one and let go to change the page, hold and move to carry it; the others make room at once. */
@Composable
fun PageWidgets(host: AppWidgetHost, page: String, resumes: Int, drag: HomeDrag, aim: Aim?) {
    val context = LocalContext.current
    val slots = remember(page, resumes, HomeWidgets.changes) { HomeWidgets.slots(context, page) }
    val touch = LocalHapticFeedback.current
    val goal = (aim as? Aim.Cell)?.takeIf { it.page == page }?.slot
    val shown = remember(slots, goal) { goal?.let { Grid.drop(slots, it) } ?: slots }
    BoxWithConstraints(Modifier.fillMaxWidth().onGloballyPositioned { drag.grids[page] = drag.bounds(it) }) {
        val at = Cells(maxWidth)
        if (shown.isNotEmpty()) Box(Modifier.fillMaxWidth().height(at.long(shown.maxOf { it.bottom }))) {
            slots.forEach { saved ->
                key(saved.id) {
                    val s = shown.firstOrNull { it.id == saved.id } ?: saved
                    val now by rememberUpdatedState(saved)
                    var here by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    val look = rememberGraphicsLayer()
                    val held = (drag.held as? Held.Widget)?.slot?.id == saved.id
                    LaunchedEffect(held) {
                        if (!held) return@LaunchedEffect
                        repeat(2) { withFrameNanos { } }
                        drag.picture = runCatching { look.toImageBitmap() }.getOrNull()
                    }
                    Box(
                        Modifier.offset(at.step * s.x, at.step * s.y).size(at.long(s.w), at.long(s.h)).glide(drag.moving)
                            .onPlaced { here = it }.alpha(if (held && drag.moving) 0.25f else 1f)
                            .drawWithContent { if (held && drag.picture == null) { look.record { this@drawWithContent.drawContent() }; drawLayer(look) } else drawContent() }
                            .pointerInput(saved.id) {
                                // Seen before the widget sees it; the widget keeps every touch that is not held still.
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    if (!heldStill(down)) return@awaitEachGesture
                                    touch.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.holdWidget(now, page, here)
                                }
                            }
                            // The page below would take a hold on a widget for a hold on an empty place.
                            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } },
                    ) { OneWidget(host, saved, at) }
                }
            }
            // From another page: only its place, as the widget itself is still over there.
            goal?.takeIf { g -> slots.none { it.id == g.id } }?.let { g ->
                Box(Modifier.offset(at.step * g.x, at.step * g.y).size(at.long(g.w), at.long(g.h)).border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(24.dp)))
            }
        }
    }
}

@Composable
fun OneWidget(host: AppWidgetHost, slot: PageSlot, at: Cells) {
    val context = LocalContext.current
    // A widget whose app was removed has no info any more and shows nothing.
    val info = remember(slot.id) { HomeWidgets.info(context, slot.id) } ?: return
    AndroidView(
        { host.createView(context.applicationContext, slot.id, info).apply { setPadding(0, 0, 0, 0) } }, Modifier.fillMaxSize(),
        update = { it.updateAppWidgetSize(Bundle(), listOf(SizeF(at.long(slot.w).value, at.long(slot.h).value))) },
    )
}
