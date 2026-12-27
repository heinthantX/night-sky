package app.nightsky.core

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class FakeKv : Kv {
    val map = sortedMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(vararg pairs: Pair<String, String?>) = pairs.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
    override fun keys(prefix: String) = map.keys.filter { it.startsWith(prefix) }
}

class FakeClock(var time: LocalDateTime = LocalDateTime.of(2026, 12, 27, 15, 0)) : Clock {
    var ms = 1_000_000L
    var boots = 1
    override fun elapsed() = ms
    override fun boot() = boots
    override fun now() = time
    override fun epoch() = ms
    fun pass(seconds: Long) { ms += seconds * 1000; time = time.plusSeconds(seconds) }
}

class FakeLog : EventLog {
    val rows = linkedMapOf<String, PauseEvent>()
    override fun add(e: PauseEvent) = rows.putIfAbsent(e.id, e) == null
    override fun since(day: LocalDate) = rows.values.filter { it.day >= day }
    override fun moods() = rows.values.filter { it.outcome == Outcome.BACK }.map { it.mood!! }
    override fun clear() = rows.clear()
}

class GateTest {
    private val kv = FakeKv()
    private val clock = FakeClock()
    private val log = FakeLog()
    private fun gate() = Gate(kv, clock, log, Settings(kv)) { setOf("home") }
    private val gate = gate().also { it.settings.running = true; it.settings.allowed = setOf("chat") }

    @Test fun onlySleepingAppsPauseAndOnlyWhenStarted() {
        assertTrue(gate.shouldPause("tiktok"))
        assertFalse(gate.shouldPause("chat"))
        assertFalse(gate.shouldPause("home"))
        gate.settings.running = false
        assertFalse(gate.shouldPause("tiktok"))
    }

    @Test fun eachVisitWaitsLongerAndResetsAtFour() {
        clock.time = LocalDateTime.of(2026, 12, 27, 21, 0)
        val waits = (1..3).map { gate.begin("tiktok").also { p -> gate.turnBack(p, Mood.CALM) }.totalMs }
        assertEquals(listOf(10_000L, 20_000L, 30_000L), waits)
        clock.time = LocalDateTime.of(2026, 12, 28, 3, 59)
        assertEquals(4, gate.begin("tiktok").visit)
        clock.ms += 120_000; clock.time = LocalDateTime.of(2026, 12, 28, 4, 0)
        assertEquals(1, gate.begin("tiktok").visit)
    }

    @Test fun aPauseLeftForACallIsResumedNotCountedAgain() {
        val p = gate.begin("tiktok")
        gate.leave(p, 4_000)
        clock.pass(30)
        val again = gate().begin("tiktok")
        assertEquals(p.id, again.id); assertEquals(4_000L, again.remainingMs); assertEquals(1, again.visit)
        clock.pass(61)
        assertEquals(2, gate.begin("tiktok").visit)
    }

    @Test fun readingTheSameAppTwiceIsOnePause() = assertEquals(gate.begin("tiktok").id, gate.begin("tiktok").id)

    @Test fun goingInGivesAPassForThatAppOnlyUntilItEnds() {
        gate.goIn(gate.begin("tiktok"))
        assertFalse(gate.shouldPause("tiktok")); assertTrue(gate.shouldPause("youtube"))
        clock.pass(5 * 60 - 1); assertFalse(gate.shouldPause("tiktok"))
        clock.pass(1); assertTrue(gate.shouldPause("tiktok"))
    }

    @Test fun clockChangeKeepsThePassAndRebootEndsIt() {
        gate.goIn(gate.begin("tiktok"))
        clock.time = clock.time.plusYears(1)
        assertTrue(gate.hasPass("tiktok"))
        clock.boots++
        assertFalse(gate.hasPass("tiktok"))
    }

    @Test fun doubleTapWritesOneRow() {
        val p = gate.begin("tiktok")
        assertTrue(gate.turnBack(p, Mood.CALM)); assertFalse(gate.turnBack(p, Mood.HEAVY)); assertFalse(gate.goIn(p))
        assertEquals(1, log.rows.size); assertFalse(gate.hasPass("tiktok"))
    }

    @Test fun skipLimitCustomZeroAndUnlimited() {
        gate.settings.skipLimit = 1
        assertTrue(gate.skip(gate.begin("a"), Reason.BORED))
        assertFalse(gate.skip(gate.begin("b"), Reason.BORED)); assertFalse(gate.hasPass("b"))
        assertEquals(0, gate.skipsLeft())
        gate.settings.skipLimit = 37; assertEquals(36, gate.skipsLeft())
        gate.settings.skipLimit = 0; assertEquals(0, gate.skipsLeft())
        gate.settings.skipLimit = Rules.UNLIMITED
        assertNull(gate.skipsLeft())
        repeat(20) { assertTrue(gate.skip(gate.begin("app$it"), Reason.NEED)) }
        assertEquals(21, gate.week().count(Outcome.SKIPPED))
        clock.time = clock.time.plusDays(1); gate.settings.skipLimit = 2
        assertEquals(2, gate.skipsLeft())
    }

