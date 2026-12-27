package app.nightsky.home

import android.os.Bundle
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
import app.nightsky.core.NightSky
import app.nightsky.ui.NightTheme

/** Full theme on or off, its pages, and the lock screen shortcuts. */
class HomeSetupActivity : ComponentActivity() {
    private var changes by mutableIntStateOf(0)

    private val home = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!FullTheme.isOn(this)) {
            FullTheme.offer(this, false)
            NightSky.gate(this).settings.swipeTip = false
        }
        changes++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val gate = NightSky.gate(this)
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) {
                    HomeSetup(gate, changes, Modifier.safeDrawingPadding(), ::setFullTheme)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        changes++
    }

    private fun setFullTheme(on: Boolean) {
        FullTheme.offer(this, on)
        // Set before the question: Android opens the new home screen before it answers here.
        NightSky.gate(this).settings.swipeTip = on
        if (on) home.launch(FullTheme.question(this)) else startActivity(Phone.homeIntent())
    }
}
