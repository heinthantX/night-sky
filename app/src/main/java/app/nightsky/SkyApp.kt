package app.nightsky

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import app.nightsky.core.NightSky
import app.nightsky.home.ScreenOff
import app.nightsky.quiet.DigestRun

class SkyApp : Application() {
    @Volatile private var cached: NeverPause? = null
    @Volatile private var cachedAt = 0L

    private fun neverPause(): NeverPause {
        val now = SystemClock.elapsedRealtime()
        cached?.takeIf { now - cachedAt < 60_000 }?.let { return it }
        return Phone.neverPause(this).also { cached = it; cachedAt = now }
    }

    override fun onCreate() {
        super.onCreate()
        NightSky.neverPause = ::neverPause
        NightSky.ensureWatching = { Watch.ensure(it) }
        RecapReceiver.schedule(this)
        NewAppWatch.look(this)
        ScreenOff.restore(this)
        DigestRun.check(this)
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                cached = null
                if (intent.action == Intent.ACTION_PACKAGE_ADDED) NewAppWatch.look(context)
            }
        }, changes)
    }
}
