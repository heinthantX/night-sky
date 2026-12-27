package app.nightsky.home

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import app.nightsky.core.PageSlot

/** The widgets of each home page, from any app, Nothing's included. Android's ids are kept here. */
object HomeWidgets {
    const val HOST = 1
    /** A widget is being chosen right now, so its id is not saved yet. */
    @Volatile var choosing = false

    private fun prefs(c: Context) = c.getSharedPreferences("home_widgets", Context.MODE_PRIVATE)
    private fun host(c: Context) = AppWidgetHost(c.applicationContext, HOST)
    fun info(c: Context, id: Int): AppWidgetProviderInfo? = AppWidgetManager.getInstance(c).getAppWidgetInfo(id)

    /** A first height that fits the widget's own wish. */
    fun height(c: Context, info: AppWidgetProviderInfo?) =
        ((info?.minHeight ?: 0) / c.resources.displayMetrics.density).toInt().coerceIn(100, 280)

    fun slots(c: Context, page: String): List<PageSlot> {
        val p = prefs(c)
        // Version 1.2 kept one bare id per page.
        (p.all[page] as? Int)?.let { old ->
            p.edit { remove(page); putString("w_$page", PageSlot.encode(listOf(PageSlot(old, height(c, info(c, old)))))) }
        }
        return PageSlot.decode(p.getString("w_$page", "").orEmpty())
    }

    /** Saves the page's widgets; ids that are no longer used go back to Android. */
    fun save(c: Context, page: String, slots: List<PageSlot>) {
        val gone = slots(c, page).map { it.id } - slots.map { it.id }.toSet()
        prefs(c).edit { if (slots.isEmpty()) remove("w_$page") else putString("w_$page", PageSlot.encode(slots)) }
        gone.forEach { host(c).deleteAppWidgetId(it) }
    }

    fun add(c: Context, page: String, id: Int) = save(c, page, slots(c, page) + PageSlot(id, height(c, info(c, id))))

    /** Frees ids left over from a choice that was never finished. */
    fun tidy(c: Context) {
        if (choosing) return
        val p = prefs(c).all
        val used = p.values.filterIsInstance<Int>() + p.values.filterIsInstance<String>().flatMap { PageSlot.decode(it) }.map { it.id }
        val host = host(c)
        host.appWidgetIds.filter { it !in used }.forEach { host.deleteAppWidgetId(it) }
    }
}

@Composable
fun PageWidgets(host: AppWidgetHost, page: String, resumes: Int) {
    val context = LocalContext.current
    // Read again after each return, because widgets are chosen on another screen.
    val slots = remember(page, resumes) { HomeWidgets.slots(context, page) }
    if (slots.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth.value
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            slots.forEach { slot ->
                key(slot.id) { OneWidget(host, slot, wide) }
            }
        }
    }
}

@Composable
private fun OneWidget(host: AppWidgetHost, slot: PageSlot, wide: Float) {
    val context = LocalContext.current
    // A widget whose app was removed has no info any more and shows nothing.
    val info = remember { HomeWidgets.info(context, slot.id) } ?: return
    AndroidView(
        { host.createView(context.applicationContext, slot.id, info) }, Modifier.fillMaxWidth().height(slot.height.dp),
        update = { it.updateAppWidgetSize(Bundle(), listOf(SizeF(wide, slot.height.toFloat()))) },
    )
}
