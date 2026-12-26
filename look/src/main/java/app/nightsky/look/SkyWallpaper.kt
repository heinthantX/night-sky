package app.nightsky.look

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import app.nightsky.core.Gate
import app.nightsky.core.Mood
import app.nightsky.core.NightSky
import app.nightsky.core.Rules
import app.nightsky.core.Scene
import app.nightsky.core.Shuffle
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FRAME_MS = 83L // about 12 frames a second
private const val DAY_CHECK_MS = 60_000L
private const val BREATH = .3f
/** Time wraps hourly so it keeps its precision as a Float. */
private const val TIME_WRAP_MS = 3_600_000L

/** The first day seen is only remembered; a later, different day is a new day. */
internal fun isNewDay(last: String?, today: String) = last != null && last != today

class SkyWallpaper : WallpaperService() {
    private val engines = mutableSetOf<SkyEngine>()
    private val gate: Gate by lazy { NightSky.gate(this) }

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (engines.all { it.isPreview }) return
            if (gate.settings.shuffle == Shuffle.UNLOCK) gate.settings.shuffleScene()
            checkDay()
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        super.onDestroy()
    }

    private fun checkDay() {
        val prefs = getSharedPreferences("look", Context.MODE_PRIVATE)
        val today = Rules.dayOf(LocalDateTime.now()).toString()
        val last = prefs.getString("day", null)
        if (last == today) return
        prefs.edit().putString("day", today).apply()
        if (isNewDay(last, today) && gate.settings.shuffle == Shuffle.DAY) gate.settings.shuffleScene()
    }

    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val scope: CoroutineScope = MainScope()
        private var follow: Job? = null
        private var scene = Scene.STARS
        private var glow = 50
        private var moods: List<Mood> = emptyList()
        private var width = 0
        private var height = 0
        private var lastDayCheck = 0L
        private val frame = Runnable { drawFrame() }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            engines += this
            scene = gate.settings.scene
            glow = gate.settings.glow
        }

        override fun onVisibilityChanged(visible: Boolean) {
            stop()
            if (!visible) return
            NightSky.ensureWatching(applicationContext)
            if (!isPreview) checkDay()
            follow = scope.launch {
                gate.settings.rev.collectLatest {
                    scene = gate.settings.scene
                    glow = gate.settings.glow
                    moods = withContext(Dispatchers.IO) { gate.constellation() }
                    drawFrame()
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            this.width = width
            this.height = height
            if (isVisible) drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stop()
            width = 0
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            stop()
            scope.cancel()
            engines -= this
            super.onDestroy()
        }

        private fun stop() {
            follow?.cancel()
            handler.removeCallbacks(frame)
        }

        private fun drawFrame() {
            handler.removeCallbacks(frame)
            if (!isVisible || width == 0) return
            val now = SystemClock.elapsedRealtime()
            if (!isPreview && now - lastDayCheck >= DAY_CHECK_MS) {
                lastDayCheck = now
                checkDay()
            }
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockHardwareCanvas()
                if (canvas != null) {
                    val t = (now % TIME_WRAP_MS) / 1000f
                    DotArt.draw(canvas, width.toFloat(), height.toFloat(), scene, t, BREATH, moods, glow)
                }
            } finally {
                if (canvas != null) holder.unlockCanvasAndPost(canvas)
            }
            handler.postDelayed(frame, FRAME_MS)
        }
    }
}
