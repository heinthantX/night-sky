package app.nightsky.look

import android.graphics.Canvas

/** Small dot pictures made of rows of '1' and '.'. */
object DotGlyph {
    val CLOSE = listOf("1...1", ".1.1.", "..1..", ".1.1.", "1...1")
    val FINGERPRINT = listOf(
        "...11111...", "..1.....1..", ".1..111..1.", "1..1...1..1", "1.1..1..1.1", "1.1.1.1.1.1",
        "1.1.1.1.1.1", "..1.1.1.1.1", ".1..1.1.1..", "...1..1..1.", "..1..1..1..",
    )
    val ZZZ = listOf("1111", "..1.", ".1..", "1111")
    private const val RED = 0xFFFF3B30.toInt()

    /** 5x7 digits with one empty column between them. Below zero shows 0. */
    fun digits(n: Int): List<String> {
        val bits = n.coerceAtLeast(0).toString().map { IconData.glyphs.getValue(it) }
        return List(7) { y ->
            bits.joinToString(".") { b -> b.substring(y * 5, y * 5 + 5).replace('0', '.') }
        }
    }

    /** How many dots, in reading order, take the progress colour (the preview's fill()). */
    internal fun filled(rows: List<String>, progress: Float): Int {
        val total = rows.sumOf { r -> r.count { it == '1' } }
        return (0 until total).count { it < progress * total }
    }

    /** [x], [y] is the top left corner and [size] the width of the whole picture. */
    fun draw(
        c: Canvas, rows: List<String>, x: Float, y: Float, size: Float, color: Int,
        progress: Float = 0f, progressColor: Int = RED,
    ) {
        val columns = rows.firstOrNull()?.length ?: return
        val p = size / columns
        val paint = Paints.get()
        var left = if (progress > 0f) filled(rows, progress) else 0
        for (row in rows.indices) for (col in rows[row].indices) {
            if (rows[row][col] != '1') continue
            paint.color = if (left-- > 0) progressColor else color
            c.drawCircle(x + (col + .5f) * p, y + (row + .5f) * p, p * .44f, paint)
        }
    }
}
