package app.nightsky.home

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Process
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.core.Settings

/** The shortcuts apps offer when they are held, like "New chat". Android shows them only to the current home app. */
object Shortcuts {
    private const val SHOWN = 5
    private const val ANY = ShortcutQuery.FLAG_MATCH_DYNAMIC or ShortcutQuery.FLAG_MATCH_MANIFEST or ShortcutQuery.FLAG_MATCH_PINNED
    private fun service(c: Context) = c.getSystemService(LauncherApps::class.java)

    fun allowed(c: Context) = runCatching { service(c).hasShortcutHostPermission() }.getOrDefault(false)

    /** null when Android gives no answer: another home app is in use, or the phone was never unlocked since it started. */
    private fun ask(c: Context, query: ShortcutQuery): List<ShortcutInfo>? =
        if (!allowed(c)) null else runCatching { service(c).getShortcuts(query, Process.myUserHandle()) }.getOrNull()

    /** The app's own fixed ones first, then the changing ones, as other home screens show them. */
    fun of(c: Context, pkg: String): List<ShortcutInfo> =
        ask(c, ShortcutQuery().setPackage(pkg).setQueryFlags(ShortcutQuery.FLAG_MATCH_DYNAMIC or ShortcutQuery.FLAG_MATCH_MANIFEST))
            .orEmpty().filter { it.isEnabled }.sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank })).take(SHOWN)

    fun find(c: Context, link: Link): ShortcutInfo? = found(c, link)?.firstOrNull { it.isEnabled }

    /** True only when Android says so; without an answer the shortcut stays. */
    fun isGone(c: Context, link: Link) = found(c, link)?.none { it.isEnabled } ?: false

    private fun found(c: Context, link: Link): List<ShortcutInfo>? {
        val pkg = link.pkg ?: return null
        val id = link.shortcutId ?: return null
        return ask(c, ShortcutQuery().setPackage(pkg).setShortcutIds(listOf(id)).setQueryFlags(ANY))
    }

    fun label(info: ShortcutInfo): String = (info.shortLabel ?: info.longLabel ?: info.id).toString()

    fun icon(c: Context, info: ShortcutInfo, px: Int): Bitmap? = runCatching {
        service(c).getShortcutIconDrawable(info, 0)?.let { d ->
            createBitmap(px, px).also { d.setBounds(0, 0, px, px); d.draw(Canvas(it)) }
        }
    }.getOrNull()

    fun start(c: Context, info: ShortcutInfo) = runCatching { service(c).startShortcut(info, null, null) }.isSuccess

    /** Opens the shortcut, or its app when the shortcut is gone. */
    fun open(c: Context, link: Link) {
        val info = find(c, link)
        if (info == null || !start(c, info)) link.pkg?.let { FullTheme.launch(c, it) }
    }

    fun saveLinks(c: Context, s: Settings, links: List<Link>) {
        s.lockLinks = links
        syncPins(c, s)
    }

    /**
     * Tells Android which shortcuts are in use on the lock screen, in the bottom row and on the pages, so their apps
     * cannot quietly drop them. Android keeps one list per app, so all places are always sent together.
     */
    @Synchronized
    fun syncPins(c: Context, s: Settings) {
        if (!allowed(c)) return
        val prefs = c.getSharedPreferences("pins", Context.MODE_PRIVATE)
        val before = prefs.getString("pinned", "").orEmpty().lines().mapNotNull(Link::decode)
        val now = HomePages.shortcutsInUse(s.lockLinks, s.dock, s.homePages)
        if (before.toSet() == now.toSet()) return
        // Only what Android took is remembered; the rest is tried again after the next change.
        val taken = runCatching { Link.pins(before, now).forEach { (pkg, ids) -> service(c).pinShortcuts(pkg, ids, Process.myUserHandle()) } }
        if (taken.isSuccess) prefs.edit { putString("pinned", now.joinToString("\n") { it.encode() }) }
    }

    enum class Pinned { ON, OFF, FULL }

    /** Puts something on the lock screen, or takes it off. */
    fun toggle(c: Context, s: Settings, link: Link): Pinned {
        // One that no longer exists must not hold a place nobody can see.
        val links = s.lockLinks.filterNot { isGone(c, it) }
        if (link in links) { saveLinks(c, s, links - link); return Pinned.OFF }
        if (links.size >= HomePages.MAX_LINKS) return Pinned.FULL
        saveLinks(c, s, links + link)
        s.lockLinksOn = true
        return Pinned.ON
    }
}
