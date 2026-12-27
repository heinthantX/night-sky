package app.nightsky.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/** What the user chose for one photo or countdown widget, kept by Android's id of the widget. */
object WidgetNotes {
    private const val SIDE = 900
    private fun prefs(c: Context) = c.getSharedPreferences("widget_notes", Context.MODE_PRIVATE)
    private fun file(c: Context, id: Int) = File(File(c.filesDir, "widget_photos"), "$id.jpg")

    fun countdown(c: Context, id: Int): Countdown? = prefs(c).getString("day_$id", null)?.let(Countdown::decode)
    fun save(c: Context, id: Int, day: Countdown) = prefs(c).edit().putString("day_$id", day.encode()).apply()

    fun dots(c: Context, id: Int) = prefs(c).getBoolean("dots_$id", true)
    fun photo(c: Context, id: Int): Bitmap? = BitmapFactory.decodeFile(file(c, id).path)

    /** Keeps a small copy of the photo, so nothing has to be read from the gallery later. Slow; throws when it is no picture. */
    fun save(c: Context, id: Int, uri: Uri?, dots: Boolean) {
        if (uri != null) {
            val b = OwnPictures.load(c, uri)
            val by = min(1f, SIDE.toFloat() / max(b.width, b.height))
            val small = Bitmap.createScaledBitmap(b, max(1, (b.width * by).toInt()), max(1, (b.height * by).toInt()), true)
            val target = file(c, id).apply { parentFile?.mkdirs() }
            val part = File(target.path + ".part")
            part.outputStream().use { if (!small.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("cannot save it") }
            if (!part.renameTo(target)) throw IOException("cannot save it")
        }
        prefs(c).edit().putBoolean("dots_$id", dots).apply()
    }

    /** A picture of the photo as the widget will show it. */
    fun preview(c: Context, photo: Bitmap, dots: Boolean, px: Int): Bitmap = WidgetArt.draw(c, SkyWidget.PHOTO, WidgetData.SAMPLE.copy(photo = photo, dots = dots), px, px)

    fun forget(c: Context, id: Int) {
        file(c, id).delete()
        prefs(c).edit().remove("day_$id").remove("dots_$id").apply()
    }
}
