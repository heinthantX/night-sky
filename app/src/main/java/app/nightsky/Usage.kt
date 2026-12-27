package app.nightsky

import app.nightsky.core.Outcome
import app.nightsky.core.Part
import app.nightsky.core.PauseEvent
import java.time.LocalDate
import java.time.ZoneId

/** One stretch of time an app was open on the screen. */
data class Session(val pkg: String, val from: Long, val to: Long)

/** Time in each app for each part of one day, in the order of [Part]. Null, not zero, stands for a day nobody measured. */
typealias DayUse = Map<String, List<Long>>

object Usage {
    private val starts = listOf(4, 10, 14, 18, 22)

    /** The six edges of a day's five parts. The day ends at 04:00 of the next one; a changed clock moves the edges with it. */
    fun edges(day: LocalDate, zone: ZoneId): List<Long> =
        (starts.map { day.atTime(it, 0) } + day.plusDays(1).atTime(4, 0)).map { it.atZone(zone).toInstant().toEpochMilli() }

    /** What was open between [from] and [to], also when it was opened before. */
    fun sessions(events: List<UsageEv>, from: Long, to: Long): List<Session> =
        Watching.sessions(events, to).mapNotNull { s ->
            Session(s.pkg, s.from.coerceIn(from, to), s.to.coerceIn(from, to)).takeIf { it.to > it.from }
        }

    /** An app changes its own screens all the time, and a pause covers it for a moment: a short gap is still one visit. */
    fun visits(sessions: List<Session>, gap: Long = 60_000): List<Session> = sessions.sortedBy { it.from }.fold(listOf()) { all, s ->
        val last = all.lastOrNull()
        if (last != null && last.pkg == s.pkg && s.from - last.to < gap) all.dropLast(1) + last.copy(to = maxOf(last.to, s.to)) else all + s
    }

    /** A stretch across an edge counts on both sides. */
    fun perPart(sessions: List<Session>, edges: List<Long>): DayUse = sessions.groupBy { it.pkg }.mapValues { (_, all) ->
        edges.zipWithNext { a, b -> all.sumOf { (minOf(it.to, b) - maxOf(it.from, a)).coerceAtLeast(0) } }
    }

    data class Row(val pkg: String, val cells: List<Long?>) { val total get() = cells.sumOf { it ?: 0 } }
    data class Table(val rows: List<Row>) {
        val columns = rows.firstOrNull()?.cells?.indices?.map { i -> rows.map { it.cells[i] }.let { c -> if (c.all { it == null }) null else c.sumOf { it ?: 0 } } }.orEmpty()
        val total get() = rows.sumOf { it.total }
        /** The largest single cell: which app, which column. */
        val top: Pair<Row, Int>? = rows.flatMap { r -> r.cells.mapIndexed { i, v -> Triple(r, i, v ?: 0) } }.maxByOrNull { it.third }?.takeIf { it.third > 0 }?.let { it.first to it.second }
        val most: Long get() = top?.let { (r, i) -> r.cells[i] } ?: 0
    }

    private fun table(rows: List<Row>) = Table(rows.filter { it.total > 0 }.sortedWith(compareBy({ -it.total }, { it.pkg })))

    /** Apps down, parts of the day across. Less than half a minute is somebody passing by. */
    fun minutes(day: DayUse?, wanted: (String) -> Boolean) =
        table(day.orEmpty().filter { wanted(it.key) && it.value.sum() >= 30_000 }.map { Row(it.key, it.value) })

    /** Apps down, days across; a day without a measurement stays empty. */
    fun minutes(days: List<DayUse?>, wanted: (String) -> Boolean) = table(
        days.flatMap { it.orEmpty().keys }.distinct().filter(wanted).map { p -> Row(p, days.map { d -> d?.let { it[p]?.sum() ?: 0 } }) }.filter { it.total >= 30_000 },
    )

    /** The same tables for pauses. */
    fun pauses(events: List<PauseEvent>, days: List<LocalDate>, day: LocalDate?) = table(
        events.groupBy { it.pkg }.map { (p, all) ->
            Row(p, if (day != null) Part.entries.map { t -> all.count { it.day == day && it.part == t }.toLong() } else days.map { d -> all.count { it.day == d }.toLong() })
        },
    )

    fun sum(day: DayUse?, wanted: (String) -> Boolean): Long? = day?.filterKeys(wanted)?.values?.sumOf { it.sum() }

    /** An average of the days that are known and over; null when there is none. */
    fun usual(before: List<Long?>): Long? = before.filterNotNull().takeIf { it.isNotEmpty() }?.average()?.toLong()

    fun outcomes(events: List<PauseEvent>) = Outcome.entries.map { o -> o to events.count { it.outcome == o } }
}
