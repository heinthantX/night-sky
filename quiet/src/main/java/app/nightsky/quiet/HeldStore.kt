package app.nightsky.quiet

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Held(val key: String, val pkg: String, val title: String, val text: String, val at: Long)

/** Notifications kept only inside Night Sky, for 7 days. */
class HeldStore private constructor(context: Context) : SQLiteOpenHelper(context, "held.db", null, 1) {
    companion object {
        private const val KEEP_MS = 7 * 24 * 3600_000L
        @Volatile private var instance: HeldStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: HeldStore(context.applicationContext).also { instance = it }
        }
    }

    private val _rev = MutableStateFlow(0L)
    val rev: StateFlow<Long> get() = _rev

    /** Tap targets cannot be saved; after a restart a tap opens the app instead. */
    val targets = ConcurrentHashMap<String, PendingIntent>()

    override fun onCreate(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE held(key TEXT NOT NULL, pkg TEXT NOT NULL, title TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL, PRIMARY KEY(key, at))")

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(h: Held, target: PendingIntent?) {
        target?.let { targets[h.key] = it }
        val v = ContentValues().apply { put("key", h.key); put("pkg", h.pkg); put("title", h.title); put("text", h.text); put("at", h.at) }
        writableDatabase.insertWithOnConflict("held", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        writableDatabase.delete("held", "at < ?", arrayOf((System.currentTimeMillis() - KEEP_MS).toString()))
        _rev.value++
    }

    fun all(): List<Held> = readableDatabase.query("held", null, null, null, null, null, "at DESC", "300").use { c ->
        buildList { while (c.moveToNext()) add(Held(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))) }
    }

    fun countSince(at: Long): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM held WHERE at >= ?", arrayOf(at.toString())).use { it.moveToFirst(); it.getInt(0) }

    fun remove(h: Held) { writableDatabase.delete("held", "key = ? AND at = ?", arrayOf(h.key, h.at.toString())); targets.remove(h.key); _rev.value++ }
    fun clear() { writableDatabase.delete("held", null, null); targets.clear(); _rev.value++ }
}
