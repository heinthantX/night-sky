package app.nightsky.quiet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import app.nightsky.core.NightSky
import app.nightsky.core.NotifyMode
import app.nightsky.core.Quiet
import java.time.LocalDateTime

/** Applies the user's choice to each new notification. When control is switched off it touches nothing. */
class QuietListener : NotificationListenerService() {
    companion object {
        private const val SILENT = "silent_copies"
        private const val WAITED = "waited"
        private const val MAX_COPIES = 24
        private const val WAITED_ID = 7001
    }

    private val main = Handler(Looper.getMainLooper())
    private val seen = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(e: Map.Entry<String, Long>) = size > 200
    }
    private var quietSince = 0L
    private val tick = object : Runnable {
        override fun run() { announceWaiting(); DigestRun.check(this@QuietListener); main.postDelayed(this, 60_000) }
    }

    override fun onListenerConnected() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(SILENT, getString(R.string.quiet_channel_silent), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(WAITED, getString(R.string.quiet_channel_waited), NotificationManager.IMPORTANCE_LOW))
        main.removeCallbacks(tick); main.post(tick)
        NightSky.ensureWatching(this)
    }

    override fun onListenerDisconnected() { main.removeCallbacks(tick) }

    override fun onNotificationPosted(sbn: StatusBarNotification, ranking: RankingMap) {
        val gate = NightSky.gate(this)
        val s = gate.settings
        if (!s.manageNotifications || seen.put(sbn.key, sbn.postTime) == sbn.postTime) return
        val asleep = gate.isAsleep(sbn.packageName)
        val mode = s.usable(Quiet.decide(s.notifyMode(sbn.packageName, asleep), asleep, s.quietTimes, LocalDateTime.now()))
        val n = sbn.notification
        when (Sorter.act(facts(sbn, ranking), mode, protectedApps())) {
            Action.LEAVE -> Unit
            Action.REMOVE -> cancelNotification(sbn.key)
            Action.KEEP_IN_APP -> { keep(sbn); cancelNotification(sbn.key) }
            Action.KEEP_FOR_DIGEST -> {
                // Without this permission no digest could show it again, so it stays where it is.
                if (getSystemService(NotificationManager::class.java).areNotificationsEnabled()) { keep(sbn, waiting = true); cancelNotification(sbn.key) }
            }
            Action.REPOST_SILENT -> {
                // The copy goes out first: if it fails, the original stays instead of being lost.
                val shown = runCatching { showCopy(sbn, n) }.getOrDefault(false)
                if (shown) cancelNotification(sbn.key)
            }
        }
    }

    private fun facts(sbn: StatusBarNotification, ranking: RankingMap): Incoming {
        val n = sbn.notification
        val r = Ranking()
        val quiet = ranking.getRanking(sbn.key, r) && r.importance <= NotificationManager.IMPORTANCE_LOW
        return Incoming(
            sbn.packageName, n.category, sbn.isClearable,
            n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION), n.flags and Notification.FLAG_GROUP_SUMMARY != 0, quiet,
        )
    }

    private fun protectedApps(): Set<String> =
        setOfNotNull(packageName, "android", "com.android.systemui", getSystemService(TelecomManager::class.java).defaultDialerPackage)

    private fun text(n: Notification, key: String) = n.extras.getCharSequence(key)?.toString().orEmpty()

    private fun label(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun keep(sbn: StatusBarNotification, waiting: Boolean = false) {
        val n = sbn.notification
        val body = text(n, Notification.EXTRA_BIG_TEXT).ifEmpty { text(n, Notification.EXTRA_TEXT) }
        HeldStore.get(this).add(Held(sbn.key, sbn.packageName, text(n, Notification.EXTRA_TITLE), body, sbn.postTime), n.contentIntent, waiting)
    }

    /** A soundless copy with the same text, tap target and actions, so replying still works. */
    private fun showCopy(sbn: StatusBarNotification, n: Notification): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return false
        val copies = nm.activeNotifications.filter { it.notification.channelId == SILENT }
        if (copies.size >= MAX_COPIES && copies.none { it.tag == sbn.key }) { keep(sbn); return true }
        val body = text(n, Notification.EXTRA_BIG_TEXT).ifEmpty { text(n, Notification.EXTRA_TEXT) }
        val b = Notification.Builder(this, SILENT)
            .setSmallIcon(R.drawable.quiet_dot)
            .setSubText(label(sbn.packageName))
            .setContentTitle(n.extras.getCharSequence(Notification.EXTRA_TITLE))
            .setContentText(n.extras.getCharSequence(Notification.EXTRA_TEXT))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setLargeIcon(n.getLargeIcon())
            .setContentIntent(n.contentIntent)
            .setAutoCancel(true)
            .setWhen(n.`when`).setShowWhen(true)
            .setVisibility(n.visibility)
            .setGroup(sbn.packageName)
        n.actions?.forEach { b.addAction(it) }
        nm.notify(sbn.key, 1, b.build())
        return true
    }

    /** One soft summary when a quiet time ends and something was kept. */
    private fun announceWaiting() {
        val s = NightSky.gate(this).settings
        val quiet = s.manageNotifications && s.quietTimes.any { it.isActive(LocalDateTime.now()) }
        if (quiet) { if (quietSince == 0L) quietSince = System.currentTimeMillis(); return }
        if (quietSince == 0L) return
        val waited = HeldStore.get(this).countSince(quietSince)
        quietSince = 0
        if (waited == 0) return
        val open = PendingIntent.getActivity(this, 0, Intent("app.nightsky.NOTIFICATIONS").setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(
            WAITED_ID,
            Notification.Builder(this, WAITED).setSmallIcon(R.drawable.quiet_dot).setContentIntent(open).setAutoCancel(true)
                .setContentTitle(resources.getQuantityString(R.plurals.quiet_waited, waited, waited)).build(),
        )
    }
}
