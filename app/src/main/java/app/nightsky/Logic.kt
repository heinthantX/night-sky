package app.nightsky

import java.time.ZoneId
import java.time.YearMonth
import java.time.Instant
import app.nightsky.core.NewApps
import app.nightsky.core.Rules
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Everything here is free of Android classes so it can be unit tested. */

/** Matches [contains] for the fixed list and for anything without a launcher icon, without listing all packages. */
class NeverPause(private val fixed: Set<String>, private val launchable: Set<String>) : AbstractSet<String>() {
    override val size get() = fixed.size
    override fun iterator() = fixed.iterator()
    // An empty launcher list means the lookup failed; then nothing may be paused.
    override fun contains(element: String) = element in fixed || element !in launchable
}

enum class Ev { RESUMED, PAUSED, SCREEN_ON, SCREEN_OFF, UNLOCKED, LOCKED }
data class UsageEv(val at: Long, val type: Ev, val pkg: String = "")

object Watching {
    const val GAP_MS = 20 * 60_000L
    private const val START_AGAIN_MS = 1_500L

    fun lastResumed(events: List<UsageEv>, previous: String?): String? =
        events.lastOrNull { it.type == Ev.RESUMED }?.pkg ?: previous

    /** The pause needs a moment to appear, so the same app is not started again at once. */
    fun needsStart(pkg: String, onScreen: String?, startedPkg: String?, startedAt: Long, now: Long) =
        pkg != onScreen && !(pkg == startedPkg && now - startedAt < START_AGAIN_MS)

    /** How long the phone was open for use between [from] and [to]. */
    fun usableMs(events: List<UsageEv>, from: Long, to: Long): Long {
        var since: Long? = null
        var total = 0L
        for (e in events) {
            if (e.at < from || e.at > to) continue
            when (e.type) {
                Ev.SCREEN_ON, Ev.UNLOCKED -> if (since == null) since = e.at
                Ev.SCREEN_OFF, Ev.LOCKED -> { since?.let { total += e.at - it }; since = null }
                else -> Unit
            }
        }
        return total + (since?.let { to - it } ?: 0)
    }

    /** Foreground time per package from resume and pause events. */
    fun foregroundMs(events: List<UsageEv>, now: Long): Map<String, Long> =
        sessions(events, now).groupBy { it.pkg }.mapValues { (_, all) -> all.sumOf { it.to - it.from } }

    /** Each stretch an app was open, from resume and pause events. */
    fun sessions(events: List<UsageEv>, now: Long): List<Session> {
        val open = mutableMapOf<String, Long>()
        val done = mutableListOf<Session>()
        fun close(pkg: String, at: Long) { open.remove(pkg)?.let { done += Session(pkg, it, at) } }
        for (e in events) when (e.type) {
            Ev.RESUMED -> open.getOrPut(e.pkg) { e.at }
            Ev.PAUSED -> close(e.pkg, e.at)
            Ev.SCREEN_OFF -> open.keys.toList().forEach { close(it, e.at) }
            else -> Unit
        }
        open.keys.toList().forEach { close(it, now) }
        return done
    }

    fun encodeTimes(times: Map<String, Long>) = times.entries.joinToString(";") { "${it.key}=${it.value}" }
    fun decodeTimes(text: String): Map<String, Long> = text.split(';').mapNotNull {
        val f = it.split('=')
        f.getOrNull(1)?.toLongOrNull()?.let { ms -> f[0] to ms }
    }.toMap()
}

object Breath {
    private const val IN = 4f
    private const val OUT = 6f
    private const val PEAK = 1.6f
    fun isIn(seconds: Float) = seconds % (IN + OUT) < IN

    /** The curve of the preview: smooth up for 4 s, smooth down for 6 s, peak 1.6. */
    fun curve(seconds: Float): Float {
        val e = seconds % (IN + OUT)
        val x = if (e < IN) e / IN else 1 - (e - IN) / OUT
        return x * x * (3 - 2 * x) * PEAK
    }

    /** The same curve from 0, lungs empty, to 1, lungs full. */
    fun full(seconds: Float) = curve(seconds) / PEAK
}

object Skipping {
    const val HOLD_MS = 3_000L
    const val WAIT_IS_FASTER_S = 25

    fun secondsLeft(ms: Long) = ((ms + 999) / 1000).toInt().coerceAtLeast(0)

