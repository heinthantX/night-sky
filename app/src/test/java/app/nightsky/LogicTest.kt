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
        assertEquals(listOf("c", "v"), AppLists.drawerDefault(apps))
        assertEquals(listOf("v", "z"), AppLists.inOrder(apps, listOf("v", "gone", "z")).map { it.pkg })
        assertEquals(listOf("z", "v", "gone"), AppLists.byName(apps, listOf("gone", "v", "z")))
        assertEquals(listOf("c"), AppLists.search(apps, " calc").map { it.pkg })
        assertEquals(listOf("z", "c", "v"), AppLists.asleepFirst(apps) { it == "z" }.map { it.pkg })
        val seen = mapOf("z" to 500L, "c" to 0L)
        assertTrue(AppLists.isNew(apps[0], seen, 100, 600)); assertFalse(AppLists.isNew(apps[0], seen, 0, 600)); assertFalse(AppLists.isNew(apps[1], seen, 100, 600))
        assertFalse(AppLists.isNew(apps[0], mapOf("z" to 200L), 100, 600))
    }

    @Test fun lettersComeOnlyFromTheAppsThatAreThere() {
        val labels = listOf("+plus", "1.1.1.1", "Calc", "Éclair", "camera", "\uFEFF", "Яндекс", "ไลน์")
        assertEquals(listOf("#", "C", "E", "Я", "ไ"), Letters.sections(labels.sortedBy { Letters.of(it) }).map { it.first }.sortedBy { listOf("#", "C", "E", "Я", "ไ").indexOf(it) })
        assertEquals(listOf("A" to 0, "B" to 2), Letters.sections(listOf("alpha", "Ant", "Bee", "book")))
        assertEquals(emptyList<Pair<String, Int>>(), Letters.sections(emptyList()))
    }

    @Test fun theRailShowsEveryLetterAndTheFingerSkipsEmptyOnes() {
        val rail = Letters.rail(listOf("1.1.1.1", "Bee", "book", "Fox", "Яндекс"))
        assertEquals("#ABCDEFGHIJKLMNOPQRSTUVWXYZЯ", rail.joinToString("") { it.first })
        assertEquals(listOf("#" to 0, "B" to 1, "F" to 3, "Я" to 4), rail.filter { it.second != null })
        fun at(letter: String) = rail[Letters.nearest(rail, rail.indexOfFirst { it.first == letter })].first
        // D is as close to B as to F; C is closer to B; Z leads to the letter after it.
        assertEquals(listOf("B", "B", "F", "F", "Я"), listOf("B", "C", "D", "G", "Z").map(::at))
        assertEquals('A', Letters.rail(listOf("Bee"))[0].first[0]); assertEquals(-1, Letters.nearest(Letters.rail(emptyList()), 3))
    }

    /** What the user scrolls to is what is marked, also between two letters. */
    @Test fun theLetterOfTheTopRowIsMarked() {
        val rail = Letters.rail(listOf("Bee", "book", "Fox", "Яндекс"))
        assertEquals(listOf("B", "B", "B", "F", "Я", "Я"), listOf(-3, 0, 1, 2, 3, 9).map { rail[Letters.at(rail, it)].first })
        assertEquals(-1, Letters.at(Letters.rail(emptyList()), 0))
    }

    @Test fun aPullDownCountsOnceAndOnlyFromTheTop() {
        val p = Pull(60f)
        assertFalse(p.move(0f, 40f)); assertTrue(p.move(0f, 40f)); assertFalse(p.move(0f, 400f)); assertFalse(p.end())
        // Scrolled back to the top in the same touch: nothing opens until the next pull.
        assertFalse(p.move(30f, 0f)); assertFalse(p.move(0f, 200f)); assertFalse(p.end())
        assertTrue(p.move(0f, 61f)); p.end()
        assertFalse(p.move(0f, 40f)); assertFalse(p.move(0f, -1f)); assertFalse(p.move(0f, 40f)); p.end()
    }

    @Test fun aPullUpCountsWhenTheFingerLifts() {
        val p = Pull(60f)
        p.move(-300f, 0f); p.move(0f, -61f); assertTrue(p.end()); assertFalse(p.end())
        p.move(0f, -61f); p.move(0f, 5f); assertFalse(p.end())
    }

    @Test fun newestInstallsComeFirst() {
        val zone = java.time.ZoneId.of("Asia/Bangkok"); val today = LocalDate.of(2026, 12, 30) // a Wednesday
        fun at(d: String) = java.time.LocalDateTime.parse(d).atZone(zone).toInstant().toEpochMilli()
        fun app(n: String, d: String?, phone: Boolean = false) = AppItem(n, n, installedAt = d?.let(::at) ?: 0, cameWithPhone = phone)
        val apps = listOf(
            app("clock", "2009-01-01T00:00", true), app("Files", "2026-12-30T08:00", true), app("unknown", null),
            app("sunday", "2026-12-27T23:59"), app("monday", "2026-12-28T00:00"), app("ahead", "2027-02-01T00:00"),
            app("b", "2026-10-05T10:00"), app("A", "2026-10-05T10:00"), app("old", "2025-10-05T10:00"),
        )
        fun groups(start: java.time.DayOfWeek) = AppLists.byDate(apps, today, zone, start).map { g -> Triple(g.since, g.month?.toString(), g.apps.map { it.pkg }) }
        assertEquals(
            listOf(
                Triple(Since.WEEK, null, listOf("ahead", "monday")), Triple(Since.MONTH, null, listOf("sunday")),
                Triple(Since.EARLIER, "2026-10", listOf("A", "b")), Triple(Since.EARLIER, "2025-10", listOf("old")),
                Triple(Since.PHONE, null, listOf("clock", "Files", "unknown")),
            ),
            groups(java.time.DayOfWeek.MONDAY),
        )
        assertEquals(listOf("ahead", "monday", "sunday"), groups(java.time.DayOfWeek.SUNDAY).first().third)
        assertEquals(emptyList<AppGroup>(), AppLists.byDate(emptyList(), today, zone, java.time.DayOfWeek.MONDAY))
    }
}
