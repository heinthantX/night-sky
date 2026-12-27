package app.nightsky.home

import androidx.compose.runtime.CompositionLocalProvider
import android.appwidget.AppWidgetHost
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nightsky.Watch
import app.nightsky.core.NightSky
import app.nightsky.ui.NightTheme

/** The minimal home screen of the full theme. It also works as a normal screen, so page shortcuts never fail. */
class HomeActivity : ComponentActivity() {
    private val widgets by lazy { AppWidgetHost(applicationContext, HomeWidgets.HOST) }
    private var resumes by mutableIntStateOf(0)
    private var wanted by mutableStateOf(Wanted(0, "", false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        if (savedInstanceState == null) { go(intent); runCatching { HomeWidgets.tidy(this) } }
        val gate = NightSky.gate(this)
        setContent { NightTheme { CompositionLocalProvider(LocalHomePress provides wanted.number) { HomeScreen(gate, resumes, wanted, widgets) { moveTaskToBack(true) } } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        go(intent)
    }

    private fun go(intent: Intent) { wanted = Wanted(wanted.number + 1, intent.getStringExtra("page").orEmpty(), intent.getBooleanExtra("edit", false)) }

    override fun onStart() {
        super.onStart()
        // A broken widget from another app must not take the home screen down.
        runCatching { widgets.startListening() }
    }

    override fun onStop() {
        runCatching { widgets.stopListening() }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        Watch.ensure(this)
        ScreenOff.restore(this)
        resumes++
    }
}
