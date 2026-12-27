package app.nightsky.look

import app.nightsky.core.Mood
import app.nightsky.core.Scene
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneMathTest {
    /** scenes.txt holds what the JavaScript in docs/preview.html computes (tools/golden.mjs). */
    @Test fun everyCellMatchesThePreview() {
        val cases = javaClass.getResourceAsStream("/scenes.txt")!!.bufferedReader().readLines()
        assertEquals(Scene.entries.count { it.dots } * 3, cases.size)
        for (line in cases) {
            val f = line.split(';')
            val scene = Scene.valueOf(f[0])
            val cols = f[1].toInt()
            val h = f[2].toDouble()
            val moods = f[5].map { Mood.entries[it.digitToInt()] }
            val expected = f[6].split(' ').filter { it.isNotEmpty() }.associate {
                val (x, y, z) = it.split(',')
                (x.toInt() to y.toInt()) to z.toDouble()
            }
            assertTrue("$scene has no lit cells", expected.isNotEmpty())
            val q = 1.0 / cols
            for (y in 0 until ceil(h * cols).toInt()) for (x in 0 until cols) {
                val z = SceneMath.value(scene, (x + .5) * q, (y + .5) * q, h, x, y, f[3].toDouble(), f[4].toDouble(), moods, q)
                assertEquals("$scene $cols cell $x,$y", expected[x to y] ?: 0.0, z, 1e-7)
            }
        }
    }

    @Test fun alphaFollowsBrightnessAndStaysInRange() {
        assertEquals(.85, SceneMath.alpha(1.0, .5), 1e-9)
        assertEquals(1.0, SceneMath.alpha(1.0, 1.0), 0.0)
        assertEquals(0x80FF5A50.toInt(), SceneMath.argb(.5, 0xFF5A50))
    }
}
