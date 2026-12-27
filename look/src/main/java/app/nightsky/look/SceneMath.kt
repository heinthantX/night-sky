package app.nightsky.look

import app.nightsky.core.Mood
import app.nightsky.core.Scene
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Line for line port of the SC table in docs/preview.html; SceneMathTest compares the two.
 * u is 0..1, v and h are in screen widths. Result is brightness, negative = red, 0 = empty cell.
 */
internal object SceneMath {
    const val MIN_VISIBLE = .04

    private val stars = doubleArrayOf(
        .12, .42, .2, .28, .34, .2, .5, .22, .64, .32, .74, .45, .84, .34, .9, .2, .82, .55, .62, .64, .4, .64, .22, .56,
    )
    private val boat = arrayOf("0001000", "0011000", "0111000", "0001000", "2222222", "0222220")

    fun alpha(a: Double, g: Double) = (a.pow(.8) * (.55 + .6 * g)).coerceIn(0.0, 1.0)

    fun argb(alpha: Double, rgb: Int) = ((alpha * 255 + .5).toInt() shl 24) or rgb

    private fun rnd(i: Double): Double {
        val x = sin(i * 127.1 + 3.7) * 43758.5453
        return x - floor(x)
    }

    private fun star(x: Int, y: Int, t: Double, k: Double) =
        if (rnd((x * 31 + y * 57).toDouble()) > k) .3 + .2 * sin(t * .3 + x + y) else 0.0

    private fun cell(v: Double, q: Double) = floor(v / q).toInt()

    fun value(
        scene: Scene, u: Double, v: Double, h: Double, x: Int, y: Int, t: Double, b: Double, moods: List<Mood>, q: Double,
    ): Double = when (scene) {
        Scene.STARS -> constellation(h, x, y, t, moods, q)
        Scene.MOON -> moon(u, v, h, x, y, t, b, moods.size, q)
        Scene.BOAT -> paperBoat(u, y, x, h, t, b, q)
        Scene.RAIN -> rain(v, h, x, t)
        Scene.PEAKS -> peaks(u, v, h, x, y, t, b, q)
        Scene.PLANET -> planet(u, v, h, x, y, t, b)
        // The colour pictures exist only as shaders; where one cannot run, the stars stand in.
        else -> constellation(h, x, y, t, moods, q)
    }

    private fun constellation(h: Double, x: Int, y: Int, t: Double, moods: List<Mood>, q: Double): Double {
        val s = minOf(.9, h * .75)
        val oy = if (h > 1.4) h * .46 else h * .08
        for (i in 0 until 12) {
            val far = abs(cell((stars[i * 2] - .5) * s + .5, q) - x) + abs(cell(stars[i * 2 + 1] * s + oy, q) - y)
            if (far > 1) continue
            val z = when (moods.getOrNull(i)) {
                Mood.HEAVY -> -.9
                Mood.SOSO -> .6
                Mood.CALM -> 1.0
                null -> .35
            }
            if (far == 0) return z
            // A lit star has four faint rays.
            if (i < moods.size) return z * .4
        }
        return star(x, y, t, .988)
    }

    private fun moon(u: Double, v: Double, h: Double, x: Int, y: Int, t: Double, b: Double, lit: Int, q: Double): Double {
        val r = .25 + .015 * b
        val cy = h * if (h > 1.8) .58 else .5
        val dx = (u - .5) / r
        val dy = (v - cy) / r
        if (hypot(dx, dy) > 1) {
            val a = t * .12
            val onOrbit = cell(.5 + .36 * cos(a), q) == x && cell(cy + .36 * sin(a), q) == y
            return if (onOrbit) -.9 else star(x, y, t, .994)
        }
        val e = sqrt(1 - dy * dy)
        val k = e * (1 - 2 * (minOf(lit, 12) / 12.0))
        return if (dx < k) 0.0 else .35 + .55 * ((dx - k) / 1.1).coerceIn(0.0, 1.0)
    }

    private fun wave(k: Int, u: Double, h: Double, t: Double, b: Double) =
        h * (.62 + k * .07) + .014 * sin(u * 6 + t * (.35 - k * .06) + k * 2) - b * .012

    private fun paperBoat(u: Double, y: Int, x: Int, h: Double, t: Double, b: Double, q: Double): Double {
        val bx = floor((.5 + .08 * sin(t * .08)) / q + .5).toInt()
        val by = cell(wave(0, bx * q, h, t, b), q)
        // Every cell of the drawing is two dots wide and high.
        when (boat.getOrNull(Math.floorDiv(y - by + 12, 2))?.getOrNull(Math.floorDiv(x - bx + 7, 2))) {
            '1' -> return .85
            '2' -> return -.8
        }
        for (k in 0 until 3) if (cell(wave(k, u, h, t, b), q) == y) return .6 - k * .13
        return 0.0
    }

    private fun rain(v: Double, h: Double, x: Int, t: Double): Double {
        if (rnd(x + 5.0) < .7) return 0.0
        val p = (t * (.07 + rnd(x.toDouble()) * .08) + rnd(x * 3.0) * 3) % (h + .3)
        val d = p - v
        if (d < 0 || d > .18) return 0.0
        val k = 1 - d / .18
        return .85 * k * k
    }

    private fun ridge(k: Double, a: Double, f: Double, u: Double, h: Double) =
        h * k - a * abs(sin(u * f + k * 9)) - a * .3 * sin(u * f * 2.7)

    private fun peaks(u: Double, v: Double, h: Double, x: Int, y: Int, t: Double, b: Double, q: Double): Double {
        val front = ridge(.8, .12, 4.0, u, h)
        val back = ridge(.7, .2, 3.0, u, h)
        val below = y - cell(front, q)
        if (below == 0) return .85
        if (v > front) return if (below < 5 && (x + y) % 2 == 0) .42 - below * .06 else 0.0
        if (y - cell(back, q) == 0) return .5
        if (v > back) return 0.0
        return if (hypot(u - .66, v - h * .5 + b * .015) < .085) -.75 else star(x, y, t, .994)
    }

    private fun planet(u: Double, v: Double, h: Double, x: Int, y: Int, t: Double, b: Double): Double {
        val r = .2 + .012 * b
        val dx = (u - .5) / r
        val dy = (v - h * if (h > 1.8) .57 else .5) / r
        val d = hypot(dx, dy)
        val a = -.4
        val rx = dx * cos(a) - dy * sin(a)
        val ry = dx * sin(a) + dy * cos(a)
        val e = hypot(rx / 1.9, ry / .45)
        if (abs(e - 1) < .085 && (ry > 0 || d > 1.1)) return .7
        if (d < 1) return (.5 - dx * .4 - dy * .4).coerceIn(.08, .9)
        return star(x, y, t, .993)
    }
}
