package app.nightsky.core

import java.time.LocalDate

/** One finished pause. [id] is unique, so writing the same pause twice keeps one row. */
data class PauseEvent(
    val id: String,
    val at: Long,
    val day: LocalDate,
    val part: Part,
    val pkg: String,
    val outcome: Outcome,
    val mood: Mood? = null,
    val reason: Reason? = null,
    val waitSeconds: Int = 0,
)

/** A pause on screen, or one that was left and can be resumed. */
data class Pause(val id: String, val pkg: String, val visit: Int, val totalMs: Long, val remainingMs: Long)

class Week(val days: List<LocalDate>, events: List<PauseEvent>) {
    val events: List<PauseEvent> = events.filter { it.day in days }
    fun count(o: Outcome) = events.count { it.outcome == o }
    fun count(r: Reason) = events.count { it.reason == r }
    fun backOn(day: LocalDate) = events.count { it.day == day && it.outcome == Outcome.BACK }
    fun cell(part: Part, day: LocalDate) = events.count { it.part == part && it.day == day }

    /** The pauses of a day, or of the whole week for null, in the order they happened; only one part of the day when asked. */
    fun on(day: LocalDate?, part: Part? = null) =
        events.filter { (day == null || it.day == day) && (part == null || it.part == part) }.sortedBy { it.at }

    companion object {
        fun endingAt(today: LocalDate, events: List<PauseEvent>) =
            Week((6 downTo 0).map { today.minusDays(it.toLong()) }, events)
    }
}

/** Seams that let the pause logic run in plain unit tests. */
interface Kv {
    fun get(key: String): String?
    /** null removes the key. All pairs are written together. */
    fun put(vararg pairs: Pair<String, String?>)
    fun keys(prefix: String): List<String>
}

interface Clock {
    fun elapsed(): Long
    fun boot(): Int
    fun now(): java.time.LocalDateTime
    fun epoch(): Long
}

interface EventLog {
    /** Returns false when this id is already stored. */
    fun add(e: PauseEvent): Boolean
    fun since(day: LocalDate): List<PauseEvent>
    fun moods(): List<Mood>
    fun clear()
}
