package app.nightsky.look

import android.content.Context
import android.os.SystemClock
import app.nightsky.core.NightSky
import app.nightsky.core.Rules
import app.nightsky.core.Shuffle
import java.time.LocalDateTime

/** The first day seen is only remembered; a later, different day is a new day. */
internal fun isNewDay(last: String?, today: String) = last != null && last != today

/**
 * Changes the picture by itself. Both the wallpaper and the watcher hear of an unlock, and either one can be missing:
 * the wallpaper while another one is set, the watcher while everything is paused. So both call this, and it acts once.
 */
object Shuffler {
    private const val SAME_UNLOCK_MS = 3_000L
    private var last = -SAME_UNLOCK_MS

    @Synchronized
    fun unlocked(c: Context) {
        val s = NightSky.gate(c).settings
        val now = SystemClock.elapsedRealtime()
        if (s.shuffle == Shuffle.UNLOCK && now - last >= SAME_UNLOCK_MS) { last = now; s.shufflePicture() }
        day(c)
    }

    @Synchronized
    fun day(c: Context) {
        val prefs = c.getSharedPreferences("look", Context.MODE_PRIVATE)
        val today = Rules.dayOf(LocalDateTime.now()).toString()
        val before = prefs.getString("day", null)
        if (before == today) return
        // Written first, so a crash skips one change instead of making it twice.
        prefs.edit().putString("day", today).commit()
        val s = NightSky.gate(c).settings
        if (isNewDay(before, today) && s.shuffle == Shuffle.DAY) s.shufflePicture()
    }
}
