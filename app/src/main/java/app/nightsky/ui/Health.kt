package app.nightsky.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.quiet.hasNotificationAccess
import app.nightsky.quiet.notificationAccessIntent

/** One permission: why it is needed, whether it is there, and the screen that grants it. */
class Need(val title: Int, val why: Int, val optional: Boolean, val ok: (Context) -> Boolean, val fix: (Context) -> Intent)

private fun own(action: String, c: Context) = Intent(action, Uri.parse("package:" + c.packageName))

val usageNeed = Need(R.string.need_usage, R.string.need_usage_why, false, Phone::hasUsageAccess) {
    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
}
val overlayNeed = Need(R.string.need_overlay, R.string.need_overlay_why, false, Phone::canDrawOver) {
    own(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, it)
}
val notifyNeed = Need(R.string.need_notify, R.string.need_notify_why, false, Phone::canNotify) {
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, it.packageName)
}
val batteryNeed = Need(R.string.need_battery, R.string.need_battery_why, false, Phone::ignoresBattery) {
    own(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, it)
}
private val accessNeed = Need(R.string.need_access, R.string.need_access_why, true, ::hasNotificationAccess, ::notificationAccessIntent)

@Composable
fun HealthCard(tick: Long) {
    val context = LocalContext.current
    val missing = remember(tick) {
        listOf(usageNeed, overlayNeed, notifyNeed, batteryNeed, accessNeed)
            .filterNot { it.ok(context) }
    }
    if (missing.isEmpty()) return
    Card {
        Text(stringResource(R.string.health_title))
        missing.forEach { need ->
            val name = stringResource(need.title)
            Text(if (need.optional) stringResource(R.string.optional, name) else name, color = if (need.optional) Soft else Red)
            Note(stringResource(need.why))
            LineButton(stringResource(R.string.fix)) { open(context, need) }
        }
    }
}

fun open(context: Context, need: Need) {
    // Not every phone has every settings page; the app's own page is always there.
    runCatching { context.startActivity(need.fix(context)) }
        .onFailure { context.startActivity(own(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context)) }
}
