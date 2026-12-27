package app.nightsky.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** What happens to an app's notifications, from least to most strict. */
enum class NotifyMode {
    /** Rings even during a schedule. */
    ALWAYS,
    /** Left exactly as the app sent it. */
    RING,
    /** Shown in the notification shade without sound. */
    SILENT,
    /** Collected, and shown together at the times of the digest. */
    DIGEST,
    /** Kept only in Night Sky's own list. */
    IN_APP,
    /** Removed and not kept. */
    BLOCK,
}

/** Weekly quiet time. [to] at or before [from] means it ends the next morning; [days] are the days it starts on. */
data class QuietTime(
    val id: String,
    val name: String,
    val days: Set<DayOfWeek>,
    val from: LocalTime,
    val to: LocalTime,
    /** For apps that sleep, and for all other apps. */
    val asleep: NotifyMode,
    val others: NotifyMode,
    val on: Boolean = true,
) {
    fun isActive(now: LocalDateTime): Boolean {
        if (!on) return false
        val t = now.toLocalTime()
        return if (from < to) now.dayOfWeek in days && t >= from && t < to
        else (now.dayOfWeek in days && t >= from) || (now.dayOfWeek.minus(1) in days && t < to)
    }
}

object Quiet {
    /** During a quiet time the stricter of the app's own choice and the schedule wins; ALWAYS ignores schedules. */
    fun decide(own: NotifyMode, isAsleep: Boolean, times: List<QuietTime>, now: LocalDateTime): NotifyMode {
        if (own == NotifyMode.ALWAYS) return own
        return times.filter { it.isActive(now) }.map { if (isAsleep) it.asleep else it.others }.plus(own).max()
    }

    fun encode(times: List<QuietTime>): String = times.joinToString("\n") { q ->
        listOf(q.id, q.name.replace('|', ' ').replace('\n', ' '), q.days.sorted().joinToString(",") { it.value.toString() },
            q.from, q.to, q.asleep, q.others, q.on).joinToString("|")
    }

    /** Unreadable lines are dropped, so one bad row never loses the others. */
    fun decode(text: String): List<QuietTime> = text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        runCatching {
            val f = line.split('|')
            QuietTime(f[0], f[1], f[2].split(',').filter { it.isNotEmpty() }.map { DayOfWeek.of(it.toInt()) }.toSet(),
                LocalTime.parse(f[3]), LocalTime.parse(f[4]), NotifyMode.valueOf(f[5]), NotifyMode.valueOf(f[6]), f[7].toBoolean())
        }.getOrNull()
    }
}

/** One time of day at which the collected notifications are shown. */
data class DigestTime(val time: LocalTime, val days: Set<DayOfWeek> = DayOfWeek.entries.toSet())

object Digest {
    const val MAX_TIMES = 12
    val START = listOf(DigestTime(LocalTime.of(12, 30)), DigestTime(LocalTime.of(18, 0)))

    fun next(times: List<DigestTime>, now: LocalDateTime): LocalDateTime? = times.flatMap { t ->
        (0L..7L).map { now.toLocalDate().plusDays(it) }.filter { it.dayOfWeek in t.days }.map { it.atTime(t.time) }
    }.filter { it > now }.minOrNull()

    /** The latest time that has passed, today's or an earlier day's. */
    fun previous(times: List<DigestTime>, now: LocalDateTime): LocalDateTime? = times.flatMap { t ->
        (0L..7L).map { now.toLocalDate().minusDays(it) }.filter { it.dayOfWeek in t.days }.map { it.atTime(t.time) }
    }.filter { it <= now }.maxOrNull()

    /** Whether a time has passed since the last digest. A clock that was set back starts over from now. */
    fun isDue(times: List<DigestTime>, last: LocalDateTime, now: LocalDateTime) = last <= now && previous(times, now)?.let { it > last } == true

    enum class Fate { SHOW, WAIT }

    /**
     * What becomes of a collected notification now. [mode] is what its app has at this moment: something softer than the
     * digest shows it at once, the digest shows it when [due], and a stricter quiet time holds it until that ends.
     */
    fun fate(mode: NotifyMode, due: Boolean): Fate = if (mode < NotifyMode.DIGEST || mode == NotifyMode.DIGEST && due) Fate.SHOW else Fate.WAIT

    fun encode(times: List<DigestTime>) = times.joinToString(";") { t -> "${t.time}|" + t.days.sorted().joinToString(",") { it.value.toString() } }
    fun decode(text: String): List<DigestTime> = text.split(';').mapNotNull { part ->
        runCatching {
            val (time, days) = part.split('|')
            DigestTime(LocalTime.parse(time), days.split(',').map { DayOfWeek.of(it.toInt()) }.toSet())
        }.getOrNull()
    }.distinctBy { it.time }.sortedBy { it.time }
}
