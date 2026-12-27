package app.nightsky

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.nightsky.core.NightSky
import app.nightsky.quiet.DigestRun
import java.text.DateFormat
import java.util.Date

/** Starting, stopping and remembering the watcher. */
object Watch {
    fun prefs(c: Context) = c.getSharedPreferences("watch", Context.MODE_PRIVATE)

    fun ensure(c: Context) {
        if (!NightSky.gate(c).settings.running) return
        schedule(c)
        if (WatchService.alive) return
        // Android may refuse a start from the background; the next alarm, unlock or app open tries again.
        runCatching { c.startForegroundService(Intent(c, WatchService::class.java)) }
    }

    fun stop(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(alarm(c))
        c.stopService(Intent(c, WatchService::class.java))
        prefs(c).edit().remove("beat").apply()
    }

    fun setRunning(c: Context, on: Boolean) {
        NightSky.gate(c).settings.running = on
        if (on) ensure(c) else stop(c)
    }

    private fun alarm(c: Context) = PendingIntent.getBroadcast(c, 0, Intent(c, RestartReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun schedule(c: Context) {
        val quarter = AlarmManager.INTERVAL_FIFTEEN_MINUTES
        c.getSystemService(AlarmManager::class.java)
            .setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + quarter, quarter, alarm(c))
    }

    /** Called when the watcher starts: says so if the phone was used for long while it was not running. */
    fun checkGap(c: Context) {
        val last = prefs(c).getLong("beat", 0)
        val now = System.currentTimeMillis()
        if (last == 0L || now - last < Watching.GAP_MS) return
        if (Watching.usableMs(Phone.events(c, last, now), last, now) < Watching.GAP_MS) return
        prefs(c).edit().putLong("off_from", last).putLong("off_to", now).apply()
        val n = builder(c, "alerts", c.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_DEFAULT)
            .setContentTitle(c.getString(R.string.off_title)).setContentText(offText(c)).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(2, n)
    }

    fun offText(c: Context): String? {
        val from = prefs(c).getLong("off_from", 0)
        val to = prefs(c).getLong("off_to", 0)
        if (from == 0L) return null
        val f = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        return c.getString(R.string.off_text, f.format(Date(from)), f.format(Date(to)))
    }

    fun builder(c: Context, channel: String, name: String, importance: Int): Notification.Builder {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel, name, importance))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_moon).setContentIntent(open)
    }
}

/** Boot, app update, a changed clock and the 15-minute alarm. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RecapReceiver.schedule(context)
        Watch.ensure(context)
        UseStore.get(context).keepOnceADay()
        // A digest whose time passed while the phone was off, or after a changed clock.
        DigestRun.check(context)
    }
}
