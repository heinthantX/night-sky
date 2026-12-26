package app.nightsky.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackFilterTest {
    @Test fun componentNamesAreReadInBothForms() {
        assertEquals("a.b/a.b.Main", PackFilter.key("ComponentInfo{a.b/.Main}"))
        assertEquals("a.b/x.Main", PackFilter.key("ComponentInfo{a.b/x.Main}"))
        assertNull(PackFilter.key(":BROWSER")); assertNull(PackFilter.key("ComponentInfo{a.b}")); assertNull(PackFilter.key(null))
    }

    @Test fun theExactScreenWinsThenTheApp() {
        val f = PackFilter.of(linkedMapOf("a/One" to "first", "a/Two" to "second"))
        assertEquals("second", f.find("a", "Two")); assertEquals("first", f.find("a", "Changed")); assertEquals("first", f.find("a", null))
        assertNull(f.find("b", null))
    }
}
