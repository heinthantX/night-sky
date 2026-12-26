package app.nightsky.core

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import android.provider.Settings.Global
import java.time.LocalDate
import java.time.LocalDateTime

/** The one shared instance; every part of the app runs in the same process. */
object NightSky {
    @Volatile private var instance: Gate? = null

    /** Set by the app at start: the packages that must never be paused. */
    @Volatile var neverPause: () -> Set<String> = { emptySet() }

    /** Set by the app: starts the watcher again if the system stopped it. The wallpaper and widgets call it. */
    @Volatile var ensureWatching: (Context) -> Unit = {}

    fun gate(context: Context): Gate = instance ?: synchronized(this) {
        instance ?: run {
            val app = context.applicationContext
            val kv = PrefsKv(app)
            Gate(kv, SystemTime(app), EventDb(app), Settings(kv)) { neverPause() }.also { instance = it }
        }
    }
}

internal class PrefsKv(context: Context) : Kv {
    private val prefs = context.getSharedPreferences("night_sky", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(vararg pairs: Pair<String, String?>) {
        val e = prefs.edit()
        pairs.forEach { (k, v) -> if (v == null) e.remove(k) else e.putString(k, v) }
        e.apply()
    }
    override fun keys(prefix: String) = prefs.all.keys.filter { it.startsWith(prefix) }
}

internal class SystemTime(private val context: Context) : Clock {
    override fun elapsed() = SystemClock.elapsedRealtime()
    override fun boot() = Global.getInt(context.contentResolver, Global.BOOT_COUNT, 0)
    override fun now(): LocalDateTime = LocalDateTime.now()
    override fun epoch() = System.currentTimeMillis()
}

internal class EventDb(context: Context) : SQLiteOpenHelper(context, "pauses.db", null, 1), EventLog {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE pause(id TEXT PRIMARY KEY, at INTEGER NOT NULL, day TEXT NOT NULL, part TEXT NOT NULL, " +
                "pkg TEXT NOT NULL, outcome TEXT NOT NULL, mood TEXT, reason TEXT, wait INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX pause_day ON pause(day)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun add(e: PauseEvent): Boolean {
        val v = ContentValues().apply {
            put("id", e.id); put("at", e.at); put("day", e.day.toString()); put("part", e.part.name); put("pkg", e.pkg)
            put("outcome", e.outcome.name); put("mood", e.mood?.name); put("reason", e.reason?.name); put("wait", e.waitSeconds)
        }
        return writableDatabase.insertWithOnConflict("pause", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    override fun since(day: LocalDate): List<PauseEvent> =
        readableDatabase.query("pause", null, "day >= ?", arrayOf(day.toString()), null, null, "at").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    PauseEvent(
                        c.getString(0), c.getLong(1), LocalDate.parse(c.getString(2)), Part.valueOf(c.getString(3)), c.getString(4),
                        Outcome.valueOf(c.getString(5)), c.getString(6)?.let(Mood::valueOf), c.getString(7)?.let(Reason::valueOf), c.getInt(8),
                    ),
                )
            }
        }

    override fun moods(): List<Mood> =
        readableDatabase.rawQuery("SELECT mood FROM pause WHERE outcome = 'BACK' ORDER BY at", null).use { c ->
            buildList { while (c.moveToNext()) add(Mood.valueOf(c.getString(0) ?: Mood.SOSO.name)) }
        }

    override fun clear() { writableDatabase.delete("pause", null, null) }
}
