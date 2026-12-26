package app.nightsky.look

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle

/** Launchers find the icon pack by this activity; opened by hand it shows the app's icon page. */
class IconPackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            startActivity(Intent("app.nightsky.ICONS").setPackage(packageName))
        } catch (_: ActivityNotFoundException) {
            // The app has no icon page: there is nothing to show.
        }
        finish()
    }
}
