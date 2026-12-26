package app.nightsky.look

import android.graphics.Bitmap
import android.graphics.Canvas

/** A round dot character for an app; asleep ones close their eyes, dim and get a red z. */
object AppIcon {
    /** Everything is laid out in the preview's 58 px circle. */
    internal const val UNIT = 58f
    private const val CIRCLE = 0xFF1A1A1A.toInt()
    private const val BADGE = 0xFF000000.toInt()
    private const val AWAKE = 0xFFFFFFFF.toInt()
    private const val ASLEEP = 0xFFC9C9C9.toInt()
    private const val DIM = 0xFF6B6B6B.toInt()
    private const val RED = 0xFFFF3B30.toInt()

    internal data class Dot(val x: Float, val y: Float, val r: Float, val color: Int)

    internal fun dots(name: String, asleep: Boolean): List<Dot> = buildList {
        add(Dot(UNIT / 2, UNIT / 2, UNIT / 2, CIRCLE))
        val p = 40f / IconData.SIDE
        IconData.rows(name).forEachIndexed { y, row ->
            row.forEachIndexed { x, k ->
                val color = when (k) {
                    '1' -> if (asleep) ASLEEP else AWAKE
                    'o' -> if (asleep) ASLEEP else null
                    'c' -> if (asleep) null else AWAKE
                    '3' -> DIM
                    else -> null
                }
                if (color != null) add(Dot(9 + (x + .5f) * p, 9 + (y + .5f) * p, p * .44f, color))
            }
        }
        if (asleep) addAll(badge)
    }

    /** The red z of a sleeping app; other icon packs get the same one. */
    private val badge: List<Dot> = buildList {
        add(Dot(46.5f, 11.5f, 11.5f, BADGE))
        val z = 13f / DotGlyph.ZZZ.size
        DotGlyph.ZZZ.forEachIndexed { y, row ->
            row.forEachIndexed { x, k -> if (k == '1') add(Dot(40 + (x + .5f) * z, 5 + (y + .5f) * z, z * .44f, RED)) }
        }
    }

    /** Draws at 0,0 with diameter [size]. */
    fun draw(c: Canvas, size: Float, pkg: String, label: String, asleep: Boolean) =
        paint(c, size, dots(IconData.nameFor(pkg, label), asleep))

    internal fun drawBadge(c: Canvas, size: Float) = paint(c, size, badge)

    private fun paint(c: Canvas, size: Float, dots: List<Dot>) {
        val s = size / UNIT
        val paint = Paints.get()
        for (d in dots) {
            paint.color = d.color
            c.drawCircle(d.x * s, d.y * s, d.r * s, paint)
        }
    }

    fun bitmap(sizePx: Int, pkg: String, label: String, asleep: Boolean): Bitmap {
        val px = sizePx.coerceAtLeast(1)
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), px.toFloat(), pkg, label, asleep) }
    }
}
