package app.nightsky

import app.nightsky.core.Rules
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun neverPauseCoversFixedAndIconless() {
        val n = NeverPause(setOf("home"), setOf("home", "tube"))
        assertTrue("home" in n)
        assertTrue("service.without.icon" in n)
        assertFalse("tube" in n)
        assertTrue("tube" in NeverPause(emptySet(), emptySet()))
    }

    @Test fun lastResumedIsKeptBetweenPolls() {
        val events = listOf(UsageEv(1, Ev.RESUMED, "a"), UsageEv(2, Ev.RESUMED, "b"), UsageEv(3, Ev.PAUSED, "a"))
        assertEquals("b", Watching.lastResumed(events, "old"))
        assertEquals("old", Watching.lastResumed(emptyList(), "old"))
    }

    @Test fun pauseIsNotStartedTwice() {
        assertFalse(Watching.needsStart("a", "a", null, 0, 10_000))
        assertFalse(Watching.needsStart("a", null, "a", 9_500, 10_000))
        assertTrue(Watching.needsStart("a", null, "a", 1_000, 10_000))
        assertTrue(Watching.needsStart("b", "a", "a", 9_900, 10_000))
    }

    @Test fun usableTimeCountsOnlyOpenScreen() {
        val events = listOf(UsageEv(10, Ev.UNLOCKED), UsageEv(30, Ev.SCREEN_OFF), UsageEv(100, Ev.SCREEN_ON))
        assertEquals(40L, Watching.usableMs(events, 0, 120))
        assertEquals(0L, Watching.usableMs(emptyList(), 0, 120))
    }

    @Test fun foregroundTimeEndsAtPauseScreenOffOrNow() {
        val events = listOf(
            UsageEv(0, Ev.RESUMED, "a"), UsageEv(5, Ev.PAUSED, "a"), UsageEv(10, Ev.RESUMED, "b"),
            UsageEv(17, Ev.SCREEN_OFF), UsageEv(20, Ev.RESUMED, "a"),
        )
        assertEquals(mapOf("a" to 15L, "b" to 7L), Watching.foregroundMs(events, 30))
    }

    @Test fun baselineSurvivesStorage() {
        val times = mapOf("a.b" to 5L, "c" to 0L)
        assertEquals(times, Watching.decodeTimes(Watching.encodeTimes(times)))
        assertEquals(emptyMap<String, Long>(), Watching.decodeTimes(""))
    }

    @Test fun breathGoesUpFourSecondsAndDownSix() {
        assertEquals(0f, Breath.curve(0f), 0.001f)
        assertEquals(1.6f, Breath.curve(4f), 0.001f)
        assertEquals(0.8f, Breath.curve(7f), 0.001f)
        assertEquals(1f, Breath.full(4f), 0.001f)
        assertEquals(0f, Breath.curve(10f), 0.001f)
        assertTrue(Breath.isIn(13.9f))
        assertFalse(Breath.isIn(14f))
    }

    @Test fun skipHelpers() {
        assertEquals(1, Skipping.secondsLeft(1))
        assertEquals(0, Skipping.secondsLeft(-5))
        assertFalse(Skipping.isPaste("ab", "abc"))
        assertFalse(Skipping.isPaste("abc", "ab"))
        assertTrue(Skipping.isPaste("", "abcd"))
    }

    @Test fun onlyEasierRulesAreLooser() {
        assertTrue(Looser.shorterWait(10, 5))
        assertFalse(Looser.shorterWait(10, 10))
        assertFalse(Looser.shorterWait(5, 10))
        assertTrue(Looser.moreInside(5, 6))
        assertFalse(Looser.moreInside(5, 4))
        assertTrue(Looser.moreSkips(999, Rules.UNLIMITED))
        assertTrue(Looser.moreSkips(0, 1))
        assertFalse(Looser.moreSkips(Rules.UNLIMITED, 999))
        assertFalse(Looser.moreSkips(Rules.UNLIMITED, Rules.UNLIMITED))
        assertFalse(Looser.moreSkips(3, 2))
        assertTrue(Looser.switchedOff(true, false))
        assertFalse(Looser.switchedOff(false, true))
    }

    @Test fun oneWarningPerPassWhileInFront() {
        val w = PassWarning()
        assertEquals(PassWarning.Step(), w.on("a", 90_000, 5, 0))
        assertEquals(PassWarning.Step(show = "a"), w.on("a", 60_000, 5, 30_000))
        assertEquals(PassWarning.Step(), w.on("a", 59_600, 5, 30_401))
        assertEquals(PassWarning.Step(hide = true), w.on("home", 0, 5, 31_000))
        assertEquals(PassWarning.Step(), w.on("a", 50_000, 5, 40_000))
        assertEquals(PassWarning.Step(show = "a"), w.on("a", 60_000, 5, 400_000))
        assertEquals(PassWarning.Step(hide = true), w.on("a", 0, 5, 461_000))
        assertEquals(PassWarning.Step(), w.on("b", 50_000, 1, 500_000))
        assertEquals(PassWarning.Step(), w.on(null, 0, 5, 500_000))
    }

    @Test fun recapIsSundayEvening() {
        val sunday = LocalDate.of(2026, 12, 27)
        val seven = sunday.atTime(19, 0)
        assertEquals(seven, Recap.next(sunday.minusDays(3).atTime(8, 0), null))
        assertEquals(seven, Recap.next(sunday.atTime(18, 59), null))
        assertEquals(sunday.atTime(21, 0), Recap.next(sunday.atTime(21, 0), sunday.minusWeeks(1)))
        assertEquals(seven.plusWeeks(1), Recap.next(sunday.atTime(21, 0), sunday))
        assertEquals(seven.plusWeeks(1), Recap.next(sunday.plusDays(1).atTime(0, 5), null))
    }

    private val three = listOf(AppItem("a", "Alpha"), AppItem("b", "Beta"), AppItem("l", "Phone"))

    @Test fun searchAndFilterTogether() {
        fun shown(q: String, f: AppFilter) =
            AppLists.shown(three, q, f, isAwake = { it != "a" }, isNew = { it.pkg == "b" }).map { it.pkg }
        assertEquals(listOf("a", "b", "l"), shown("", AppFilter.ALL))
        assertEquals(listOf("a"), shown("", AppFilter.ASLEEP))
        assertEquals(listOf("b", "l"), shown("", AppFilter.AWAKE))
        assertEquals(listOf("b"), shown("", AppFilter.NEW))
        assertEquals(emptyList<String>(), shown("alp", AppFilter.AWAKE))
    }

    @Test fun batchNeverTouchesLockedApps() {
        val locked = setOf("l")
        assertEquals(setOf("gone", "a", "b"), Batch.selectAll(setOf("gone"), three, locked))
        assertTrue(Batch.wakes(setOf("b"), setOf("a", "b"), locked))
        assertFalse(Batch.wakes(setOf("a", "b"), setOf("a", "b", "l"), locked))
        assertFalse(Batch.wakes(emptySet(), emptySet(), locked))
        assertEquals(setOf("x", "a", "b"), Batch.apply(setOf("x"), listOf("a", "b", "l"), locked, awake = true))
        assertEquals(setOf("x", "l"), Batch.apply(setOf("x", "a", "l"), listOf("a", "l"), locked, awake = false))
    }

    @Test fun appLists() {
        val apps = listOf(AppItem("z", "Zed", installedAt = 500), AppItem("c", "Calculator"), AppItem("v", "Play Store"))
        assertEquals(setOf("c", "v"), AppLists.drawerDefault(apps))
        assertEquals(listOf("c"), AppLists.search(apps, " calc").map { it.pkg })
        assertEquals(listOf("z", "c", "v"), AppLists.asleepFirst(apps) { it == "z" }.map { it.pkg })
        assertTrue(AppLists.isNew(apps[0], 100, 600))
        assertFalse(AppLists.isNew(apps[0], 0, 600))
        assertFalse(AppLists.isNew(apps[1], 100, 600))
    }
}