    /** More than one new letter at once did not come from typing. */
    fun isPaste(before: String, after: String) = after.length - before.length > 1
}

/** Which changes make the rules easier on the user; those ask for a breath first. */
object Looser {
    fun shorterWait(old: Int, new: Int) = new < old
    fun moreInside(old: Int, new: Int) = new > old

    /** [Rules.UNLIMITED] is looser than any number. */
    fun moreSkips(old: Int, new: Int) = rank(new) > rank(old)
    private fun rank(skips: Int) = if (skips == Rules.UNLIMITED) Int.MAX_VALUE else skips

    /** Waking an app, or switching a block or the whole pause off. */
    fun switchedOff(wasOn: Boolean, on: Boolean) = wasOn && !on
}

/** One warning per pass, a minute before it ends, only while that app is in front. */
class PassWarning {
    data class Step(val hide: Boolean = false, val show: String? = null)

    private var shown: String? = null
    private val warnedUntil = mutableMapOf<String, Long>()

    fun on(pkg: String?, leftMs: Long, minutesInside: Int, now: Long): Step {
        val ending = leftMs in 1..WARN_MS
        val hide = shown != null && (pkg != shown || !ending)
        if (hide) shown = null
        if (pkg == null || !ending || minutesInside < 2) return Step(hide)
        val until = now + leftMs
        // The end of a pass does not move, apart from a few milliseconds between two readings.
        if (warnedUntil[pkg]?.let { until - it < 5_000 } == true) return Step(hide)
        warnedUntil[pkg] = until
        shown = pkg
        return Step(hide, pkg)
    }

    companion object { const val WARN_MS = 60_000L }
}

object Recap {
    private val time = LocalTime.of(19, 0)

    /** When to show the next recap; [now] itself when this Sunday evening's one is still owed. */
    fun next(now: LocalDateTime, lastSent: LocalDate?): LocalDateTime {
        val today = now.toLocalDate()
        val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        if (sunday == today && now.toLocalTime() >= time) {
            return if (lastSent == today) sunday.plusWeeks(1).atTime(time) else now
        }
        return sunday.atTime(time)
    }
}

data class AppItem(val pkg: String, val label: String, val category: Int = -1, val installedAt: Long = 0, val cameWithPhone: Boolean = false)

/** Apps installed in the same stretch of time, newest first. [month] is set for [Since.EARLIER] only. */
data class AppGroup(val since: Since, val month: YearMonth?, val apps: List<AppItem>)
enum class Since { WEEK, MONTH, EARLIER, PHONE }

enum class AppFilter { ALL, ASLEEP, AWAKE, NEW }

/** Changing many apps at once. Locked apps are always awake, so they are never selected or changed. */
object Batch {
    fun selectAll(selected: Set<String>, shown: List<AppItem>, locked: Set<String>) =
        selected + shown.map { it.pkg }.filterNot { it in locked }

    /** True when waking [selected] would make at least one sleeping app awake. */
    fun wakes(allowed: Set<String>, selected: Collection<String>, locked: Set<String>) =
        selected.any { it !in locked && it !in allowed }

    fun apply(allowed: Set<String>, selected: Collection<String>, locked: Set<String>, awake: Boolean): Set<String> {
        val change = selected.filterNot { it in locked }.toSet()
        return if (awake) allowed + change else allowed - change
    }
}

object AppLists {
    private val drawerNames = setOf(
        "settings", "files", "my files", "calculator", "clock", "calendar", "camera", "gallery", "recorder",
        "contacts", "weather", "play store",
    )

    fun drawerDefault(apps: List<AppItem>): List<String> =
        apps.filter { it.label.trim().lowercase() in drawerNames }.map { it.pkg }

    /** The apps of [order] that are on the phone, in that order. */
    fun inOrder(apps: List<AppItem>, order: List<String>): List<AppItem> { val by = apps.associateBy { it.pkg }; return order.mapNotNull(by::get) }

    /** [order] sorted the way [apps] are; an app that is away for the moment keeps its place at the end. */
    fun byName(apps: List<AppItem>, order: List<String>): List<String> { val here = apps.map { it.pkg }.filter { it in order }; return here + (order - here.toSet()) }

