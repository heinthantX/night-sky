package app.nightsky.look

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import app.nightsky.core.NightSky
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Holds no data: Android creates it when the process starts, so widgets follow changes from then on. */
class LookInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext ?: return false
        val time = IntentFilter().apply { Widgets.TIME_ACTIONS.forEach(::addAction) }
        app.registerReceiver(RefreshReceiver(), time, Context.RECEIVER_NOT_EXPORTED)
        app.registerReceiver(BatteryReceiver(), IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        CoroutineScope(Dispatchers.Default).launch {
            Widgets.run { Widgets.publishPreviews(app) }
            NightSky.gate(app).settings.rev.collect { Widgets.refresh(app) }
        }
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
