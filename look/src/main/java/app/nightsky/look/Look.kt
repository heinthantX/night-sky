package app.nightsky.look

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle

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
