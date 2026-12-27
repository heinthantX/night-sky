package app.nightsky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomePagesTest {
    private val page = HomePage("a", "Main", listOf("x", "y"))

    @Test fun pagesSurviveSavingAndBadLines() {
        val odd = HomePage("b", "Chat|and\nmore", emptyList())
        assertEquals(listOf(page, odd.copy(name = "Chat and more")), HomePages.decode(HomePages.encode(listOf(page, odd)) + "\nbroken"))
    }

    @Test fun linksSurviveSaving() {
        val l = Link(Link.Kind.APP, "com.chat")
        assertEquals(l, Link.decode(l.encode())); assertNull(Link.decode("")); assertNull(Link.decode("APP:")); assertNull(Link.decode("X:y"))
    }

    @Test fun defaultsUseInstalledAppsOnce() {
        val p = HomePages.defaults(Triple("H", "M", "T"), listOf("dial", null, "gone", "com.whatsapp"), listOf("dial", "com.whatsapp", "com.viber.voip", "files"), setOf("files", "dial"))
        assertEquals(listOf(listOf("dial", "com.whatsapp"), listOf("com.viber.voip"), listOf("files")), p.map { it.apps })
        assertEquals(listOf("home"), HomePages.defaults(Triple("H", "M", "T"), emptyList(), emptyList(), emptySet()).map { it.id })
    }

    @Test fun aFullPageTakesNoMore() {
        val full = page.copy(apps = (1..HomePages.MAX_APPS).map { "p$it" })
        assertEquals(full, HomePages.toggle(full, "new")); assertEquals(7, HomePages.toggle(full, "p1").apps.size)
        assertEquals(listOf("x", "y", "z"), HomePages.toggle(page, "z").apps)
    }

    @Test fun aDraggedRowLandsWhereItIsDropped() {
        val h = listOf(100, 100, 40)
        assertEquals(listOf(0, 1, 2, 2), listOf(50f, 51f, 121f, 9999f).map { HomePages.dropIndex(h, 0, it) })
        assertEquals(listOf(2, 1, 0), listOf(-50f, -51f, -9999f).map { HomePages.dropIndex(h, 2, it) })
        assertEquals(1, HomePages.dropIndex(h, 1, 0f))
    }

    @Test fun shortcutsStartWithThePagesUntilTheUserHasAList() {
        assertEquals(listOf(Link(Link.Kind.PAGE, "a")), HomePages.shortcuts(null, listOf(page)))
        assertEquals(emptyList<Link>(), HomePages.shortcuts(emptyList(), listOf(page)))
    }

    @Test fun appShortcutsSurviveSavingWithAnyName() {
        val l = Link.shortcut("com.chat", "new/chat:1 é\n|x")
        assertEquals(l, Link.decode(l.encode())); assertEquals(1, l.encode().lines().size)
        assertEquals("com.chat", l.pkg); assertEquals("new/chat:1 é\n|x", l.shortcutId)
        assertNull(Link.decode("SHORTCUT:com.chat")); assertNull(Link.decode("SHORTCUT:/x")); assertNull(Link(Link.Kind.PAGE, "a").pkg)
        assertEquals(listOf(l), HomePages.alive(listOf(l), emptyList()))
    }

    @Test fun androidGetsTheFullPinListOfEveryTouchedApp() {
        val a = Link.shortcut("x", "1"); val b = Link.shortcut("x", "2"); val c = Link.shortcut("y", "1")
        assertEquals(mapOf("x" to listOf("1", "2")), Link.pins(listOf(a), listOf(a, b)))
        assertEquals(mapOf("x" to listOf("2"), "y" to emptyList()), Link.pins(listOf(a, b, c), listOf(b)))
        assertEquals(emptyMap<String, List<String>>(), Link.pins(listOf(Link(Link.Kind.APP, "x")), emptyList()))
    }

    @Test fun widgetsOfAPageSurviveSavingAndBadParts() {
        val slots = listOf(PageSlot(7, 120), PageSlot(9, 300))
        assertEquals(slots, PageSlot.decode(PageSlot.encode(slots) + ",x:1,7:200")); assertEquals(emptyList<PageSlot>(), PageSlot.decode(""))
        assertEquals(listOf(PageSlot(3, PageSlot.MAX_HEIGHT)), PageSlot.decode("3:9999"))
    }

    @Test fun aFullDockTakesNoMore() {
        val full = listOf("a", "b", "c", "d", "e")
        assertEquals(full, HomePages.toggleDock(full, "f")); assertEquals(listOf("a", "c", "d", "e"), HomePages.toggleDock(full, "b"))
        assertEquals(listOf("a", "b"), HomePages.toggleDock(listOf("a"), "b"))
    }

    @Test fun movingAndDeadLinks() {
        assertEquals(listOf("b", "c", "a"), HomePages.move(listOf("a", "b", "c"), 0, 2)); assertEquals(page.apps, HomePages.move(page.apps, 0, 9))
        val app = Link(Link.Kind.APP, "x")
        assertEquals(listOf(app, Link(Link.Kind.PAGE, "a")), HomePages.alive(listOf(app, Link(Link.Kind.PAGE, "gone"), Link(Link.Kind.PAGE, "a")), listOf(page)))
    }
}
