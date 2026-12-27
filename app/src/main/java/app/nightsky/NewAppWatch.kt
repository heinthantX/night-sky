package app.nightsky

import android.content.Context
import android.util.Log
import app.nightsky.core.NewApps
import app.nightsky.core.NightSky
import java.util.concurrent.Executors

/** Remembers when each app was first on this phone, and wakes the new ones when the user wants that. */
object NewAppWatch {
    private val worker = Executors.newSingleThreadExecutor()

    fun look(context: Context) {
        val c = context.applicationContext
        worker.execute { runCatching { now(c) }.onFailure { Log.w("NightSky", "new apps", it) } }
    }

    private fun now(c: Context) {
        val gate = NightSky.gate(c)
        val s = gate.settings
        val installed = Phone.apps(c).associate { it.pkg to it.installedAt }
        // An empty list means the lookup failed; the next one would take every app for a new one.
        if (installed.isEmpty()) return
        val seen = s.seenApps
        val look = NewApps.look(seen, installed, gate.everPaused())
        if (look.seen != seen) s.seenApps = look.seen
        if (look.fresh.isNotEmpty() && s.newStartsAwake && s.allowedOrNull != null) s.allowed += look.fresh
    }
}
