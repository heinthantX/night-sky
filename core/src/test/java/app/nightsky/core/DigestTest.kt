package app.nightsky.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestTest {
    private val times = Digest.START
    private fun at(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, day, h, m)

    @Test fun nextAndPreviousCrossTheDay() {
        assertEquals(at(27, 18, 0), Digest.next(times, at(27, 12, 30))); assertEquals(at(28, 12, 30), Digest.next(times, at(27, 18, 0)))
        assertEquals(at(27, 12, 30), Digest.previous(times, at(27, 12, 30))); assertEquals(at(26, 18, 0), Digest.previous(times, at(27, 9, 0)))
        assertNull(Digest.next(emptyList(), at(27, 9, 0)))
    }

    @Test fun onlyTheChosenDays() {
        val monday = listOf(DigestTime(LocalTime.of(9, 0), setOf(DayOfWeek.MONDAY)))
        assertEquals(at(28, 9, 0), Digest.next(monday, at(27, 9, 0))); assertEquals(LocalDateTime.of(2027, 1, 4, 9, 0), Digest.next(monday, at(28, 9, 0)))
        assertEquals(at(21, 9, 0), Digest.previous(monday, at(27, 9, 0)))
    }

    @Test fun aMissedTimeIsDueOnceAndASetBackClockIsNot() {
        assertTrue(Digest.isDue(times, last = at(26, 18, 5), now = at(27, 14, 0))); assertFalse(Digest.isDue(times, at(27, 12, 31), at(27, 14, 0)))
        assertFalse(Digest.isDue(times, last = at(27, 20, 0), now = at(27, 14, 0)))
    }

    @Test fun whatWaitsAndWhatShows() {
        assertEquals(Digest.Fate.SHOW, Digest.fate(NotifyMode.RING, false)); assertEquals(Digest.Fate.WAIT, Digest.fate(NotifyMode.DIGEST, false))
        assertEquals(Digest.Fate.SHOW, Digest.fate(NotifyMode.DIGEST, true)); assertEquals(Digest.Fate.WAIT, Digest.fate(NotifyMode.IN_APP, true))
    }

    @Test fun timesSurviveSavingAndBadParts() {
        val t = listOf(DigestTime(LocalTime.of(7, 5), setOf(DayOfWeek.SUNDAY)), DigestTime(LocalTime.of(20, 0)))
        assertEquals(t, Digest.decode(Digest.encode(t) + ";nonsense;25:00|1")); assertEquals(emptyList<DigestTime>(), Digest.decode(""))
    }

    @Test fun sleepingAppsWaitMessagesDoNot() {
        val s = Settings(FakeKv())
        assertEquals(NotifyMode.DIGEST, s.notifyMode("x", true)); assertEquals(NotifyMode.RING, s.notifyMode("x", false)); assertEquals(NotifyMode.ALWAYS, s.notifyMode("com.whatsapp", true))
        s.digestTimes = emptyList(); assertEquals(NotifyMode.SILENT, s.notifyMode("x", true))
        s.digestTimes = Digest.START; s.digestAsleep = false; assertEquals(NotifyMode.SILENT, s.notifyMode("x", true))
    }

    @Test fun anAppThatComesBackIsNotNew() {
        val first = NewApps.look(emptyMap(), mapOf("old" to 5L), before = setOf("gone"))
        assertEquals(emptySet<String>(), first.fresh)
        val then = NewApps.look(first.seen, mapOf("old" to 5L, "gone" to 900L, "new" to 1000L))
        assertEquals(setOf("new"), then.fresh)
        fun isNew(p: String, at: Long) = NewApps.isNew(then.seen[p], at, startedAt = 10, now = 2000)
        assertTrue(isNew("new", 1000)); assertFalse(isNew("gone", 900)); assertFalse(isNew("new", 1500))
        assertTrue(NewApps.look(then.seen, mapOf("new" to 1500L)).fresh.isEmpty())
    }

    @Test fun shortcutsAreCountedWhereverTheySit() {
        val a = Link.shortcut("x", "1"); val b = Link.shortcut("x", "2,|:3")
        assertEquals(listOf(a, b), HomePages.shortcutsInUse(listOf(a), listOf("com.app", b.entry), listOf(HomePage("p", "P", listOf(a.entry, "y")))))
        assertEquals(listOf(HomePage("p", "P", listOf(b.entry, "y"))), HomePages.decode(HomePages.encode(listOf(HomePage("p", "P", listOf(b.entry, "y"))))))
        assertEquals(Link(Link.Kind.APP, "com.app"), Link.ofEntry("com.app")); assertEquals(b, Link.ofEntry(b.entry))
    }
}
