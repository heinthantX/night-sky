package app.nightsky.look

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import android.util.Log
import app.nightsky.core.Mood
import app.nightsky.core.Picture

enum class SkyWidget { COUNT, WEEK, SKY, BREATHE, DRAWER }

/** What the app module can ask of the look: widgets, wallpaper and fonts. */
object Look {
    private var title: Typeface? = null
    private var text: Typeface? = null
    private var label: Typeface? = null

    fun refreshWidgets(context: Context) = Widgets.refresh(context.applicationContext)

    /** Asks the launcher to place the widget; false when it cannot. */
    fun pin(context: Context, widget: SkyWidget): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(Widgets.provider(context, widget), null, null)
    }

    private fun wallpaper(context: Context) = ComponentName(context, SkyWallpaper::class.java)

    fun wallpaperIntent(context: Context): Intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, wallpaper(context))

    fun isWallpaperOn(context: Context): Boolean =
        WallpaperManager.getInstance(context).wallpaperInfo?.component == wallpaper(context)

    /** Whether the live wallpaper is behind the lock screen too, on its own or together with the home screen. */
    fun isOnLock(context: Context): Boolean {
        val m = WallpaperManager.getInstance(context)
        if (m.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0) return isWallpaperOn(context)
        return Build.VERSION.SDK_INT >= 34 && m.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component == wallpaper(context)
    }

    enum class OnLock { MOVES, STILL, SAME, FAILED }

    private fun notes(context: Context) = context.getSharedPreferences("look", Context.MODE_PRIVATE)

    /**
     * Brings the choice for the lock screen to it. With Night Sky as the wallpaper the live one serves both screens and
     * looks the choice up itself; otherwise the phone gets one still picture. [picture] null follows the home screen. Slow.
     */
    @SuppressLint("MissingPermission") // SET_WALLPAPER is in the manifest and granted at install.
    fun showOnLock(context: Context, w: Int, h: Int, picture: Picture?, moods: List<Mood>, glow: Int): OnLock = runCatching {
        val m = WallpaperManager.getInstance(context)
        val live = isWallpaperOn(context)
        if ((picture == null || live) && !isOnLock(context) && m.getWallpaperId(WallpaperManager.FLAG_LOCK) >= 0) m.clear(WallpaperManager.FLAG_LOCK)
        if (isOnLock(context)) return OnLock.MOVES
        if (picture == null) return OnLock.SAME
        val still = SkyArt.still(context, w, h, Frame(picture, SkyArt.STILL_SECONDS, moods = moods, glow = glow)) ?: return OnLock.FAILED
        val id = m.setBitmap(still, null, true, WallpaperManager.FLAG_LOCK)
        still.recycle()
        if (id <= 0) return OnLock.FAILED
        notes(context).edit().putInt("lock_id", id).apply()
        OnLock.STILL
    }.getOrElse { Log.w("NightSky", "lock screen picture", it); OnLock.FAILED }

    /** Takes a still picture of ours off the lock screen; a wallpaper set by anyone else since then stays. Slow. */
    fun takeOffLock(context: Context) {
        runCatching {
            val m = WallpaperManager.getInstance(context)
            val ours = notes(context).getInt("lock_id", -1)
            if (ours > 0 && m.getWallpaperId(WallpaperManager.FLAG_LOCK) == ours) m.clear(WallpaperManager.FLAG_LOCK)
        }.onFailure { Log.w("NightSky", "lock screen picture", it) }
    }

    fun fontTitle(context: Context): Typeface = title ?: font(context, R.font.doto, 900).also { title = it }

    fun fontText(context: Context): Typeface = text ?: font(context, R.font.familjen_grotesk, 400).also { text = it }

    internal fun fontLabel(context: Context): Typeface = label ?: font(context, R.font.familjen_grotesk, 600).also { label = it }

    /** Both fonts are variable files, so the weight has to be set on the axis. */
    private fun font(context: Context, id: Int, weight: Int): Typeface {
        val font = Font.Builder(context.resources, id).setFontVariationSettings("'wght' $weight").setWeight(weight).build()
        return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build())
            .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT))
            .build()
    }
}
