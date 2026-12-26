package app.nightsky

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nightsky.core.NightSky
import app.nightsky.core.Outcome
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The Sunday evening note about the week. */
class RecapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val today = LocalDate.now()
        prefs(context).edit().putString("sent", today.toString()).apply()
        send(context)
        schedule(context)
    }

    private fun send(c: Context) {
        if (!enabled(c)) return
        val week = NightSky.gate(c).week()
        if (week.events.isEmpty()) return
        val back = week.count(Outcome.BACK)
        val open = PendingIntent.getActivity(
            c, 1, Intent(c, MainActivity::class.java).setAction("app.nightsky.WEEK"), PendingIntent.FLAG_IMMUTABLE,
        )
        // Quiet, because Android folds two louder ones together and the lock screen shortcuts would shrink to a title.
        val note = Watch.builder(c, "recap", c.getString(R.string.channel_recap), NotificationManager.IMPORTANCE_LOW)
            .setContentTitle(c.resources.getQuantityString(R.plurals.recap_title, back, back))
            .setContentIntent(open).setAutoCancel(true).build()
        c.getSystemService(NotificationManager::class.java).notify(3, note)
    }

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("recap", Context.MODE_PRIVATE)
        fun enabled(c: Context) = prefs(c).getBoolean("on", true)
        fun setEnabled(c: Context, on: Boolean) = prefs(c).edit().putBoolean("on", on).apply()

        /** Replaces any alarm already set, so it is safe to call at every start. */
        fun schedule(c: Context) {
            val sent = prefs(c).getString("sent", null)?.let(LocalDate::parse)
            val at = Recap.next(LocalDateTime.now(), sent).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val alarm = PendingIntent.getBroadcast(c, 0, Intent(c, RecapReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC_WAKEUP, at, alarm)
        }
    }
}
