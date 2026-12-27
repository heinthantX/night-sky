package app.nightsky.look

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.nightsky.core.NightSky
import app.nightsky.core.Outcome
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.Executors
import kotlin.math.abs

class CountWidget : SkyProvider(SkyWidget.COUNT)
class WeekWidget : SkyProvider(SkyWidget.WEEK)
class SkyViewWidget : SkyProvider(SkyWidget.SKY)
class BreatheWidget : SkyProvider(SkyWidget.BREATHE)
class DrawerWidget : SkyProvider(SkyWidget.DRAWER)
class ClockWidget : SkyProvider(SkyWidget.CLOCK)
class DateWidget : SkyProvider(SkyWidget.DATE)
class BatteryWidget : SkyProvider(SkyWidget.BATTERY)
class PhotoWidget : SkyProvider(SkyWidget.PHOTO)
class CountdownWidget : SkyProvider(SkyWidget.COUNTDOWN)

abstract class SkyProvider(private val kind: SkyWidget) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        NightSky.ensureWatching(context)
        later(context) { Widgets.update(it, kind, ids) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        later(context) { Widgets.update(it, kind, intArrayOf(id)) }

    override fun onDeleted(context: Context, ids: IntArray) = later(context) { c ->
        ids.forEach { WidgetNotes.forget(c, it); NightSky.gate(c).settings.forgetDrawer(it) }
    }
}

/** Follows the battery while the app runs. Android sends this often, so only a new percent or a cable counts. */
class BatteryReceiver : BroadcastReceiver() {
    private var last: Pair<Int, Boolean>? = null
    override fun onReceive(context: Context, intent: Intent) {
        val now = Widgets.battery(intent)
        if (now == last) return
        last = now
        val app = context.applicationContext
        Widgets.run { Widgets.update(app, SkyWidget.BATTERY) }
    }
}

/** Day and clock changes move "today". */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in Widgets.TIME_ACTIONS) later(context) { Widgets.updateAll(it) }
    }
}

/** Runs [work] off the main thread and keeps the process alive until it is done. */
private fun BroadcastReceiver.later(context: Context, work: (Context) -> Unit) {
    val pending = goAsync()
    val app = context.applicationContext
    Widgets.run {
        try {
            work(app)
        } finally {
            pending?.finish()
        }
    }
}

