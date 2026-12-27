package app.nightsky.look

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetArtTest {
    private val day = LocalDate.of(2027, 1, 20)
    private val since = LocalDate.of(2027, 1, 10)

    @Test fun theMoonFillsFromNewToFull() {
        fun lit(phase: Float) = (-9..9).sumOf { y -> (-9..9).count { x -> (WidgetArt.moon(x / 9f, y / 9f, phase) ?: 0f) > 0 } }
        val all = (0..WidgetArt.FULL_MOON).map { lit(it / WidgetArt.FULL_MOON.toFloat()) }
        assertEquals(all.sorted(), all); assertEquals(0, all[0]); assertTrue(all.zipWithNext().all { (a, b) -> b > a })
        assertNull(WidgetArt.moon(1f, 1f, 1f))
    }

    @Test fun theRingClosesOnTheDay() {
        val c = Countdown("Trip", day, since)
        assertEquals(10, c.left(since)); assertEquals(0f, c.done(since), 0f)
        assertEquals(.5f, c.done(since.plusDays(5)), 0f); assertEquals(1f, c.done(day), 0f)
        assertEquals(-3, c.left(day.plusDays(3))); assertEquals(1f, c.done(day.plusDays(3)), 0f)
        assertEquals(1f, Countdown("Today", since, since).done(since), 0f)
    }

    @Test fun aNameMayHoldTheSeparator() {
        val c = Countdown("a|b", day, since)
        assertEquals(c, Countdown.decode(c.encode())); assertNull(Countdown.decode("nonsense")); assertNull(Countdown.decode("2027-13-40|2027-01-01|x"))
    }

    @Test fun theDrawerFillsItsPlaces() {
        assertEquals(6 to 1, WidgetArt.grid(365, 83, 9)); assertEquals(3 to 3, WidgetArt.grid(177, 177, 9))
        assertEquals(2 to 2, WidgetArt.grid(177, 177, 3)); assertEquals(3 to 1, WidgetArt.grid(365, 83, 2))
        assertEquals(1 to 1, WidgetArt.grid(83, 83, 9)); assertEquals(1 to 1, WidgetArt.grid(365, 365, 0))
    }

    @Test fun dullPhotosUseTheWholeRange() {
        val t = Tones.spread(List(100) { .4f + it * .001f })
        assertEquals(0f, t.first(), 0f); assertEquals(1f, t.last(), 0f)
        assertEquals(listOf(.5f, .5f), Tones.spread(listOf(.5f, .5f))); assertEquals(emptyList<Float>(), Tones.spread(emptyList()))
    }
}
