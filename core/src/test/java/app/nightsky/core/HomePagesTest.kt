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

    @Test fun movingAndDeadLinks() {
        assertEquals(listOf("y", "x"), HomePages.moveUp(page.apps, 1)); assertEquals(page.apps, HomePages.moveUp(page.apps, 0))
        val app = Link(Link.Kind.APP, "x")
        assertEquals(listOf(app, Link(Link.Kind.PAGE, "a")), HomePages.alive(listOf(app, Link(Link.Kind.PAGE, "gone"), Link(Link.Kind.PAGE, "a")), listOf(page)))
    }
}