    @Test fun turningBackShufflesOnlyWhenAsked() {
        val before = gate.settings.picture
        gate.turnBack(gate.begin("a"), null); assertNotEquals(before, gate.settings.picture)
        gate.settings.shuffle = Shuffle.MANUAL
        val s = gate.settings.picture
        gate.turnBack(gate.begin("a"), null); assertEquals(s, gate.settings.picture)
        assertEquals(2, gate.turnedBackToday()); assertEquals(listOf(Mood.SOSO, Mood.SOSO), gate.constellation())
    }

    @Test fun shuffleTakesOnlyTickedPictures() {
        val s = gate.settings
        val koi = Picture(Scene.KOI); val moon = Picture(Scene.MOON)
        assertEquals(Scene.entries.map(::Picture).toSet(), s.shufflePictures)
        s.picture = koi; s.shufflePictures = setOf(koi, moon)
        s.shufflePicture(); assertEquals(moon, s.picture); s.shufflePicture(); assertEquals(koi, s.picture)
        s.shufflePictures = setOf(koi); s.shufflePicture(); assertEquals(koi, s.picture)
        s.shufflePictures = emptySet(); s.shufflePicture(); assertEquals(koi, s.picture)
    }

    @Test fun ownPicturesJoinAndLeave() {
        val s = gate.settings
        val a = Picture("own_1"); val b = Picture("own_2")
        s.picture = a; assertEquals("an unknown picture is not shown", Picture(Scene.AURORA), s.picture)
        s.addOwnPicture(a); assertEquals(a, s.picture); assertTrue("everything is ticked at first", a in s.shufflePictures)
        s.shufflePictures = setOf(Picture(Scene.KOI)); s.addOwnPicture(b); s.addOwnPicture(b)
        assertEquals(setOf(Picture(Scene.KOI), b), s.shufflePictures); assertEquals(listOf(a, b), s.ownPictures)
        assertNull(s.lockPicture); s.lockPicture = b; assertEquals(b, s.lockPicture); assertEquals(a, s.picture)
        s.removeOwnPicture(a); s.removeOwnPicture(b)
        assertEquals(Picture(Scene.AURORA), s.picture); assertNull(s.lockPicture); assertEquals(setOf(Picture(Scene.KOI)), s.shufflePictures)
    }

    @Test fun aDayIsCountedByOutcome() {
        gate.settings.shuffle = Shuffle.MANUAL
        gate.turnBack(gate.begin("a"), null); gate.turnBack(gate.begin("b"), null); gate.skip(gate.begin("c"), Reason.NEED)
        val w = gate.week(); val today = w.days.last()
        assertEquals(3, w.on(today).size); assertEquals(3, w.on(today, w.events[0].part).size); assertEquals(3, w.on(null).size)
        assertEquals(0, w.on(today.minusDays(1)).size)
    }

    @Test fun homeChoicesSurviveSaving() {
        val s = gate.settings
        assertNull(s.dockOrNull); s.dock = listOf("c", "a", "a", "b", "d", "e", "f"); assertEquals(listOf("c", "a", "b", "d", "e"), s.dock)
        s.dock = emptyList(); assertEquals(emptyList<String>(), s.dockOrNull)
        assertFalse(s.stillWallpaper); s.stillWallpaper = true; assertTrue(s.stillWallpaper)
        s.clockFace = ClockFace.WORDS; assertEquals(ClockFace.WORDS, s.clockFace)
        assertFalse(s.searchFirst); s.searchFirst = true; assertTrue(s.searchFirst)
        // Saved by 1.2: pages without a dock still read.
        kv.put("home_pages" to "home|Home|x,y"); assertEquals(listOf(HomePage("home", "Home", listOf("x", "y"))), s.homePages)
    }

    @Test fun deletingDataKeepsRules() {
        gate.turnBack(gate.begin("a"), null); gate.deleteData()
        assertEquals(0, gate.week().events.size); assertEquals(setOf("chat"), gate.settings.allowed)
    }
}

class RulesTest {
    @Test fun messagingNeverStartsAsleep() {
        assertFalse(Sleepy.byDefault("com.discord", 4, false)); assertTrue(Sleepy.byDefault("new.social", 4, false))
        assertTrue(Sleepy.byDefault("org.mozilla.firefox", -1, true)); assertFalse(Sleepy.byDefault("com.bank.example", -1, false))
    }

