package app.nightsky.home

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** One widget of any app, Nothing's included, per home page. Android's ids are kept here. */
object HomeWidgets {
    const val HOST = 1
    private fun prefs(c: Context) = c.getSharedPreferences("home_widgets", Context.MODE_PRIVATE)
    fun id(c: Context, page: String) = prefs(c).getInt(page, AppWidgetManager.INVALID_APPWIDGET_ID)

    fun put(c: Context, page: String, id: Int) {
        remove(c, page)
        prefs(c).edit().putInt(page, id).apply()
    }

    fun remove(c: Context, page: String) {
        val old = id(c, page)
        if (old != AppWidgetManager.INVALID_APPWIDGET_ID) AppWidgetHost(c.applicationContext, HOST).deleteAppWidgetId(old)
        prefs(c).edit().remove(page).apply()
    }
}

@Composable
fun PageWidget(host: AppWidgetHost, page: String, resumes: Int) {
    val context = LocalContext.current
    // Read again after each return, because the widget is chosen on another screen.
    val id = androidx.compose.runtime.remember(page, resumes) { HomeWidgets.id(context, page) }
    val info = androidx.compose.runtime.remember(id) { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) } ?: return
    val high = (info.minHeight / context.resources.displayMetrics.density).coerceIn(100f, 280f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth.value
        key(id) {
            AndroidView(
                { host.createView(context.applicationContext, id, info).apply { updateAppWidgetSize(Bundle(), listOf(SizeF(wide, high))) } },
                Modifier.fillMaxWidth().height(high.dp),
            )
        }
    }
}