internal object Widgets {
    val TIME_ACTIONS = setOf(Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    private val worker = Executors.newSingleThreadExecutor()
    private val fallbackDrawer = WidgetData.SAMPLE.drawer

    /** One thread, so an old picture never lands after a newer one. A failed widget must not crash the app. */
    fun run(work: () -> Unit) = worker.execute {
        runCatching(work).onFailure { Log.w("NightSky", "widget refresh failed", it) }
    }

    fun refresh(context: Context) = run { updateAll(context) }

    fun provider(context: Context, kind: SkyWidget) = ComponentName(
        context,
        when (kind) {
            SkyWidget.COUNT -> CountWidget::class.java
            SkyWidget.WEEK -> WeekWidget::class.java
            SkyWidget.SKY -> SkyViewWidget::class.java
            SkyWidget.BREATHE -> BreatheWidget::class.java
            SkyWidget.DRAWER -> DrawerWidget::class.java
            SkyWidget.CLOCK -> ClockWidget::class.java
            SkyWidget.DATE -> DateWidget::class.java
            SkyWidget.BATTERY -> BatteryWidget::class.java
            SkyWidget.PHOTO -> PhotoWidget::class.java
            SkyWidget.COUNTDOWN -> CountdownWidget::class.java
        },
    )

    fun updateAll(context: Context) = SkyWidget.entries.forEach { update(context, it) }

    fun update(context: Context, kind: SkyWidget) =
        update(context, kind, AppWidgetManager.getInstance(context).getAppWidgetIds(provider(context, kind)))

    fun battery(i: Intent?): Pair<Int, Boolean> {
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        return level * 100 / scale to ((i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0)
    }

    fun sample(kind: SkyWidget): WidgetData = when (kind) {
        SkyWidget.COUNTDOWN -> LocalDate.now().let { WidgetData.SAMPLE.copy(countdown = Countdown("Trip", it.plusDays(24), it.minusDays(40))) }
        SkyWidget.PHOTO -> WidgetData.SAMPLE.copy(photo = samplePhoto())
        else -> WidgetData.SAMPLE
    }

    /** Hills under a moon, for a photo widget without a photo. */
    private fun samplePhoto(): Bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { b ->
        val c = android.graphics.Canvas(b)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFF101010.toInt())
        paint.color = 0xFFFFFFFF.toInt()
        c.drawCircle(140f, 58f, 30f, paint)
        for ((i, grey) in listOf(0xFF3A3A3A, 0xFF777777, 0xFFBBBBBB).withIndex()) {
            paint.color = grey.toInt()
            c.drawCircle(40f + i * 60, 230f + i * 14, 110f, paint)
        }
    }

    fun update(context: Context, kind: SkyWidget, ids: IntArray) {
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val data = read(context)
        val density = context.resources.displayMetrics.density
        for (id in ids) {
            val o = manager.getAppWidgetOptions(id)
            // In portrait the widget is as narrow as MIN_WIDTH and as tall as MAX_HEIGHT.
            val (w, h) = WidgetArt.size(
                o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), density,
            )
            val own = when (kind) {
                SkyWidget.PHOTO -> data.copy(photo = WidgetNotes.photo(context, id), dots = WidgetNotes.dots(context, id))
                SkyWidget.COUNTDOWN -> data.copy(countdown = WidgetNotes.countdown(context, id))
                SkyWidget.DRAWER -> drawerApps(context, id).let { apps ->
                    data.copy(drawer = apps, grid = WidgetArt.grid(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), apps.size))
                }
                else -> data
            }
            manager.updateAppWidget(id, views(context, kind, own, w, h, id))
        }
    }

    private fun read(context: Context): WidgetData {
        val gate = NightSky.gate(context)
        val week = gate.week()
        val (level, charging) = battery(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        return WidgetData(week.days.map { week.backOn(it) }, gate.constellation(), emptyList(), LocalDate.now(), level, charging)
    }

    private fun drawerApps(context: Context, id: Int): List<DrawerApp> {
        val gate = NightSky.gate(context)
        // System tools stand in until the drawer is first set up. An app that left the phone has nothing to open.
        val chosen = gate.settings.drawerOf(id)?.filter { context.packageManager.getLaunchIntentForPackage(it) != null }?.map { DrawerApp(it, labelOf(context.packageManager, it), false) } ?: fallbackDrawer
        // Before the first review every app counts as asleep, which would only look broken here.
        val reviewed = gate.settings.allowedOrNull != null
        return chosen.take(35).map { it.copy(asleep = reviewed && gate.isAsleep(it.pkg)) }
    }

    private fun labelOf(pm: PackageManager, pkg: String) = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg.substringAfterLast('.')
    }

    private fun views(context: Context, kind: SkyWidget, data: WidgetData, w: Int, h: Int, id: Int = 0): RemoteViews {
        val frames = WidgetArt.frames(kind)
        val layout = if (kind == SkyWidget.CLOCK) R.layout.look_widget_clock else if (kind == SkyWidget.DRAWER) R.layout.look_widget_drawer else if (frames > 1) R.layout.look_widget_moving else R.layout.look_widget
        return RemoteViews(context.packageName, layout).apply {
            when {
                kind == SkyWidget.CLOCK -> setContentDescription(R.id.look_clock, describe(context, kind, data))
                frames > 1 -> {
                    removeAllViews(R.id.look_flipper)
                    for (i in 0 until frames) addView(
                        R.id.look_flipper,
                        RemoteViews(context.packageName, R.layout.look_frame).apply { setImageViewBitmap(R.id.look_image, WidgetArt.draw(context, kind, data, w, h, i)) },
                    )
                    setInt(R.id.look_flipper, "setFlipInterval", if (kind == SkyWidget.BREATHE) 1_000 else 1_600)
                    setContentDescription(R.id.look_flipper, describe(context, kind, data))
                }
                kind == SkyWidget.DRAWER -> {
                    setImageViewBitmap(R.id.look_image, WidgetArt.draw(context, kind, data, w, h))
                    places(this, context, data, id)
                }
                else -> {
                    setImageViewBitmap(R.id.look_image, WidgetArt.draw(context, kind, data, w, h))
                    setContentDescription(R.id.look_image, describe(context, kind, data))
                }
            }
            tap(context, kind, id)?.let { setOnClickPendingIntent(android.R.id.background, it) }
        }
    }

    /** Clear places over the picture: each app opens at a tap, the last one opens the drawer. */
    private fun places(views: RemoteViews, context: Context, data: WidgetData, id: Int) {
        val (cols, rows) = data.grid
        val shown = data.drawer.take(cols * rows - 1)
        views.removeAllViews(R.id.look_rows)
        for (y in 0 until rows) {
            val row = RemoteViews(context.packageName, R.layout.look_row)
            row.removeAllViews(R.id.look_row)
            for (x in 0 until cols) {
                val app = shown.getOrNull(y * cols + x)
                row.addView(R.id.look_row, RemoteViews(context.packageName, R.layout.look_place).apply {
                    setContentDescription(R.id.look_place, app?.label ?: NightSky.gate(context).settings.drawerName(id).ifEmpty { describe(context, SkyWidget.DRAWER, data) })
                    val open = app?.let { context.packageManager.getLaunchIntentForPackage(it.pkg) }?.let {
                        PendingIntent.getActivity(context, 0, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    } ?: tap(context, SkyWidget.DRAWER, id)
                    open?.let { setOnClickPendingIntent(R.id.look_place, it) }
                    // One "more" place is enough to hear about.
                    if (y * cols + x > shown.size) setViewVisibility(R.id.look_place, View.INVISIBLE)
                })
            }
            views.addView(R.id.look_rows, row)
        }
    }

    private fun describe(context: Context, kind: SkyWidget, data: WidgetData): String = when (kind) {
        SkyWidget.COUNT -> context.getString(R.string.look_cd_count, data.today)
        SkyWidget.WEEK -> context.getString(R.string.look_cd_week, data.week.sum(), data.today)
        SkyWidget.SKY -> context.getString(R.string.look_cd_sky, data.moods.size)
        SkyWidget.BREATHE -> context.getString(R.string.look_cd_breathe)
        SkyWidget.DRAWER -> context.getString(R.string.look_cd_drawer)
        SkyWidget.CLOCK -> context.getString(R.string.look_widget_clock)
        SkyWidget.DATE -> data.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
        SkyWidget.BATTERY -> context.getString(if (data.charging) R.string.look_cd_charging else R.string.look_cd_battery, data.battery)
        SkyWidget.PHOTO -> context.getString(if (data.photo == null) R.string.look_choose_photo else R.string.look_widget_photo)
        SkyWidget.COUNTDOWN -> data.countdown?.let { d ->
            val left = d.left(data.date)
            if (left == 0) d.name + ": " + context.getString(R.string.look_day_is_here)
            else d.name + ": " + abs(left) + " " + context.resources.getQuantityString(if (left > 0) R.plurals.look_days_left else R.plurals.look_days_ago, abs(left))
        } ?: context.getString(R.string.look_choose_day)
    }

    private fun tap(context: Context, kind: SkyWidget, id: Int): PendingIntent? {
        val intent = when (kind) {
            SkyWidget.BREATHE -> Intent(context, BreatheActivity::class.java)
            SkyWidget.DRAWER -> Intent("app.nightsky.DRAWER").setPackage(context.packageName).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            SkyWidget.CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            SkyWidget.DATE -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            SkyWidget.BATTERY -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            // A preview has no id, and nothing to set up.
            SkyWidget.PHOTO, SkyWidget.COUNTDOWN -> if (id == 0) return null else Intent("app.nightsky.WIDGET_SETUP").setPackage(context.packageName).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            else -> Intent("app.nightsky.WEEK").setPackage(context.packageName)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, kind.ordinal + 100 * id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Live previews in the widget picker (Android 15 and up), once per installed version: Android limits how often. */
    fun publishPreviews(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val prefs = context.getSharedPreferences("look", Context.MODE_PRIVATE)
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val manager = AppWidgetManager.getInstance(context)
        for (kind in SkyWidget.entries) {
            val key = "preview_${kind.name}"
            if (prefs.getLong(key, 0) == installed) continue
            val set = manager.setWidgetPreview(
                provider(context, kind), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                views(context, kind, sample(kind), 400, 400),
            )
            if (set) prefs.edit().putLong(key, installed).apply()
        }
    }
}
