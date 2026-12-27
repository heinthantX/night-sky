package app.nightsky.core

import app.nightsky.core.NotifyMode.*
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class QuietTest {
    // 2026-12-25 is a Friday.
    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, day, h, m)
    private val night = QuietTime("1", "Night", setOf(DayOfWeek.FRIDAY), LocalTime.of(22, 0), LocalTime.of(7, 0), BLOCK, SILENT)
    private val work = QuietTime("2", "Work", setOf(DayOfWeek.FRIDAY), LocalTime.of(9, 0), LocalTime.of(17, 0), IN_APP, RING)

    @Test fun nightBelongsToTheDayItStartsOn() {
        assertTrue(night.isActive(at(25, 22))); assertTrue(night.isActive(at(26, 6, 59)))
        assertFalse(night.isActive(at(26, 7))); assertFalse(night.isActive(at(25, 6))); assertFalse(night.isActive(at(26, 22)))
        assertFalse(night.copy(on = false).isActive(at(25, 23)))
    }

    @Test fun daytime() { assertTrue(work.isActive(at(25, 9))); assertFalse(work.isActive(at(25, 17))) }

    @Test fun stricterWinsAndAlwaysIgnoresSchedules() {
        val all = listOf(night, work)
        assertEquals(ALWAYS, Quiet.decide(ALWAYS, true, all, at(25, 23)))
        assertEquals(BLOCK, Quiet.decide(SILENT, true, all, at(25, 23)))
        assertEquals(SILENT, Quiet.decide(RING, false, all, at(25, 23)))
        assertEquals(BLOCK, Quiet.decide(BLOCK, false, all, at(25, 23)))
        assertEquals(RING, Quiet.decide(RING, true, all, at(25, 20)))
    }

    @Test fun savedAndReadBack() {
        assertEquals(listOf(night, work), Quiet.decode(Quiet.encode(listOf(night, work))))
        assertEquals(listOf(work), Quiet.decode("broken|line\n" + Quiet.encode(listOf(work))))
        assertEquals(emptyList<QuietTime>(), Quiet.decode(""))
    }

    @Test fun defaults() {
        val s = Settings(FakeKv())
        assertFalse(s.manageNotifications)
        assertEquals(ALWAYS, s.notifyMode("com.whatsapp", false)); assertEquals(DIGEST, s.notifyMode("com.instagram.android", true))
        s.setNotify("com.whatsapp", IN_APP); assertEquals(IN_APP, s.notifyMode("com.whatsapp", false))
        s.setNotify("com.whatsapp", null); assertEquals(ALWAYS, s.notifyMode("com.whatsapp", false))
    }
}
