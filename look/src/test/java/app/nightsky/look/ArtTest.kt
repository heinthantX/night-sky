package app.nightsky.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtTest {
    @Test fun digitsAreSevenRowsWithAGapBetweenThem() {
        assertEquals(listOf("..1..", ".11..", "..1..", "..1..", "..1..", "..1..", ".111."), DotGlyph.digits(1))
        assertEquals(List(7) { 11 }, DotGlyph.digits(42).map { it.length })
        assertTrue(DotGlyph.digits(42).all { it[5] == '.' })
        assertEquals(DotGlyph.digits(0), DotGlyph.digits(-3))
    }

    @Test fun progressFillsDotsInOrder() {
        val rows = listOf("11.", ".11")
        assertEquals(0, DotGlyph.filled(rows, 0f))
        assertEquals(1, DotGlyph.filled(rows, .1f))
        assertEquals(2, DotGlyph.filled(rows, .5f))
        assertEquals(4, DotGlyph.filled(rows, 2f))
    }

    @Test fun everyCharacterIsThirteenSquare() {
        assertTrue(IconData.characters.size >= 26)
        IconData.characters.forEach { (name, rows) ->
            assertEquals(name, 13, rows.size)
            assertTrue(name, rows.all { r -> r.length == 13 && r.all { it in ".13oc" } })
        }
        assertEquals(36, IconData.glyphs.size)
        assertTrue(IconData.glyphs.values.all { it.length == 35 })
    }

    @Test fun appsGetTheirCharacterOrTheirFirstLetter() {
        assertEquals("camera", IconData.nameFor("com.nothing.camera", "Camera"))
        assertEquals("letter_z", IconData.nameFor("com.example.unknown", "zen"))
        assertEquals("letter_u", IconData.nameFor("com.example.unknown", "\u1019\u103c"))
        assertEquals("face", IconData.nameFor("x.\u0e01", "\u0e01"))
    }

    @Test fun aLetterIsCutOutOfTheDisc() {
        val disc = IconData.rows("disc")
        val l = IconData.rows("letter_l")
        assertEquals('1', disc[3][4])
        assertEquals('.', l[3][4])
        assertEquals('1', l[3][8])
        assertEquals("....", l[9].substring(4, 8).replace("1", ""))
    }

    @Test fun sleepingClosesTheEyesAndAddsARedZ() {
        for (name in IconData.characters.keys) {
            val awake = AppIcon.dots(name, false)
            val asleep = AppIcon.dots(name, true)
            val red = 0xFFFF3B30.toInt()
            assertFalse(name, awake.any { it.color == red })
            assertEquals(name, DotGlyph.ZZZ.sumOf { r -> r.count { it == '1' } }, asleep.count { it.color == red })
            assertFalse(name, asleep.any { it.color == 0xFFFFFFFF.toInt() })
        }
        // Messages: an open eye is a hole two dots tall, a closed one a hole two dots wide.
        fun AppIcon.Dot.cell() = ((x - 9) / (40f / 13)).toInt() to ((y - 9) / (40f / 13)).toInt()
        val awake = AppIcon.dots("messages", false).drop(1).map { it.cell() }.toSet()
        val asleep = AppIcon.dots("messages", true).drop(1).map { it.cell() }.toSet()
        assertFalse(4 to 4 in awake)
        assertTrue(3 to 5 in awake)
        assertTrue(4 to 4 in asleep)
        assertFalse(3 to 5 in asleep)
    }

    @Test fun breathingIsFourSecondsInAndSixOut() {
        assertEquals(Breath(true, 0f, 60), breathAt(0))
        assertEquals(1f, breathAt(4_000).size, 0f)
        assertFalse(breathAt(4_000).inhale)
        assertEquals(.5f, breathAt(7_000).size, .001f)
        assertTrue(breathAt(10_000).inhale)
        assertEquals(1, breathAt(59_001).secondsLeft)
        assertEquals(0, breathAt(61_000).secondsLeft)
    }

    @Test fun widgetPicturesKeepTheirShapeAndStopAtSixHundred() {
        assertEquals(300 to 200, WidgetArt.size(150, 100, 2f))
        assertEquals(600 to 300, WidgetArt.size(400, 200, 3f))
        assertEquals(320 to 320, WidgetArt.size(0, 0, 2f))
    }

    @Test fun onlyALaterDayIsANewDay() {
        assertFalse(isNewDay(null, "2026-12-27"))
        assertFalse(isNewDay("2026-12-27", "2026-12-27"))
        assertTrue(isNewDay("2026-12-26", "2026-12-27"))
    }
}
