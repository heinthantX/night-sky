package app.nightsky

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import java.time.LocalDateTime
import java.time.ZoneId

/** Reads from Android about apps, usage and permissions. */
object Phone {
    /** Pulls down the notification panel. Android has no public call for it, so it may do nothing on some phones. */
    @SuppressLint("WrongConstant", "PrivateApi")
    fun openNotifications(c: Context) = runCatching {
        val bar = c.getSystemService("statusbar")
        bar.javaClass.getMethod("expandNotificationsPanel").invoke(bar)
    }.isSuccess

    private fun launcherIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    private fun query(c: Context, i: Intent, flags: Int = 0) =
        c.packageManager.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(flags.toLong()))

    /** Every app with a launcher icon, except this one. */
    fun apps(c: Context): List<AppItem> = query(c, launcherIntent())
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != c.packageName }
        .map {
            val pkg = it.activityInfo.packageName
            val info = it.activityInfo.applicationInfo
            // The app name, not the activity name, is what people search for.
            AppItem(pkg, info.loadLabel(c.packageManager).toString(), info.category, installedAt(c, pkg), info.flags and ApplicationInfo.FLAG_SYSTEM != 0)
        }
        .sortedBy { it.label.lowercase() }

    /** The first install, which updates leave alone; 0 when Android does not say. */
    fun installedAt(c: Context, pkg: String): Long = runCatching { c.packageManager.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)

    fun browsers(c: Context): Set<String> {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return query(c, view, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()
    }

    fun neverPause(c: Context): NeverPause {
        val fixed = mutableSetOf(
            c.packageName, "com.android.settings", "com.android.systemui",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
        )
        query(c, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)).forEach { fixed += it.activityInfo.packageName }
        c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { fixed += it }
        runCatching { Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull()?.let { fixed += it }
        Settings.Secure.getString(c.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let { ComponentName.unflattenFromString(it) }?.let { fixed += it.packageName }
        return NeverPause(fixed, query(c, launcherIntent()).map { it.activityInfo.packageName }.toSet())
    }

    fun events(c: Context, from: Long, to: Long): List<UsageEv> {
        val usage = c.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val all = usage.queryEvents(from, to) ?: return emptyList()
        val e = UsageEvents.Event()
        return buildList {
            while (all.getNextEvent(e)) {
                val type = when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> Ev.RESUMED
                    UsageEvents.Event.ACTIVITY_PAUSED -> Ev.PAUSED
                    UsageEvents.Event.SCREEN_INTERACTIVE -> Ev.SCREEN_ON
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> Ev.SCREEN_OFF
                    UsageEvents.Event.KEYGUARD_HIDDEN -> Ev.UNLOCKED
                    UsageEvents.Event.KEYGUARD_SHOWN -> Ev.LOCKED
                    else -> continue
                }
                add(UsageEv(e.timeStamp, type, e.packageName.orEmpty()))
            }
        }
    }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun hasEvents(c: Context, from: Long, to: Long): Boolean =
        c.getSystemService(UsageStatsManager::class.java)?.queryEvents(from, to)?.hasNextEvent() == true

    /** Average time per day in each app over the 7 days before today. */
    fun usedPerDayBefore(c: Context): Map<String, Long> {
        val today = millis(LocalDateTime.now().toLocalDate().atStartOfDay())
        val stats = c.getSystemService(UsageStatsManager::class.java)
            ?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, today - 7 * 86_400_000L, today)
            ?.filter { it.firstTimeStamp in (today - 7 * 86_400_000L) until today }.orEmpty()
        val days = stats.map { (today - it.firstTimeStamp) / 86_400_000L }.distinct().size.coerceIn(1, 7)
        return stats.groupBy { it.packageName }.mapValues { (_, s) -> s.sumOf { it.totalTimeInForeground } / days }
    }

    fun hasUsageAccess(c: Context) = c.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED

    fun canDrawOver(c: Context) = Settings.canDrawOverlays(c)
    fun canNotify(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    fun ignoresBattery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun homeIntent(): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
