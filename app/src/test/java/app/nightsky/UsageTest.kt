package app.nightsky

import app.nightsky.core.Outcome
import app.nightsky.core.Part
import app.nightsky.core.PauseEvent
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageTest {
    private val day = LocalDate.of(2026, 12, 27)
    private val edges = Usage.edges(day, ZoneId.of("Asia/Yangon"))
    private val hour = 3_600_000L

    @Test fun theDayRunsFromFourToFour() {
        assertEquals(listOf(6L, 4L, 4L, 4L, 6L), edges.zipWithNext { a, b -> (b - a) / hour })
        // The night the clocks go forward is an hour shorter.
        assertEquals(23 * hour, Usage.edges(LocalDate.of(2026, 3, 28), ZoneId.of("Europe/Berlin")).let { it.last() - it.first() })
    }

    @Test fun aStretchAcrossAnEdgeCountsOnBothSides() {
        val s = listOf(Session("a", edges[1] - 10, edges[1] + 5), Session("b", edges[0], edges[5]))
        val use = Usage.perPart(s, edges)
        assertEquals(listOf(10L, 5L, 0L, 0L, 0L), use["a"]); assertEquals(24 * hour, use["b"]!!.sum())
    }

    @Test fun openedBeforeTheDayCountsFromItsStart() {
        val events = listOf(UsageEv(5, Ev.RESUMED, "a"), UsageEv(120, Ev.PAUSED, "a"), UsageEv(150, Ev.RESUMED, "b"))
        assertEquals(listOf(Session("a", 100, 120), Session("b", 150, 200)), Usage.sessions(events, 100, 200))
    }

    @Test fun theTableKeepsUnknownDaysApartFromEmptyOnes() {
        val m = 60_000L
        val t = Usage.minutes(listOf(null, emptyMap(), mapOf("a" to listOf(m, 0L, 0L, 2 * m, 0L), "b" to listOf(9 * m, 0L, 0L, 0L, 0L), "awake" to listOf(99 * m, 0, 0, 0, 0)))) { it != "awake" }
        assertEquals(listOf("b", "a"), t.rows.map { it.pkg }); assertEquals(listOf(null, 0L, 3 * m), t.rows[1].cells)
        assertEquals(listOf(null, 0L, 12 * m), t.columns); assertEquals("b" to 2, t.top!!.let { it.first.pkg to it.second })
        assertEquals(emptyList<Usage.Row>(), Usage.minutes(null as DayUse?) { true }.rows); assertNull(Usage.Table(emptyList()).top)
    }

    @Test fun pausesGoIntoTheSameTable() {
        fun e(id: String, d: LocalDate, p: Part, pkg: String) = PauseEvent(id, 0, d, p, pkg, Outcome.BACK)
        val all = listOf(e("1", day, Part.NIGHT, "a"), e("2", day, Part.NIGHT, "a"), e("3", day.minusDays(1), Part.MORNING, "b"))
        assertEquals(listOf(listOf<Long?>(0, 0, 0, 0, 2)), Usage.pauses(all, emptyList(), day).rows.map { it.cells })
        assertEquals(listOf(listOf<Long?>(0, 2), listOf<Long?>(1, 0)), Usage.pauses(all, listOf(day.minusDays(1), day), null).rows.map { it.cells })
    }

    @Test fun shortGapsAreOneVisit() {
        val s = listOf(Session("a", 0, 10), Session("a", 50_000, 60_000), Session("a", 130_000, 140_000))
        assertEquals(listOf(Session("a", 0, 60_000), Session("a", 130_000, 140_000)), Usage.visits(s)); assertEquals(emptyList<Session>(), Usage.visits(emptyList()))
    }

    @Test fun theUsualDayLeavesUnknownDaysOut() { assertEquals(20L, Usage.usual(listOf(null, 10, 30))); assertNull(Usage.usual(listOf(null))) }
}
