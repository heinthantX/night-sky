package app.nightsky.quiet

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.nightsky.core.Digest
import app.nightsky.core.Gate
import app.nightsky.core.NightSky
import app.nightsky.core.NotifyMode
import app.nightsky.core.Quiet
import app.nightsky.look.Icons
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors

/** Shows what was collected: one card for each app, at the times the user chose. */
object DigestRun {
    private const val CHANNEL = "digest"
    private const val ID = 7100
    /** Android stops an app at 50 notifications; the silent copies need some of them. */
    private const val MAX_CARDS = 20
    private const val MAX_LINES = 6
    private val worker = Executors.newSingleThreadExecutor()

    private fun prefs(c: Context) = c.getSharedPreferences("digest", Context.MODE_PRIVATE)

    /**
     * Shows whatever should be visible by now and sets the next alarm. Calling it at any time, and more than once, is
     * safe: a card has the same id for its app, and notifications count as shown only after their card is up.
     */
    fun check(context: Context, now: Boolean = false, done: () -> Unit = {}) {
        val c = context.applicationContext
        worker.execute {
            runCatching { show(c, now) }.onFailure { Log.w("NightSky", "digest failed", it) }
            runCatching { schedule(c) }.onFailure { Log.w("NightSky", "digest alarm failed", it) }
            done()
        }
    }

    private fun time(ms: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())

    private fun show(c: Context, all: Boolean) {
        val gate = NightSky.gate(c)
        val s = gate.settings
        val ms = System.currentTimeMillis()
        val clock = time(ms)
        val last = prefs(c).getLong("last", 0)
        // The first time ever, and a clock that was set back, count from now.
        if (last == 0L || last > ms) prefs(c).edit().putLong("last", ms).apply()
        val due = all || last > 0 && Digest.isDue(s.digestTimes, time(last), clock)
        val waiting = HeldStore.get(c).waiting().groupBy { it.pkg }
        // Apps whose digest time passed during a stricter quiet time; they are shown when that ends.
        val owed = prefs(c).getStringSet("owed", null).orEmpty().toSet()
        val ready = if (!c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) emptyMap()
        else waiting.filterKeys { pkg -> all || Digest.fate(mode(gate, pkg, clock), due || pkg in owed) == Digest.Fate.SHOW }
        if (ready.isNotEmpty()) cards(c, gate, ready)
        val late = (if (due) waiting.keys else owed intersect waiting.keys) - ready.keys
        if (due || late != owed) prefs(c).edit().putStringSet("owed", late).apply()
        // Written last: a crash before this shows the same cards again, in the same places.
        if (due) prefs(c).edit().putLong("last", ms).apply()
    }

    private fun mode(gate: Gate, pkg: String, now: LocalDateTime): app.nightsky.core.NotifyMode {
        val s = gate.settings
        if (!s.manageNotifications) return app.nightsky.core.NotifyMode.RING
        val asleep = gate.isAsleep(pkg)
        return s.usable(Quiet.decide(s.notifyMode(pkg, asleep), asleep, s.quietTimes, now))
    }

    private fun cards(c: Context, gate: Gate, ready: Map<String, List<Held>>) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.quiet_channel_digest), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        // The newest apps get a card; the rest stay in the list of Night Sky, which the last card opens.
        val apps = ready.entries.sortedByDescending { it.value.last().at }
        apps.take(MAX_CARDS).forEach { (pkg, list) ->
            nm.notify(pkg, ID, card(c, gate, pkg, list))
            HeldStore.get(c).shown(pkg, list.last().at)
        }
        val rest = apps.drop(MAX_CARDS)
        if (rest.isEmpty()) return
        val n = rest.sumOf { it.value.size }
        nm.notify(ID, builder(c).setContentIntent(list(c)).setContentTitle(c.resources.getQuantityString(R.plurals.quiet_waited, n, n)).build())
        rest.forEach { (pkg, list) -> HeldStore.get(c).shown(pkg, list.last().at) }
    }

    private fun builder(c: Context) = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.quiet_dot).setAutoCancel(true)

    private fun list(c: Context) =
        PendingIntent.getActivity(c, 0, Intent("app.nightsky.NOTIFICATIONS").setPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE)

    private fun card(c: Context, gate: Gate, pkg: String, list: List<Held>): Notification {
        val label = runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)
        val lines = list.asReversed().map { h -> listOf(h.title, h.text).filter { it.isNotEmpty() }.joinToString(": ").ifEmpty { label } }
        val style = Notification.InboxStyle()
        lines.take(MAX_LINES).forEach(style::addLine)
        if (lines.size > MAX_LINES) style.setSummaryText(c.getString(R.string.quiet_digest_more, lines.size - MAX_LINES))
        // One notification opens what it was about; several open their app.
        val target = (if (list.size == 1) HeldStore.get(c).targets[list[0].key] else null)
            ?: c.packageManager.getLaunchIntentForPackage(pkg)?.let { PendingIntent.getActivity(c, pkg.hashCode(), it, PendingIntent.FLAG_IMMUTABLE) }
            ?: list(c)
        return builder(c)
            .setContentTitle(if (list.size == 1) label else c.getString(R.string.quiet_digest_title, label, list.size))
            .setContentText(lines[0]).setStyle(style).setNumber(list.size)
            .setLargeIcon(Icons.bitmap(c, 128, pkg, label, gate.isAsleep(pkg)))
            .setContentIntent(target).setWhen(list.last().at).setShowWhen(true)
            // What is inside stays private on a locked screen, whatever its app had asked for.
            .setVisibility(Notification.VISIBILITY_PRIVATE).build()
    }

    /** Not to the second: it also comes while the phone sleeps, at most some minutes late. */
    private fun schedule(c: Context) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(c, 0, Intent(c, DigestReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val s = NightSky.gate(c).settings
        val next = if (s.manageNotifications) Digest.next(s.digestTimes, LocalDateTime.now()) else null
        if (next == null) return alarms.cancel(intent)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
    }
}

class DigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        DigestRun.check(context) { pending.finish() }
    }
}
