package app.nightsky.home

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager

/** Which screen time to save and which to bring back. Pure, so the order of events can be tested. */
internal object ShortTime {
    /** The shortest time Android accepts. */
    const val MS = 10_000

    /** What to remember before shortening. A time that still waits to be brought back is never replaced. */
    fun save(saved: Int?, now: Int): Int? = saved ?: now.takeIf { it != MS }

    /** What to set again; null when the user has changed it meanwhile, which then stays. */
    fun restore(saved: Int?, now: Int): Int? = saved?.takeIf { now == MS }
}

/**
 * Turns the screen off without locking the phone "at once": Android refuses the fingerprint after that, and asks for the
 * PIN. So the screen goes black and dark right away, and Android's own timer, made as short as it can be, ends the rest.
 */
object ScreenOff {
    private fun prefs(c: Context) = c.getSharedPreferences("screen_off", Context.MODE_PRIVATE)
    private fun saved(c: Context) = prefs(c).getInt("old", -1).takeIf { it > 0 }
    private fun time(c: Context) = Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)

    fun allowed(c: Context) = Settings.System.canWrite(c)

    fun ask(c: Context) {
        runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}"))) }
    }

    fun start(c: Context) = c.startActivity(Intent(c, DarkActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))

    @SuppressLint("ApplySharedPref") // It must be on the disk before the time is changed, or a crash would lose it.
    @Synchronized
    fun shorten(c: Context) {
        if (!allowed(c)) return
        val old = ShortTime.save(saved(c), time(c)) ?: return
        prefs(c).edit().putInt("old", old).commit()
        runCatching { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ShortTime.MS) }
    }

    /** Safe to call at any time; it is also called when the app starts, in case it ended while the screen was dark. */
    @Synchronized
    fun restore(c: Context) {
        val old = saved(c) ?: return
        val done = ShortTime.restore(old, time(c))?.let { runCatching { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, it) }.isSuccess } ?: true
        // Without the permission it is kept, and tried again next time.
        if (done) prefs(c).edit().remove("old").apply()
    }
}

/** Black, with the light as low as it goes. Any touch or key brings the home screen back. */
class DarkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(View(this).apply { setBackgroundColor(android.graphics.Color.BLACK) })
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.run {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    override fun onStart() {
        super.onStart()
        ScreenOff.shorten(this)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) leave()
        return true
    }

    override fun onStop() {
        leave()
        super.onStop()
    }

    private fun leave() {
        ScreenOff.restore(this)
        if (!isFinishing) finish()
    }
}
