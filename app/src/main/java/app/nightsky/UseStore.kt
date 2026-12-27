package app.nightsky

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import app.nightsky.core.Rules
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Time in each app for each part of a finished day. Android forgets its own record after about a week, so each day is
 * saved once it is over. It never leaves the phone.
 */
class UseStore private constructor(private val context: Context) : SQLiteOpenHelper(context, "use.db", null, 1) {
    companion object {
        private const val KEEP_DAYS = 60L
        private const val BEFORE_MS = 6 * 3_600_000L
        @Volatile private var instance: UseStore? = null
        fun get(c: Context) = instance ?: synchronized(this) { instance ?: UseStore(c.applicationContext).also { instance = it } }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE day(day TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE use(day TEXT NOT NULL, pkg TEXT NOT NULL, part INTEGER NOT NULL, ms INTEGER NOT NULL, PRIMARY KEY(day, pkg, part))")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** The given days up to now, saved ones from here and the rest from Android. Null for a day that nobody recorded. Slow. */
    @Synchronized
    fun read(days: List<LocalDate>): List<DayUse?> {
        if (!Phone.hasUsageAccess(context)) return days.map { saved(it) }
        val today = Rules.dayOf(LocalDateTime.now())
        return days.map { d -> saved(d) ?: measure(d)?.also { if (d < today) save(d, it) } }
    }

    @Volatile private var kept: LocalDate? = null

    /** Called often in the background, so no day is missed while the page stays closed. Works on a thread of its own. */
    fun keepOnceADay() {
        val today = Rules.dayOf(LocalDateTime.now())
        if (kept == today || !Phone.hasUsageAccess(context)) return
        kept = today
        Thread { runCatching { read((1L..6L).map(today::minusDays)) }.onFailure { kept = null; Log.w("NightSky", "keep usage", it) } }.start()
    }

    fun sessions(day: LocalDate): List<Session> {
        val edges = Usage.edges(day, ZoneId.systemDefault())
        val now = minOf(System.currentTimeMillis(), edges.last())
        return if (now <= edges[0]) emptyList() else Usage.sessions(Phone.events(context, edges[0] - BEFORE_MS, now), edges[0], now)
    }

    fun clear() { writableDatabase.run { delete("use", null, null); delete("day", null, null) } }

    private fun measure(day: LocalDate): DayUse? {
        val edges = Usage.edges(day, ZoneId.systemDefault())
        // Android still remembers something older, so the whole day must be in its record.
        if (!Phone.hasEvents(context, edges[0] - 3 * 86_400_000L, edges[0])) return null
        return Usage.perPart(sessions(day), edges)
    }

    private fun saved(day: LocalDate): DayUse? {
        val key = arrayOf(day.toString())
        if (readableDatabase.rawQuery("SELECT 1 FROM day WHERE day = ?", key).use { it.count } == 0) return null
        return readableDatabase.rawQuery("SELECT pkg, part, ms FROM use WHERE day = ?", key).use { c ->
            val all = mutableMapOf<String, MutableList<Long>>()
            while (c.moveToNext()) all.getOrPut(c.getString(0)) { MutableList(5) { 0L } }[c.getInt(1)] = c.getLong(2)
            all
        }
    }

    private fun save(day: LocalDate, use: DayUse) = writableDatabase.run {
        beginTransaction()
        try {
            delete("use", "day = ? OR day < ?", arrayOf(day.toString(), day.minusDays(KEEP_DAYS).toString()))
            delete("day", "day < ?", arrayOf(day.minusDays(KEEP_DAYS).toString()))
            for ((pkg, parts) in use) parts.forEachIndexed { i, ms ->
                if (ms > 0) insert("use", null, ContentValues().apply { put("day", day.toString()); put("pkg", pkg); put("part", i); put("ms", ms) })
            }
            insertWithOnConflict("day", null, ContentValues().apply { put("day", day.toString()) }, SQLiteDatabase.CONFLICT_REPLACE)
            setTransactionSuccessful()
        } finally {
            endTransaction()
        }
    }
}
