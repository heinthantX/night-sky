package app.nightsky

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.nightsky.core.NightSky
import app.nightsky.look.Look
import app.nightsky.look.SkyWidget
import app.nightsky.ui.Drawer
import app.nightsky.ui.NightTheme

/** The calm page of secondary apps, with its own home screen icon. Opened from a drawer widget it shows the apps of that widget. */
class DrawerActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)
    private var widget by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val gate = NightSky.gate(this)
        // Android starts a killed page with its first intent, which may name another widget than the last one shown.
        widget = widgetIn(savedInstanceState?.getInt(WIDGET) ?: idIn(intent))
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) { key(widget) { Drawer(gate, widget, resumes, ::launch, ::info) } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        widget = widgetIn(idIn(intent))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(WIDGET, widget)
    }

    private fun idIn(intent: Intent) = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)

    /** 0, the main drawer, for anything that is not one of our drawer widgets. */
    private fun widgetIn(id: Int): Int =
        if (id != 0 && Look.kindOf(this, AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider) == SkyWidget.DRAWER) id else 0

    override fun onResume() {
        super.onResume()
        Watch.ensure(this)
        resumes++
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun info(pkg: String) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    private companion object { const val WIDGET = "widget" }
}
