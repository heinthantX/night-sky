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
