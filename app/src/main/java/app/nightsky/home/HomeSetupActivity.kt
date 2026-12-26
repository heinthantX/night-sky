package app.nightsky.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.core.NightSky
import app.nightsky.ui.NightTheme

/** Full theme on or off, its pages, and the lock screen shortcuts. */
class HomeSetupActivity : ComponentActivity() {
    private val host by lazy { AppWidgetHost(applicationContext, HomeWidgets.HOST) }
    private var changes by mutableIntStateOf(0)
    private var page = ""
    private var widget = AppWidgetManager.INVALID_APPWIDGET_ID

    private val home = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!FullTheme.isOn(this)) FullTheme.offer(this, false)
        changes++
    }
    private val pick = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { picked(it.resultCode == Activity.RESULT_OK) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        page = savedInstanceState?.getString("page").orEmpty()
        widget = savedInstanceState?.getInt("widget") ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val gate = NightSky.gate(this)
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) {
                    HomeSetup(gate, intent.getStringExtra("edit"), changes, Modifier.safeDrawingPadding(), ::setFullTheme, ::pickWidget) { HomeWidgets.remove(this, it); changes++ }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page)
        outState.putInt("widget", widget)
    }

    override fun onResume() {
        super.onResume()
        changes++
    }

    private fun setFullTheme(on: Boolean) {
        FullTheme.offer(this, on)
        if (on) home.launch(FullTheme.question(this)) else startActivity(Phone.homeIntent())
    }

    private fun pickWidget(forPage: String) {
        page = forPage
        widget = host.allocateAppWidgetId()
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        runCatching { pick.launch(intent) }.onFailure { host.deleteAppWidgetId(widget); failed() }
    }

    private fun picked(ok: Boolean) {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widget)
        if (!ok || info == null) return host.deleteAppWidgetId(widget)
        if (info.configure == null) return keep()
        // Some widgets ask for their settings first; if that screen cannot open, the widget still works.
        runCatching { host.startAppWidgetConfigureActivityForResult(this, widget, 0, CONFIGURE, null) }.onFailure { keep() }
    }

    @Deprecated("AppWidgetHost still answers only through this")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CONFIGURE) if (resultCode == Activity.RESULT_OK) keep() else host.deleteAppWidgetId(widget)
    }

    private fun keep() { HomeWidgets.put(this, page, widget); changes++ }
    private fun failed() = Toast.makeText(this, R.string.widget_failed, Toast.LENGTH_LONG).show()

    private companion object { const val CONFIGURE = 41 }
}
