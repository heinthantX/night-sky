package app.nightsky

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.nightsky.core.NightSky
import app.nightsky.ui.Home
import app.nightsky.ui.NightTheme
import app.nightsky.ui.Setup
import app.nightsky.ui.Tab

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)
    private var tab by mutableStateOf(Tab.TODAY)
    private var icons by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        if (savedInstanceState == null) show(intent)
        else {
            tab = Tab.entries[savedInstanceState.getInt("tab")]
            icons = savedInstanceState.getBoolean("icons")
        }
        val gate = NightSky.gate(this)
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) {
                    val rev by gate.settings.rev.collectAsState()
                    // The list is only saved when the user presses Start, so it marks a finished first run.
                    val setUp = rev >= 0 && gate.settings.allowedOrNull != null
                    if (setUp) Home(gate, resumes, tab, icons) { t, i -> tab = t; icons = i }
                    else Box(Modifier.safeDrawingPadding()) { Setup(gate, resumes) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    override fun onResume() {
        super.onResume()
        Watch.ensure(this)
        resumes++
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab.ordinal)
        outState.putBoolean("icons", icons)
    }

    private fun show(intent: Intent) {
        val (t, i) = when (intent.action) {
            "app.nightsky.WEEK" -> Tab.TODAY to false
            "app.nightsky.ICONS" -> Tab.LOOK to true
            "app.nightsky.LOOK" -> Tab.LOOK to false
            "app.nightsky.NOTIFICATIONS" -> Tab.ALERTS to false
            else -> return
        }
        tab = t
        icons = i
    }
}
