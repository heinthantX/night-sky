package app.nightsky.core

import java.util.UUID

/**
 * Decides when an app must pause and records what happened. Thread safe: the watcher service and the
 * pause screen both call it. Waits and passes use time since boot, so changing the clock breaks nothing.
 */
class Gate(
    private val kv: Kv,
    private val clock: Clock,
    private val log: EventLog,
    val settings: Settings,
    /** Packages that must never be paused (home app, dialer, keyboard...). Asked each time: defaults can change. */
    private val neverPause: () -> Set<String> = { emptySet() },
) {
    companion object { const val RESUME_WINDOW_MS = 60_000L }

    @Synchronized fun isAsleep(pkg: String) = pkg !in settings.allowed && pkg !in neverPause()

    @Synchronized fun hasPass(pkg: String): Boolean = passLeftMs(pkg) > 0

    /** Time left inside [pkg], 0 when there is no valid pass (also after a reboot). */
    @Synchronized fun passLeftMs(pkg: String): Long {
        val (boot, until) = kv.get("pass_$pkg")?.split(':')?.takeIf { it.size == 2 } ?: return 0
        if (boot.toIntOrNull() != clock.boot()) return 0
        return ((until.toLongOrNull() ?: 0) - clock.elapsed()).coerceAtLeast(0)
    }

    @Synchronized fun shouldPause(pkg: String) = settings.running && isAsleep(pkg) && !hasPass(pkg)

    /** Starts a pause, or picks up the one for this app that was left under a minute ago. */
    @Synchronized fun begin(pkg: String): Pause {
        left()?.takeIf { it.pkg == pkg }?.let { return it }
        val visit = today("visits") + 1
        val total = Rules.waitSeconds(settings.firstPause, settings.stepPause, visit, settings.extra(Rules.partOf(clock.now().hour))) * 1000L
        val p = Pause(UUID.randomUUID().toString(), pkg, visit, total, total)
        kv.put(countKey("visits") to visit.toString(), "open" to encode(p))
        return p
    }

    /** The pause left the screen without an answer (a call, the home button, screen off). */
    @Synchronized fun leave(p: Pause, remainingMs: Long) {
        if (openId() == p.id) kv.put("open" to encode(p.copy(remainingMs = remainingMs.coerceIn(0, p.totalMs))))
    }

    @Synchronized fun turnBack(p: Pause, mood: Mood?): Boolean {
        if (!finish(p, Outcome.BACK, mood = mood)) return false
        if (settings.shuffle == Shuffle.TURN_BACK) settings.shufflePicture()
        return true
    }

    @Synchronized fun goIn(p: Pause): Boolean {
        if (openId() != p.id) return false
        givePass(p.pkg)
        return finish(p, Outcome.WENT_IN)
    }

    /** Skips left today; null = unlimited. */
    @Synchronized fun skipsLeft(): Int? = Rules.skipsLeft(settings.skipLimit, today("skipped"))

    @Synchronized fun skip(p: Pause, reason: Reason): Boolean {
        if (openId() != p.id || skipsLeft() == 0) return false
        givePass(p.pkg)
        kv.put(countKey("skipped") to (today("skipped") + 1).toString())
        return finish(p, Outcome.SKIPPED, reason = reason)
    }

    fun week(): Week {
        val today = Rules.dayOf(clock.now())
        return Week.endingAt(today, log.since(today.minusDays(6)))
    }

    fun turnedBackToday(): Int = week().backOn(Rules.dayOf(clock.now()))
    /** Every app that was ever paused here, also those that are no longer on the phone. */
    fun everPaused(): Set<String> = log.since(java.time.LocalDate.ofEpochDay(0)).map { it.pkg }.toSet()
    fun constellation(): List<Mood> = Rules.constellation(log.moods())
    fun suggestion(): Suggestion? = Rules.suggest(week().events, settings::extra)

    /** Clears the history only; rules and the allowed list stay. */
    @Synchronized fun deleteData() { log.clear(); settings.bump() }

    private fun givePass(pkg: String) =
        kv.put("pass_$pkg" to "${clock.boot()}:${clock.elapsed() + settings.minutesInside * 60_000L}")

    /** Writes the outcome once: the second tap finds no open pause. */
    private fun finish(p: Pause, o: Outcome, mood: Mood? = null, reason: Reason? = null): Boolean {
        if (openId() != p.id) return false
        kv.put("open" to null)
        val now = clock.now()
        // A turn back without a mood still counts as one dot, so it is stored as so-so.
        val m = if (o == Outcome.BACK) mood ?: Mood.SOSO else null
        log.add(PauseEvent(p.id, clock.epoch(), Rules.dayOf(now), Rules.partOf(now.hour), p.pkg, o, m, reason, (p.totalMs / 1000).toInt()))
        settings.bump()
        return true
    }

    private fun countKey(name: String) = "${name}_day"
    private fun today(name: String): Int {
        val day = Rules.dayOf(clock.now()).toString()
        if (kv.get("count_day") != day) kv.put("count_day" to day, countKey("visits") to null, countKey("skipped") to null)
        return kv.get(countKey(name))?.toIntOrNull() ?: 0
    }

    private fun encode(p: Pause) = listOf(p.id, p.pkg, p.visit, p.totalMs, p.remainingMs, clock.boot(), clock.elapsed()).joinToString("|")
    private fun openId() = kv.get("open")?.substringBefore('|')
    private fun left(): Pause? {
        val f = kv.get("open")?.split('|')?.takeIf { it.size == 7 } ?: return null
        val age = clock.elapsed() - f[6].toLong()
        if (f[5].toInt() != clock.boot() || age > RESUME_WINDOW_MS) return null
        return Pause(f[0], f[1], f[2].toInt(), f[3].toLong(), f[4].toLong())
    }
}
