package app.nightsky

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import app.nightsky.core.NightSky
import app.nightsky.home.LockLinks
import app.nightsky.home.ScreenOff
import app.nightsky.look.Shuffler

/** Watches which app is in front and puts the pause over sleeping ones. */
class WatchService : Service() {
    companion object {
        @Volatile var alive = false
        /** The package of the last resumed app, or null when unknown. */
        @Volatile var current: String? = null
        private const val WARNING_ID = 4
    }

    private val thread = HandlerThread("watch")
    private lateinit var handler: Handler
    private var readUntil = 0L
    private var beatAt = 0L
    private var startedPkg: String? = null
    private var startedAt = 0L
    private val warning = PassWarning()

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) Shuffler.unlocked(context)
            // Usually the dark screen has done this itself already.
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                ScreenOff.restore(context)
                UseStore.get(context).keepOnceADay()
            }
            update()
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!usable()) return
            // Usage access can be taken away at any time; the loop must survive that.
            runCatching { check() }.onFailure { Log.w("NightSky", "check failed", it) }
            handler.postDelayed(this, 400)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread.start()
        handler = Handler(thread.looper)
        val notice = Watch.builder(this, "watch", getString(R.string.channel_watch), NotificationManager.IMPORTANCE_MIN)
            .setContentTitle(getString(R.string.watch_title)).setOngoing(true).build()
        val started = runCatching { startForeground(1, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
        if (started.isFailure) {
            stopSelf()
            return
        }
        alive = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screen, filter)
        handler.post { runCatching { Watch.checkGap(this) }; beat() }
        update()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        update()
        return START_STICKY
    }

    override fun onDestroy() {
        if (alive) unregisterReceiver(screen)
        alive = false
        current = null
        notifications().cancel(WARNING_ID)
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
        super.onDestroy()
    }

    private fun usable() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    // Runs on the watch thread, so a poll in progress cannot end up with a second loop beside it.
    private fun update() {
        handler.post {
            handler.removeCallbacks(poll)
            // Locking the phone leaves the app, so its warning goes too.
            if (!usable()) notifications().cancel(WARNING_ID)
            runCatching { LockLinks.sync(this) }.onFailure { Log.w("NightSky", "lock links failed", it) }
            poll.run()
        }
    }

    private fun notifications() = getSystemService(NotificationManager::class.java)

    private fun warn(pkg: String?, now: Long) {
        val gate = NightSky.gate(this)
        val left = pkg?.let(gate::passLeftMs) ?: 0
        val step = warning.on(pkg, left, gate.settings.minutesInside, now)
        if (step.hide) notifications().cancel(WARNING_ID)
        val app = step.show ?: return
        val name = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(app, 0)).toString() }.getOrDefault(app)
        // High importance makes it show over the app; no sound and an empty vibration keep it quiet.
        val channel = NotificationChannel("ending", getString(R.string.channel_ending), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            vibrationPattern = longArrayOf(0)
        }
        notifications().createNotificationChannel(channel)
        val note = Notification.Builder(this, "ending").setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(getString(R.string.one_minute, name)).setTimeoutAfter(left).build()
        notifications().notify(WARNING_ID, note)
    }

    private fun beat() {
        beatAt = SystemClock.elapsedRealtime()
        Shuffler.day(this)
        // After "pause everything" there is no beat, or the next start would report a gap.
        if (!NightSky.gate(this).settings.running) return
        Watch.prefs(this).edit().putLong("beat", System.currentTimeMillis()).apply()
    }

    private fun check() {
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - beatAt >= 60_000) beat()
        val now = System.currentTimeMillis()
        // Events can be written late, so each read overlaps the last one; a changed clock starts over.
        val from = if (readUntil == 0L || now < readUntil) now - 3_600_000 else readUntil - 1_000
        current = Watching.lastResumed(Phone.events(this, from, now + 1), current)
        readUntil = now
        warn(current, elapsed)
        val pkg = current ?: return
        if (!NightSky.gate(this).shouldPause(pkg)) return
        if (!Watching.needsStart(pkg, GateActivity.onScreen, startedPkg, startedAt, elapsed)) return
        startedPkg = pkg
        startedAt = elapsed
        startActivity(GateActivity.intent(this, pkg))
    }
}
