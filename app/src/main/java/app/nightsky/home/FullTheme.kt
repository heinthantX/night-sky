package app.nightsky.home

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePages
import app.nightsky.core.Link

/** The optional home screen. The phone only offers Night Sky as a home app while the alias is enabled. */
object FullTheme {
    private fun alias(c: Context) = ComponentName(c.packageName, "app.nightsky.home.DefaultHome")

    fun isOn(c: Context) = c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    fun offer(c: Context, on: Boolean) = c.packageManager.setComponentEnabledSetting(
        alias(c),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )

    /** Android's own question "set as default home app?". */
    fun question(c: Context): Intent = c.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)

    /** Installed apps plus Night Sky itself: on the home screen it must be reachable too. */
    fun apps(c: Context): List<AppItem> =
        (Phone.apps(c) + AppItem(c.packageName, c.getString(R.string.app_name))).sortedBy { it.label.lowercase() }

    /** Saves the first pages and dock once, so shortcuts and the editor see the same ones. */
    fun ensurePages(c: Context, gate: Gate, apps: List<AppItem>) {
        val phone = c.getSystemService(TelecomManager::class.java).defaultDialerPackage
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull()
        val camera = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).resolveActivity(c.packageManager)?.packageName
        if (gate.settings.dockOrNull == null) gate.settings.dock = listOfNotNull(phone, sms, camera).filter { p -> apps.any { it.pkg == p } }
        if (gate.settings.homePagesOrNull != null) return
        gate.settings.homePages = HomePages.defaults(
            Triple(c.getString(R.string.page_home), c.getString(R.string.page_messages), c.getString(R.string.page_tools)),
            listOf(phone, sms, camera, c.packageName),
            apps.map { it.pkg }, AppLists.drawerDefault(apps),
        )
    }

    /** The pinned apps that are still on the phone; a removed one must not hold a place nobody can free. */
    fun dock(c: Context, gate: Gate): List<String> =
        gate.settings.dock.filter { runCatching { c.packageManager.getApplicationInfo(it, 0) }.isSuccess }

    fun launch(c: Context, pkg: String) {
        val intent = c.packageManager.getLaunchIntentForPackage(pkg) ?: return
        runCatching { c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun info(c: Context, pkg: String) {
        runCatching { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun pageIntent(c: Context, id: String): Intent =
        Intent(c, HomeActivity::class.java).putExtra("page", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(c: Context, link: Link) = when (link.kind) {
        Link.Kind.APP -> launch(c, link.value)
        Link.Kind.PAGE -> c.startActivity(pageIntent(c, link.value))
        Link.Kind.SHORTCUT -> Shortcuts.open(c, link)
    }
}