    fun search(apps: List<AppItem>, query: String) =
        apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    /** The rows on screen for a search and a filter. [isAwake] includes the always-awake apps. */
    fun shown(apps: List<AppItem>, query: String, filter: AppFilter, isAwake: (String) -> Boolean, isNew: (AppItem) -> Boolean) =
        search(apps, query).filter {
            when (filter) {
                AppFilter.ALL -> true
                AppFilter.ASLEEP -> !isAwake(it.pkg)
                AppFilter.AWAKE -> isAwake(it.pkg)
                AppFilter.NEW -> isNew(it)
            }
        }

    fun byName(apps: List<AppItem>) = apps.sortedBy { it.label.lowercase() }

    /** Newest installs first. Apps that came with the phone have dates that mean nothing, so they stand last, by name. */
    fun byDate(apps: List<AppItem>, today: LocalDate, zone: ZoneId, weekStart: DayOfWeek): List<AppGroup> {
        val (phone, own) = byName(apps).partition { it.cameWithPhone || it.installedAt <= 0 }
        val week = today.with(TemporalAdjusters.previousOrSame(weekStart))
        val dated = own.sortedByDescending { it.installedAt }.groupBy {
            val day = Instant.ofEpochMilli(it.installedAt).atZone(zone).toLocalDate()
            when { day >= week -> Since.WEEK to null; YearMonth.from(day) == YearMonth.from(today) -> Since.MONTH to null; else -> Since.EARLIER to YearMonth.from(day) }
        }.map { (k, v) -> AppGroup(k.first, k.second, v) }
        return if (phone.isEmpty()) dated else dated + AppGroup(Since.PHONE, null, phone)
    }

    fun asleepFirst(apps: List<AppItem>, isAsleep: (String) -> Boolean) =
        apps.sortedWith(compareBy({ !isAsleep(it.pkg) }, { it.label.lowercase() }))

    fun isNew(app: AppItem, seen: Map<String, Long>, startedAt: Long, now: Long) = NewApps.isNew(seen[app.pkg], app.installedAt, startedAt, now)
}

/** The letters beside an app list. A to Z always stand there in order; a letter without an app is skipped by the finger. */
object Letters {
    fun of(label: String): String {
        val first = Normalizer.normalize(label.trim(), Normalizer.Form.NFD).firstOrNull() ?: return "#"
        // Digits and signs share one place; every other script keeps its own first letter.
        return if (first.isLetter()) first.uppercase() else "#"
    }

    fun sections(labels: List<String>): List<Pair<String, Int>> =
        labels.mapIndexed { i, label -> of(label) to i }.distinctBy { it.first }

    /** Every letter to show, with the place of its first app, or null when it has none. */
    fun rail(labels: List<String>): List<Pair<String, Int?>> {
        val there = sections(labels).toMap()
        val latin = ('A'..'Z').map { it.toString() }
        return listOfNotNull(there["#"]?.let { "#" to it }) + latin.map { it to there[it] } +
            (there - latin.toSet() - "#").toList()
    }

    /** The letter the row at [place] belongs to, as its position in the rail. */
    fun at(rail: List<Pair<String, Int?>>, place: Int): Int =
        rail.indices.filter { i -> rail[i].second?.let { it <= place } == true }.maxByOrNull { rail[it].second!! } ?: nearest(rail, 0)

    /** The closest letter that has an app, seen from [at]; the later one when two are equally close. -1 when there is none. */
    fun nearest(rail: List<Pair<String, Int?>>, at: Int): Int =
        rail.indices.filter { rail[it].second != null }.minWithOrNull(compareBy({ kotlin.math.abs(it - at) }, { -it })) ?: -1
}

/**
 * Tells a pull past the end of a page from normal scrolling. A pull down counts only when the page was
 * at its top from the first touch, so scrolling back up never opens anything by surprise.
 */
class Pull(private val needed: Float) {
    private var up = 0f
    private var down = 0f
    private var scrolled = false
    private var told = false

    /** [consumed] moved the page, [left] did not. True once per touch, when it is pulled down far enough. */
    fun move(consumed: Float, left: Float): Boolean {
        if (consumed != 0f) scrolled = true
        up = if (left < 0) up - left else 0f
        down = if (left > 0 && !scrolled) down + left else 0f
        if (told || down <= needed) return false
        told = true
        return true
    }

    /** The finger lifts. True when it had pulled up far enough. */
    fun end(): Boolean {
        val open = up > needed
        up = 0f
        down = 0f
        scrolled = false
        told = false
        return open
    }
}