    @Test fun waitIsCapped() {
        assertEquals(300, Rules.waitSeconds(60, 60, 50, 30))
        assertEquals(300, Rules.waitSeconds(60, 60, Int.MAX_VALUE, 30))
        assertEquals(40, Rules.waitSeconds(10, 10, 1, 30))
    }

    @Test fun skipLimitInput() {
        assertEquals(0, Rules.parseSkipLimit("0")); assertEquals(37, Rules.parseSkipLimit(" 37 ")); assertEquals(999, Rules.parseSkipLimit("999"))
        listOf("", "-1", "1000", "2.5", "ten", "99999999999").forEach { assertNull(it, Rules.parseSkipLimit(it)) }
    }

    @Test fun code() {
        val c = Rules.newCode(); assertEquals(10, c.length)
        assertEquals(CodeState.TYPING, Rules.checkCode(c, c.take(4))); assertEquals(CodeState.DONE, Rules.checkCode(c, c.uppercase()))
        assertEquals(CodeState.WRONG, Rules.checkCode(c, "!")); assertNotEquals(c, Rules.newCode())
    }

    @Test fun everyHourHasAPart() {
        assertEquals(listOf(Part.NIGHT, Part.NIGHT, Part.MORNING, Part.MIDDAY, Part.AFTERNOON, Part.EVENING, Part.NIGHT), listOf(0, 3, 4, 10, 14, 18, 22).map(Rules::partOf))
    }

    private fun ev(n: Int, part: Part, r: Reason? = null) = List(n) { PauseEvent("$part$it$r", 0, LocalDate.of(2026, 12, 27), part, "a", Outcome.SKIPPED, null, r) }

    @Test fun tipNeedsEnoughDataAndAClearPeak() {
        assertNull(Rules.suggest(ev(9, Part.NIGHT)) { 0 })
        assertEquals(Suggestion(Part.NIGHT, 30, Reason.BORED), Rules.suggest(ev(8, Part.NIGHT, Reason.BORED) + ev(4, Part.MORNING)) { 0 })
        assertNull(Rules.suggest(ev(12, Part.NIGHT)) { 30 })
        assertNull(Rules.suggest(Part.entries.flatMap { ev(4, it) }) { 0 })
    }

    @Test fun constellationRestartsAfterTwelve() {
        assertEquals(12, Rules.constellation(List(12) { Mood.CALM }).size); assertEquals(1, Rules.constellation(List(13) { Mood.CALM }).size)
        assertEquals(0, Rules.constellation(emptyList()).size)
    }

    @Test fun eachDrawerWidgetHasItsOwnApps() {
        val s = Settings(FakeKv()); s.drawer = listOf("a", "b")
        assertNull(s.ownDrawer(7)); assertEquals(listOf("a", "b"), s.drawerOf(7))
        s.setDrawer(7, listOf("c", "a", "c")); s.setDrawerName(7, "  Work ")
        assertEquals(listOf("c", "a"), s.drawerOf(7)); assertEquals("Work", s.drawerName(7))
        assertEquals(listOf("a", "b"), s.drawer); assertEquals(listOf("a", "b"), s.drawerOf(8)); assertEquals("", s.drawerName(8))
        // The main list moves on alone; a widget without its own list follows it.
        s.setDrawer(0, listOf("d")); assertEquals(listOf("d"), s.drawerOf(8)); assertEquals(listOf("c", "a"), s.drawerOf(7))
        // An emptied widget stays empty instead of showing the main list.
        s.setDrawer(7, emptyList()); assertEquals(emptyList<String>(), s.drawerOf(7))
        s.shareDrawer(7); assertEquals(listOf("d"), s.drawerOf(7)); assertEquals("Work", s.drawerName(7))
        s.setDrawer(7, listOf("x")); s.forgetDrawer(7); assertNull(s.ownDrawer(7)); assertEquals("", s.drawerName(7))
        val rev = s.rev.value; s.forgetDrawer(7); s.setDrawerName(8, " "); s.setDrawerName(0, "No"); assertEquals(rev, s.rev.value); assertEquals("", s.drawerName(0))
        assertEquals(listOf("d"), s.drawer)
    }

    @Test fun theDrawerKeepsTheUsersOrder() {
        val kv = FakeKv().apply { put("drawer" to "a,b") }
        val s = Settings(kv)
        assertFalse(s.drawerOrdered); assertEquals(listOf("a", "b"), s.drawer)
        s.drawer = listOf("b", "a", "b")
        assertTrue(s.drawerOrdered); assertEquals(listOf("b", "a"), Settings(kv).drawer)
    }
}
