package app.nightsky.home

import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import app.nightsky.R
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.core.NightSky
import app.nightsky.look.Icons

/**
 * A row of shortcuts on the lock screen. Android lets no app add its own lock screen buttons,
 * so this is one silent notification that is only there while the phone is locked.
 */
object LockLinks {
    private const val CHANNEL = "lock_links"
    private const val ID = 5
    private val cells = listOf(R.id.link1, R.id.link2, R.id.link3, R.id.link4)
    private val images = listOf(R.id.link1_icon, R.id.link2_icon, R.id.link3_icon, R.id.link4_icon)
    private val names = listOf(R.id.link1_name, R.id.link2_name, R.id.link3_name, R.id.link4_name)

    /** Shows or removes the row, whichever fits the phone's state right now. */
    fun sync(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val away = !c.getSystemService(PowerManager::class.java).isInteractive || c.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val s = NightSky.gate(c).settings
        val links = if (away && s.lockLinksOn) s.lockLinks.filterNot { Shortcuts.isGone(c, it) } else emptyList()
        if (links.isEmpty()) return nm.cancel(ID)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.lock_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val note = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_moon)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(row(c, links, big = false)).setCustomBigContentView(row(c, links, big = true))
            .setContentTitle(c.getString(R.string.lock_title))
            .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build()
        nm.notify(ID, note)
    }

    fun name(c: Context, link: Link): String = when (link.kind) {
        Link.Kind.PAGE -> NightSky.gate(c).settings.homePages.firstOrNull { it.id == link.value }?.name.orEmpty()
        Link.Kind.APP -> appName(c, link.value)
        Link.Kind.SHORTCUT -> Shortcuts.find(c, link)?.let(Shortcuts::label) ?: appName(c, link.pkg.orEmpty())
    }

    fun appName(c: Context, pkg: String): String =
        runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)

    fun icon(c: Context, link: Link, px: Int): Bitmap {
        Shortcuts.find(c, link)?.let { info -> Shortcuts.icon(c, info, px)?.let { return it } }
        val pkg = link.pkg
        val asleep = pkg != null && NightSky.gate(c).isAsleep(pkg)
        // A page has no package, so it gets the letter of its name.
        return Icons.bitmap(c, px, pkg ?: "page", name(c, link), asleep)
    }

    private fun row(c: Context, links: List<Link>, big: Boolean) =
        RemoteViews(c.packageName, if (big) R.layout.lock_links_big else R.layout.lock_links).apply {
            cells.forEachIndexed { i, cell ->
                val link = links.getOrNull(i)
                setViewVisibility(cell, if (link == null) View.GONE else View.VISIBLE)
                if (link == null) return@forEachIndexed
                val label = name(c, link)
                setImageViewBitmap(images[i], icon(c, link, if (big) 132 else 96))
                setContentDescription(cell, label)
                if (big) setTextViewText(names[i], label)
                val open = Intent(c, LinkActivity::class.java).setData(Uri.fromParts("nightsky", link.encode(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setOnClickPendingIntent(cell, PendingIntent.getActivity(c, i, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }
}

/** Android asks for the unlock before it starts this; then it only passes the user on. */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.data?.schemeSpecificPart?.let(Link::decode)?.let { runCatching { FullTheme.open(this, it) } }
        finish()
    }
}
