package app.nightsky.look

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.nightsky.core.Mood
import app.nightsky.core.Scene
import kotlin.math.ceil

/** Antialiased fill paint, one per thread: the wallpaper and widgets draw on different threads. */
internal object Paints {
    private val local = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }
    fun get(): Paint = local.get()!!
}

/** The dot wallpaper of docs/preview.html. [moods] are the lit dots. */
object DotArt {
    /** How large the picture is when the lungs are [full], 0 to 1: it grows with "in" and settles with "out". */
    fun breathZoom(full: Float) = 0.8f + 0.42f * full.coerceIn(0f, 1f)

    private const val SOFT_RED = 0xFF5A50

    fun draw(
        c: Canvas, w: Float, h: Float, scene: Scene, t: Float, breath: Float, moods: List<Mood>,
        glow: Int = 100, cols: Int = 44, background: Int? = Color.BLACK, zoom: Float = 1f,
    ) {
        if (w <= 0f || h <= 0f || cols <= 0) return
        val paint = Paints.get()
        if (background != null) {
            paint.color = background
            c.drawRect(0f, 0f, w, h, paint)
        }
        val p = w / cols
        val rows = ceil(h / p).toInt()
        val q = 1.0 / cols
        val ratio = h.toDouble() / w
        val g = glow / 100.0
        for (y in 0 until rows) for (x in 0 until cols) {
            // The dots stay on their grid and only the picture grows, so it looks like a dot display breathing.
            val u = .5 + ((x + .5) * q - .5) / zoom
            val v = ratio / 2 + ((y + .5) * q - ratio / 2) / zoom
            val z = SceneMath.value(scene, u, v, ratio, x, y, t.toDouble(), breath.toDouble(), moods, q)
            val a = if (z < 0) -z else z
            if (a < SceneMath.MIN_VISIBLE) continue
            paint.color = SceneMath.argb(SceneMath.alpha(a, g), if (z < 0) SOFT_RED else 0xFFFFFF)
            c.drawCircle((x + .5f) * p, (y + .5f) * p, p * (.2 + (.1 + .16 * g) * a).toFloat(), paint)
        }
    }
}
