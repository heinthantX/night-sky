package app.nightsky.home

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

@Composable
fun PageWidgets(host: AppWidgetHost, page: String, resumes: Int, hold: () -> Unit) {
    val context = LocalContext.current
    val slots = remember(page, resumes, HomeWidgets.changes) { HomeWidgets.slots(context, page) }
    if (slots.isEmpty()) return
    val touch = LocalHapticFeedback.current
    val held by rememberUpdatedState(hold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val at = Cells(maxWidth)
        Box(Modifier.fillMaxWidth().height(at.long(slots.maxOf { it.bottom }))) {
            slots.forEach { s ->
                key(s.id) {
                    Box(
                        Modifier.offset(at.step * s.x, at.step * s.y).size(at.long(s.w), at.long(s.h)).pointerInput(s.id) {
                            // Seen before the widget sees it; the widget keeps every touch that is not held still.
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val moved = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    while (true) {
                                        val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                        if (e == null || !e.pressed || (e.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                    }
                                }
                                if (moved != null) return@awaitEachGesture
                                touch.performHapticFeedback(HapticFeedbackType.LongPress)
                                held()
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    e.changes.forEach { it.consume() }
                                    if (e.changes.none { it.pressed }) break
                                }
                            }
                        },
                    ) { OneWidget(host, s, at) }
                }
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
