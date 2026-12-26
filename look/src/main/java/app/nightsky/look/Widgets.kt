package app.nightsky.look

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import app.nightsky.core.NightSky
import app.nightsky.core.Outcome
import java.util.concurrent.Executors

class CountWidget : SkyProvider(SkyWidget.COUNT)
class WeekWidget : SkyProvider(SkyWidget.WEEK)
class SkyViewWidget : SkyProvider(SkyWidget.SKY)
class BreatheWidget : SkyProvider(SkyWidget.BREATHE)
class DrawerWidget : SkyProvider(SkyWidget.DRAWER)

abstract class SkyProvider(private val kind: SkyWidget) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        NightSky.ensureWatching(context)
        later(context) { Widgets.update(it, kind, ids) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        later(context) { Widgets.update(it, kind, intArrayOf(id)) }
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
        },
    )

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        SkyWidget.entries.forEach { update(context, it, manager.getAppWidgetIds(provider(context, it))) }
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
            manager.updateAppWidget(id, views(context, kind, data, w, h))
        }
    }

    private fun read(context: Context): WidgetData {
        val gate = NightSky.gate(context)
        val week = gate.week()
        return WidgetData(week.days.map { week.backOn(it) }, gate.constellation(), drawerApps(context))
    }

    private fun drawerApps(context: Context): List<DrawerApp> {
        val gate = NightSky.gate(context)
        val chosen = gate.settings.drawer.sorted().map { DrawerApp(it, labelOf(context.packageManager, it), false) }
        // Fewer than four chosen apps are topped up with system tools.
        // Before the first review every app counts as asleep, which would only look broken here.
        val reviewed = gate.settings.allowedOrNull != null
        return (chosen + fallbackDrawer).distinctBy { it.pkg }.take(4).map { it.copy(asleep = reviewed && gate.isAsleep(it.pkg)) }
    }

    private fun labelOf(pm: PackageManager, pkg: String) = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg.substringAfterLast('.')
    }

    private fun views(context: Context, kind: SkyWidget, data: WidgetData, w: Int, h: Int) =
        RemoteViews(context.packageName, R.layout.look_widget).apply {
            setImageViewBitmap(R.id.look_image, WidgetArt.draw(context, kind, data, w, h))
            setContentDescription(R.id.look_image, describe(context, kind, data))
            setOnClickPendingIntent(android.R.id.background, tap(context, kind))
        }

    private fun describe(context: Context, kind: SkyWidget, data: WidgetData): String = when (kind) {
        SkyWidget.COUNT -> context.getString(R.string.look_cd_count, data.today)
        SkyWidget.WEEK -> context.getString(R.string.look_cd_week, data.week.sum(), data.today)
        SkyWidget.SKY -> context.getString(R.string.look_cd_sky, data.moods.size)
        SkyWidget.BREATHE -> context.getString(R.string.look_cd_breathe)
        SkyWidget.DRAWER -> context.getString(R.string.look_cd_drawer, data.drawer.joinToString { it.label })
    }

    private fun tap(context: Context, kind: SkyWidget): PendingIntent {
        val intent = when (kind) {
            SkyWidget.BREATHE -> Intent(context, BreatheActivity::class.java)
            SkyWidget.DRAWER -> Intent("app.nightsky.DRAWER").setPackage(context.packageName)
            else -> Intent("app.nightsky.WEEK").setPackage(context.packageName)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, kind.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
                views(context, kind, WidgetData.SAMPLE, 400, 400),
            )
            if (set) prefs.edit().putLong(key, installed).apply()
        }
    }
}
