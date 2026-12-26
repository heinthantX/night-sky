package app.nightsky.look

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import app.nightsky.core.NightSky
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** The icons Night Sky shows for apps, in the style the user chose. Sleeping apps look asleep in every style. */
object Icons {
    const val NIGHT = "night"
    const val NOTHING = "nothing"
    const val PHONE = "phone"

    data class Pack(val pkg: String, val label: String)

    private const val CIRCLE = 0xFF1A1A1A.toInt()
    private val packActions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
    private val ready = LruCache<String, Bitmap>(160)
    @Volatile private var loaded: LoadedPack? = null

    /** Icon packs from other makers that are installed now. */
    fun packs(c: Context): List<Pack> = packActions
        .flatMap { c.packageManager.queryIntentActivities(Intent(it), PackageManager.ResolveInfoFlags.of(0)) }
        .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }.filter { it.packageName != c.packageName }
        .map { Pack(it.packageName, it.loadLabel(c.packageManager).toString()) }.sortedBy { it.label.lowercase() }

    /** True when the picture takes no time: the characters are only dots. */
    fun isInstant(c: Context) = style(c) == NIGHT

    private fun style(c: Context) = NightSky.gate(c).settings.iconStyle

    /** Can read other packages, so call it off the main thread unless [isInstant]. */
    fun bitmap(c: Context, sizePx: Int, pkg: String, label: String, asleep: Boolean): Bitmap {
        val style = style(c)
        if (style == NIGHT) return AppIcon.bitmap(sizePx, pkg, label, asleep)
        val key = "$style|$pkg|$asleep|$sizePx"
        ready[key]?.let { return it }
        // A page, a removed app or a broken pack falls back to the character.
        val made = runCatching { render(c, style, sizePx.coerceAtLeast(1), pkg, asleep) }.getOrNull() ?: return AppIcon.bitmap(sizePx, pkg, label, asleep)
        ready.put(key, made)
        return made
    }

    private fun render(c: Context, style: String, px: Int, pkg: String, asleep: Boolean): Bitmap {
        val own = c.packageManager.getApplicationIcon(pkg)
        val body = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(body)
        val picture = when (style) {
            NOTHING -> null
            PHONE -> own
            else -> pack(c, style).icon(c, pkg)
        }
        // An app the pack does not know gets the plain look, so it does not stand out.
        if (picture == null) drawPlain(canvas, px, own)
        else {
            picture.setBounds(0, 0, px, px)
            picture.draw(canvas)
        }
        if (!asleep) return body
        val dim = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = grey(); alpha = 130 }
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also {
            val top = Canvas(it)
            top.drawBitmap(body, 0f, 0f, dim)
            AppIcon.drawBadge(top, px.toFloat())
        }
    }

    private fun grey() = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })

    /** White on a dark circle, as Nothing draws icons. Apps without a one-colour layer get their own icon in grey. */
    private fun drawPlain(canvas: Canvas, px: Int, own: Drawable) {
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CIRCLE })
        val mono = (own as? AdaptiveIconDrawable)?.monochrome
        if (mono != null) {
            // Adaptive layers are drawn a quarter larger on every side than what is shown.
            val edge = px / 4
            mono.mutate().setTint(Color.WHITE)
            mono.setBounds(-edge, -edge, px + edge, px + edge)
            mono.draw(canvas)
        } else {
            val edge = px / 5
            val copy = own.mutate()
            copy.colorFilter = grey()
            copy.setBounds(edge, edge, px - edge, px - edge)
            copy.draw(canvas)
        }
    }

    private fun pack(c: Context, pkg: String): LoadedPack {
        val installed = c.packageManager.getPackageInfo(pkg, 0).lastUpdateTime
        loaded?.takeIf { it.pkg == pkg && it.installed == installed }?.let { return it }
        return synchronized(this) {
            loaded?.takeIf { it.pkg == pkg && it.installed == installed } ?: LoadedPack(c, pkg, installed).also { loaded = it }
        }
    }

    private class LoadedPack(c: Context, val pkg: String, val installed: Long) {
        private val res = c.packageManager.getResourcesForApplication(pkg)
        private val names = PackFilter.read(parser())

        private fun parser(): XmlPullParser {
            val id = res.getIdentifier("appfilter", "xml", pkg)
            if (id != 0) return res.getXml(id)
            return XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), null) }
        }

        fun icon(c: Context, app: String): Drawable? {
            val start: ComponentName? = c.packageManager.getLaunchIntentForPackage(app)?.component
            val name = names.find(app, start?.className) ?: return null
            val id = res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } ?: res.getIdentifier(name, "mipmap", pkg)
            return if (id == 0) null else res.getDrawable(id, null)
        }
    }
}

/** What an icon pack's appfilter.xml says: which picture belongs to which app. */
internal class PackFilter(private val byActivity: Map<String, String>, private val byPackage: Map<String, String>) {
    fun find(pkg: String, activity: String?) = byActivity["$pkg/$activity"] ?: byPackage[pkg]

    companion object {
        fun read(x: XmlPullParser): PackFilter {
            val found = LinkedHashMap<String, String>()
            while (x.next() != XmlPullParser.END_DOCUMENT) {
                if (x.eventType != XmlPullParser.START_TAG || x.name != "item") continue
                val picture = x.getAttributeValue(null, "drawable") ?: continue
                key(x.getAttributeValue(null, "component"))?.let { found.putIfAbsent(it, picture) }
            }
            return of(found)
        }

        fun of(found: Map<String, String>): PackFilter {
            val byPackage = LinkedHashMap<String, String>()
            found.forEach { (k, v) -> byPackage.putIfAbsent(k.substringBefore('/'), v) }
            return PackFilter(found, byPackage)
        }

        /** "ComponentInfo{pkg/.Main}" as "pkg/pkg.Main"; null for anything else. */
        fun key(component: String?): String? {
            val inner = component?.substringAfter("ComponentInfo{", "")?.substringBefore('}').orEmpty()
            val pkg = inner.substringBefore('/', "")
            val activity = inner.substringAfter('/', "")
            if (pkg.isEmpty() || activity.isEmpty()) return null
            return "$pkg/" + if (activity.startsWith('.')) pkg + activity else activity
        }
    }
}
