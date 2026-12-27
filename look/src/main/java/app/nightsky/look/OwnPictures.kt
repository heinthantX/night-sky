package app.nightsky.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import app.nightsky.core.Picture
import com.caverock.androidsvg.SVG
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How the user placed a picture on the screen: 1 fills it; the shift is a share of the screen's width and height. */
data class Placing(val zoom: Float = 1f, val dx: Float = 0f, val dy: Float = 0f)

/** Photos and SVG drawings the user added. Each is kept as one file of the size of the screen. */
object OwnPictures {
    private const val MAX_SIDE = 2600
    private const val MAX_SVG_BYTES = 8 * 1024 * 1024
    const val MAX_ZOOM = 6f

    fun file(c: Context, p: Picture) = File(File(c.filesDir, "pictures"), p.key + ".jpg")

    /** Reads a photo, or an SVG when it is not a photo. Slow; throws when it is neither. */
    fun load(c: Context, uri: Uri): Bitmap {
        val photo = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val by = min(1f, MAX_SIDE / max(info.size.width, info.size.height).toFloat())
                d.setTargetSize(max(1, (info.size.width * by).toInt()), max(1, (info.size.height * by).toInt()))
            }
        }
        return photo.getOrNull()?.let(::onGround) ?: onGround(svg(c, uri))
    }

    private fun svg(c: Context, uri: Uri): Bitmap {
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_SVG_BYTES + 1) } ?: throw IOException("cannot open it")
        if (bytes.size > MAX_SVG_BYTES) throw IOException("the drawing is too large")
        val svg = SVG.getFromInputStream(ByteArrayInputStream(bytes))
        if (svg.documentViewBox == null && svg.documentWidth > 0 && svg.documentHeight > 0) svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
        val ratio = svg.documentViewBox?.let { it.width() / it.height() }?.takeIf { it > 0 && it.isFinite() } ?: 1f
        val (w, h) = size(ratio)
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { svg.renderToCanvas(Canvas(it)) }
    }

    /** The largest size of this shape, however long or thin the drawing is. */
    internal fun size(ratio: Float): Pair<Int, Int> =
        if (ratio >= 1) MAX_SIDE to max(1, (MAX_SIDE / ratio).toInt()) else max(1, (MAX_SIDE * ratio).toInt()) to MAX_SIDE

    /** See-through parts get a ground the drawing can be seen on: light behind dark lines, else black. */
    private fun onGround(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val small = Bitmap.createScaledBitmap(b, 24, 24, true)
        val dark = isDark(IntArray(24 * 24).also { small.getPixels(it, 0, 24, 0, 0, 24, 24) })
        return Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply { drawColor(if (dark) 0xFFEFE9DD.toInt() else Color.BLACK); drawBitmap(b, 0f, 0f, null) }
        }
    }

    /** Whether what is drawn is mostly dark; see-through points do not count. */
    internal fun isDark(points: IntArray): Boolean {
        var light = 0.0
        var seen = 0.0
        for (p in points) {
            val a = (p ushr 24) / 255.0
            light += a * (.299 * (p shr 16 and 255) + .587 * (p shr 8 and 255) + .114 * (p and 255)) / 255
            seen += a
        }
        return seen > 0 && light / seen < .4
    }

    /** The zoom at which all of the picture is on the screen. */
    fun wholeZoom(b: Bitmap, w: Float, h: Float) = min(w / b.width, h / b.height) / max(w / b.width, h / b.height)

    /** Keeps the picture on the screen: an edge never comes further in than it has to. */
    fun hold(p: Placing, b: Bitmap, w: Float, h: Float): Placing = hold(p, b.width.toFloat(), b.height.toFloat(), w, h)

    internal fun hold(p: Placing, bw: Float, bh: Float, w: Float, h: Float): Placing {
        val cover = max(w / bw, h / bh)
        val zoom = p.zoom.coerceIn(min(w / bw, h / bh) / cover, MAX_ZOOM)
        val freeX = max(0f, bw * cover * zoom / w - 1) / 2
        val freeY = max(0f, bh * cover * zoom / h - 1) / 2
        // Adding 0 turns -0 into 0, so equal places stay equal.
        return Placing(zoom, p.dx.coerceIn(-freeX, freeX) + 0f, p.dy.coerceIn(-freeY, freeY) + 0f)
    }

    /** What fills the space around a picture that does not cover the screen: its own ground when that is plain, else its colours, blurred. */
    fun around(b: Bitmap): Bitmap {
        val small = Bitmap.createScaledBitmap(b, 48, 48, true)
        val all = IntArray(48 * 48).also { small.getPixels(it, 0, 48, 0, 0, 48, 48) }
        val edge = plain(all.filterIndexed { i, _ -> i < 48 || i >= 47 * 48 || i % 48 == 0 || i % 48 == 47 })
        if (edge != null) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(edge) }
        // In steps, since one large step shows as stairs.
        return listOf(5 to 9, 45 to 81, 405 to 729).fold(small) { it, (w, h) -> Bitmap.createScaledBitmap(it, w, h, true) }
    }

    /** The one colour all points share, give or take a little, or null. */
    internal fun plain(points: List<Int>): Int? = points.firstOrNull()?.takeIf { a ->
        points.all { p -> listOf(0, 8, 16).all { abs((p shr it and 255) - (a shr it and 255)) <= 14 } }
    }

    fun draw(c: Canvas, w: Float, h: Float, b: Bitmap, around: Bitmap, p: Placing) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        c.drawBitmap(around, Matrix().apply { setScale(w / around.width, h / around.height) }, paint)
        if (around.width > 1) c.drawColor(0x40000000)
        val by = max(w / b.width, h / b.height) * p.zoom
        c.drawBitmap(b, Matrix().apply {
            setScale(by, by)
            postTranslate((w - b.width * by) / 2 + p.dx * w, (h - b.height * by) / 2 + p.dy * h)
        }, paint)
    }

    /** Saves the placed picture and returns it. A crash halfway leaves only a ".part" file that nothing shows. */
    fun save(c: Context, w: Int, h: Int, b: Bitmap, p: Placing): Picture {
        val picture = Picture("own_" + System.currentTimeMillis())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(out), w.toFloat(), h.toFloat(), b, around(b), p)
        val target = file(c, picture).apply { parentFile?.mkdirs() }
        val part = File(target.path + ".part")
        part.outputStream().use { if (!out.compress(Bitmap.CompressFormat.JPEG, 93, it)) throw IOException("cannot save it") }
        if (!part.renameTo(target)) throw IOException("cannot save it")
        return picture
    }

    fun delete(c: Context, p: Picture) { file(c, p).delete() }

    /** The picture, no larger than [w] needs. */
    internal fun read(c: Context, p: Picture, w: Int): Bitmap? {
        val path = file(c, p).path
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        o.inSampleSize = 1
        while (o.outWidth / (o.inSampleSize * 2) >= w) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(path, o)
    }
}
