package app.nightsky.look

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.os.PowerManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.SurfaceHolder
import app.nightsky.core.Gate
import app.nightsky.core.Mood
import app.nightsky.core.NightSky
import app.nightsky.core.Picture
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

private const val SAVING_MS = 125L // 8 frames a second while the phone saves battery
private const val TAP_SECONDS = 4f
private const val DAY_CHECK_MS = 60_000L
private const val BREATH = .3f
private const val FADE_MS = 500f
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
            if (gate.settings.shuffle == Shuffle.UNLOCK) gate.settings.shufflePicture()
            checkDay()
            // The lock screen is gone; its picture gives way to the one of the home screen.
            engines.forEach { it.refresh() }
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
        if (isNewDay(last, today) && gate.settings.shuffle == Shuffle.DAY) gate.settings.shufflePicture()
    }

    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val scope: CoroutineScope = MainScope()
        private var follow: Job? = null
        private var picture = Picture(Scene.STARS)
        private var glow = 50
        private var moods: List<Mood> = emptyList()
        private var width = 0
        private var height = 0
        private var lastDayCheck = 0L
        private var lastLockCheck = 0L
        private var locked = false
        private var art = SkyArt(this@SkyWallpaper)
        /** The picture before, while the new one fades in over it. */
        private var before = SkyArt(this@SkyWallpaper)
        private var beforePicture = picture
        private var changedAt = 0L
        private val pace = Pace()
        private var still = false
        private var saving = false
        private var calm = false
        private var tapX = 0f
        private var tapY = 0f
        private var tapAt = 0L
        private val frame = Runnable { drawFrame() }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            engines += this
            setTouchEventsEnabled(true)
            read()
        }

        private fun read() {
            locked = onLock()
            val next = (if (locked) gate.settings.lockPicture else null) ?: gate.settings.picture
            if (next != picture) {
                beforePicture = picture
                picture = next
                art = before.also { before = art }
                changedAt = SystemClock.elapsedRealtime()
            }
            glow = gate.settings.glow
            still = gate.settings.stillWallpaper
        }

        /** Whether this is what people see on the lock screen now. One engine can serve both screens. */
        private fun onLock(): Boolean {
            val flags = if (Build.VERSION.SDK_INT >= 34) wallpaperFlags else 0
            if (isPreview || flags == WallpaperManager.FLAG_SYSTEM) return false
            return flags == WallpaperManager.FLAG_LOCK || getSystemService(KeyguardManager::class.java).isKeyguardLocked
        }

        fun refresh() {
            if (!isVisible) return
            read()
            drawFrame()
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (event.actionMasked != MotionEvent.ACTION_DOWN || still || calm || saving) return
            tapX = event.x
            tapY = event.y
            tapAt = SystemClock.elapsedRealtime()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            stop()
            if (!visible) return
            NightSky.ensureWatching(applicationContext)
            pace.reset()
            read()
            changedAt = 0
            calm = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            if (!isPreview) checkDay()
            follow = scope.launch {
                gate.settings.rev.collectLatest {
                    read()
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
            // The screen can lock or unlock while the wallpaper stays in view.
            if (now - lastLockCheck >= 1000) {
                lastLockCheck = now
                if (onLock() != locked) read()
            }
            saving = getSystemService(PowerManager::class.java).isPowerSaveMode
            val resting = still || calm
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockHardwareCanvas()
                if (canvas != null) {
                    val ago = (now - tapAt) / 1000f
                    val tap = if (tapAt > 0 && ago < TAP_SECONDS && !resting) Tap(tapX / width, tapY / height, ago) else null
                    val t = if (resting) SkyArt.STILL_SECONDS else (now % TIME_WRAP_MS) / 1000f
                    // A still picture is computed once, so it can afford every point.
                    val scale = if (resting) 1f else pace.scale
                    val w = width.toFloat()
                    val h = height.toFloat()
                    val shown = Frame(picture, t, BREATH, moods, glow, tap = tap, scale = scale)
                    val fade = if (resting || changedAt == 0L) 1f else (now - changedAt) / FADE_MS
                    if (fade < 1f) {
                        before.draw(canvas, w, h, shown.copy(picture = beforePicture))
                        canvas.saveLayerAlpha(0f, 0f, w, h, (fade * 255).toInt())
                        art.draw(canvas, w, h, shown)
                        canvas.restore()
                    } else {
                        art.draw(canvas, w, h, shown)
                    }
                }
            } finally {
                if (canvas != null) holder.unlockCanvasAndPost(canvas)
            }
            val took = SystemClock.elapsedRealtime() - now
            pace.took(took)
            val wait = when {
                resting -> DAY_CHECK_MS
                saving -> SAVING_MS
                else -> pace.frameMs
            }
            // The time of drawing counts too, so the rate stays even.
            handler.postDelayed(frame, (wait - took).coerceAtLeast(5))
        }
    }
}
