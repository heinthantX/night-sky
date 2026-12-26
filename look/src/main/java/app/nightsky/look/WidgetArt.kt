package app.nightsky.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.nightsky.core.Mood
import app.nightsky.core.Scene
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

internal data class DrawerApp(val pkg: String, val label: String, val asleep: Boolean)

/** What the widgets show. [week] is turned back per day, today last. */
internal data class WidgetData(val week: List<Int>, val moods: List<Mood>, val drawer: List<DrawerApp>) {
    val today get() = week.lastOrNull() ?: 0

    companion object {
        /** Numbers for the widget picker. */
        val SAMPLE = WidgetData(
            listOf(3, 5, 2, 6, 4, 7, 3),
            listOf(Mood.CALM, Mood.SOSO, Mood.CALM, Mood.HEAVY, Mood.SOSO, Mood.CALM, Mood.CALM),
            listOf(
                DrawerApp("com.android.settings", "Settings", false),
                DrawerApp("com.google.android.apps.nbu.files", "Files", false),
                DrawerApp("com.google.android.calculator", "Calculator", false),
                DrawerApp("com.google.android.deskclock", "Clock", false),
            ),
        )
    }
}

internal object WidgetArt {
    const val MAX_PX = 600
    private const val FALLBACK_DP = 160
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val RED = 0xFFFF3B30.toInt()
    private const val OFF = 0xFF666666.toInt()
    private const val WEEK_OFF = 0xFF777777.toInt()

    /** The widget's size in pixels, scaled down so no side passes [MAX_PX]. */
    fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> {
        val w = (widthDp.takeIf { it > 0 } ?: FALLBACK_DP) * density
        val h = (heightDp.takeIf { it > 0 } ?: FALLBACK_DP) * density
        val scale = min(1f, MAX_PX / maxOf(w, h))
        return (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
    }

    /** Pictures are square, centred in whatever shape the widget has. */
    fun draw(context: Context, kind: SkyWidget, data: WidgetData, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        if (kind == SkyWidget.SKY) {
            DotArt.draw(c, width.toFloat(), height.toFloat(), Scene.STARS, 4f, .3f, data.moods, cols = 24, background = null)
            return bitmap
        }
        val w = min(width, height).toFloat()
        c.translate((width - w) / 2, (height - w) / 2)
        when (kind) {
            SkyWidget.COUNT -> count(c, w, data.today).also { label(context, c, w, R.string.look_turned_back) }
            SkyWidget.WEEK -> week(c, w, data.week).also { label(context, c, w, R.string.look_this_week) }
            SkyWidget.BREATHE -> {
                breathDots(c, w * .84f, w * .08f, w * .02f, .5f)
                label(context, c, w, R.string.look_breathe)
            }
            SkyWidget.DRAWER -> drawer(context, c, w, data.drawer)
            SkyWidget.SKY -> Unit
        }
        return bitmap
    }

    private fun label(context: Context, c: Canvas, w: Float, text: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE
            textAlign = Paint.Align.CENTER
            typeface = Look.fontLabel(context)
            textSize = w * .087f
        }
        c.drawText(context.getString(text), w / 2, w * .92f, paint)
    }

    private fun dot(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        val paint = Paints.get()
        paint.color = color
        c.drawCircle(x, y, r, paint)
    }

    private fun count(c: Canvas, w: Float, n: Int) {
        val rows = DotGlyph.digits(n)
        val columns = rows[0].length
        val p = min(w / 16, w / (columns + 2))
        val ox = (w - columns * p) / 2 + p / 2
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, k ->
                // The column between two digits stays empty.
                if (x % 6 != 5) dot(c, ox + x * p, w * 3 / 16 + y * p, p * if (k == '1') .43f else .12f, if (k == '1') WHITE else OFF)
            }
        }
    }

    private fun week(c: Canvas, w: Float, days: List<Int>) {
        val p = w / 10
        days.takeLast(7).forEachIndexed { i, v ->
            for (j in 0 until 7) {
                val on = j < v
                val color = if (!on) WEEK_OFF else if (i == 6) RED else WHITE
                dot(c, p * (2 + i), p * (7.4f - j), p * if (on) .36f else .11f, color)
            }
        }
    }

    /** The 17x17 breathing circle; [breath] 0..1 grows the bright middle. Also used by BreatheActivity. */
    fun breathDots(c: Canvas, size: Float, left: Float, top: Float, breath: Float) {
        val p = size / 17
        for (y in 0 until 17) for (x in 0 until 17) {
            val d = hypot(x - 8f, y - 8f)
            if (d >= 7.6f) continue
            val lit = d < 2.5f + breath * 4
            dot(c, left + (x + .5f) * p, top + (y + .5f) * p, p * if (lit) .38f else .12f, if (lit) WHITE else OFF)
        }
    }

    private fun drawer(context: Context, c: Canvas, w: Float, apps: List<DrawerApp>) {
        val icon = w * .38f
        apps.take(4).forEachIndexed { i, app ->
            c.save()
            c.translate(w * .09f + (i % 2) * w * .44f, w * .09f + (i / 2) * w * .44f)
            // A darker circle would vanish on the widget background, so it gets a lighter ring.
            dot(c, icon / 2, icon / 2, icon / 2 + w * .008f, 0xFF2A2A2A.toInt())
            c.drawBitmap(Icons.bitmap(context, icon.roundToInt(), app.pkg, app.label, app.asleep), 0f, 0f, null)
            c.restore()
        }
    }
}
