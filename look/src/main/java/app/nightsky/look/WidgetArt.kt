package app.nightsky.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.nightsky.core.Mood
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class DrawerApp(val pkg: String, val label: String, val asleep: Boolean)

/** A day the user looks forward to. [since] is when it was written down, so the ring knows how far the way is. */
data class Countdown(val name: String, val day: LocalDate, val since: LocalDate) {
    fun left(today: LocalDate) = ChronoUnit.DAYS.between(today, day).toInt()
    fun done(today: LocalDate): Float {
        val all = ChronoUnit.DAYS.between(since, day)
        return if (all <= 0) 1f else (ChronoUnit.DAYS.between(since, today).toFloat() / all).coerceIn(0f, 1f)
    }

    fun encode() = "$day|$since|$name"

    companion object {
        fun decode(text: String): Countdown? = runCatching {
            val (day, since, name) = text.split('|', limit = 3)
            Countdown(name, LocalDate.parse(day), LocalDate.parse(since))
        }.getOrNull()
    }
}

/** What the widgets show. [week] is turned back per day, today last. */
internal data class WidgetData(
    val week: List<Int>, val moods: List<Mood>, val drawer: List<DrawerApp>,
    val date: LocalDate = LocalDate.now(), val battery: Int = 72, val charging: Boolean = false,
    val grid: Pair<Int, Int> = 2 to 2, val countdown: Countdown? = null, val photo: Bitmap? = null, val dots: Boolean = true,
) {
    val today get() = week.lastOrNull() ?: 0

    companion object {
        /** Numbers for the widget picker. */
        val SAMPLE = WidgetData(
            listOf(3, 5, 2, 6, 4, 7, 5),
            listOf(Mood.CALM, Mood.SOSO, Mood.CALM, Mood.HEAVY, Mood.SOSO, Mood.CALM, Mood.CALM),
            listOf(
                DrawerApp("com.android.settings", "Settings", false),
                DrawerApp("com.google.android.apps.nbu.files", "Files", false),
                DrawerApp("com.google.android.calculator", "Calculator", false),
                DrawerApp("com.google.android.deskclock", "Clock", false),
            ),
        )
    }
}

/** Every widget is drawn as a small dot display: a grid of dots that grow and brighten where the picture is. */
internal object WidgetArt {
    const val MAX_PX = 600
    /** Moving widgets hold several pictures at once, so each is smaller. */
    private const val MAX_MOVING_PX = 420
    private const val FALLBACK_DP = 160
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val RED = 0xFFFF3B30.toInt()
    /** This many times turned back in a day make a full moon. */
    const val FULL_MOON = 8
    private const val FLOOR = .06f
    /** From this shape on, a widget has a layout of its own for a low and wide place. */
    private const val WIDE = 1.7f
    /** The least width and height of a place in the drawer widget: room for a finger. */
    private const val PLACE_DP = 52

    /** The widget's size in pixels, scaled down so no side passes [MAX_PX]. */
    fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> {
        val w = (widthDp.takeIf { it > 0 } ?: FALLBACK_DP) * density
        val h = (heightDp.takeIf { it > 0 } ?: FALLBACK_DP) * density
        val scale = min(1f, MAX_PX / maxOf(w, h))
        return (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
    }

    /** How many pictures a widget flips through; one for those that stand still. */
    fun frames(kind: SkyWidget) = when (kind) { SkyWidget.BREATHE -> 10; SkyWidget.SKY -> 4; else -> 1 }

    fun draw(context: Context, kind: SkyWidget, data: WidgetData, width: Int, height: Int, frame: Int = 0): Bitmap {
        val by = if (frames(kind) > 1) min(1f, MAX_MOVING_PX.toFloat() / max(width, height)) else 1f
        val w = (width * by).toInt().coerceAtLeast(1)
        val h = (height * by).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val wide = w.toFloat()
        val high = h.toFloat()
        // These fill any shape; the others are square pictures in the middle.
        when (kind) {
            SkyWidget.WEEK -> { skyline(context, c, wide, high, data.week, data.date); return bitmap }
            SkyWidget.SKY -> { constellation(c, wide, high, data.moods, frame); return bitmap }
            SkyWidget.PHOTO -> { photo(context, c, wide, high, data.photo, data.dots); return bitmap }
            else -> Unit
        }
        if (kind == SkyWidget.DRAWER) { drawer(context, c, wide, high, data); return bitmap }
        if (wide > high * WIDE && kind != SkyWidget.CLOCK) {
            when (kind) {
                SkyWidget.COUNT -> countWide(context, c, wide, high, data.today)
                SkyWidget.BREATHE -> rippleWide(c, wide, high, frame / frames(kind).toFloat())
                SkyWidget.DATE -> dateWide(context, c, wide, high, data.date)
                SkyWidget.BATTERY -> glassWide(c, wide, high, data.battery, data.charging)
                SkyWidget.COUNTDOWN -> countdownWide(context, c, wide, high, data.countdown, data.date)
                else -> Unit
            }
            return bitmap
        }
        val s = min(wide, high)
        c.translate((wide - s) / 2, (high - s) / 2)
        when (kind) {
            SkyWidget.COUNT -> count(context, c, s, data.today)
            SkyWidget.BREATHE -> { ripple(c, s, frame / frames(kind).toFloat()); label(context, c, s, context.getString(R.string.look_breathe)) }
            SkyWidget.DATE -> date(context, c, s, data.date)
            SkyWidget.BATTERY -> glass(c, s, data.battery, data.charging)
            SkyWidget.COUNTDOWN -> countdown(context, c, s, data.countdown, data.date)
            else -> Unit
        }
        return bitmap
    }

    /** One dot of the display. [light] 0..1 makes it grow and brighten; unlit dots stay faintly visible, like on a real one. */
    private fun led(c: Canvas, x: Float, y: Float, p: Float, light: Float, rgb: Int = WHITE) {
        val l = light.coerceIn(0f, 1f)
        val paint = Paints.get()
        val a = ((if (l < FLOOR) .2f else .34f + .66f * l) * 255).toInt()
        paint.color = (rgb and 0xFFFFFF) or (a shl 24)
        c.drawCircle(x, y, p * (.1f + .34f * l), paint)
    }

    private fun text(context: Context, c: Canvas, t: String, x: Float, y: Float, size: Float, max: Float, color: Int = WHITE, align: Paint.Align = Paint.Align.CENTER) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textAlign = align; typeface = Look.fontLabel(context); textSize = size }
        val wide = paint.measureText(t)
        if (wide > max) paint.textSize = size * max / wide
        c.drawText(t, x, y, paint)
    }

    private fun label(context: Context, c: Canvas, s: Float, t: String) = text(context, c, t, s / 2, s * .925f, s * .087f, s * .84f)

    /** Digits in dots, centred on [cx], [top] being their upper edge; [p] is the distance between two dots. */
    private fun digits(c: Canvas, n: Int, cx: Float, top: Float, p: Float, rgb: Int = WHITE, off: Boolean = false) {
        val rows = DotGlyph.digits(n)
        val left = cx - rows[0].length * p / 2 + p / 2
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, k -> if (k == '1') led(c, left + x * p, top + p / 2 + y * p, p, 1f, rgb) else if (off && x % 6 != 5) led(c, left + x * p, top + p / 2 + y * p, p, 0f) } }
    }

    private val craters = listOf(floatArrayOf(-.35f, -.3f, .26f), floatArrayOf(.3f, .1f, .3f), floatArrayOf(-.15f, .45f, .22f), floatArrayOf(.38f, -.45f, .16f), floatArrayOf(-.6f, .15f, .15f))

    /** How bright the moon is at a point of its disc; null beside it. [phase] 0 is new, 1 is full. */
    internal fun moon(x: Float, y: Float, phase: Float): Float? {
        val d = x * x + y * y
        if (d > 1) return null
        val edge = x - (1 - 2 * phase) * sqrt(1 - y * y)
        if (phase <= 0 || edge < 0) return 0f
        val dark = craters.maxOf { (cx, cy, r) -> (1 - hypot(x - cx, y - cy) / r).coerceAtLeast(0f) }
        // Light fades towards the shadow, except on a full moon, which has none.
        val soft = if (phase >= 1) 1f else (.35f + edge * 2.2f).coerceAtMost(1f)
        return ((.72f + .28f * sqrt(1 - d) - .34f * min(1f, dark * 1.3f)) * soft).coerceIn(.14f, 1f)
    }

    private fun moonDots(c: Canvas, cx: Float, cy: Float, r: Float, p: Float, n: Int) {
        val reach = (r / p).toInt()
        for (y in -reach..reach) for (x in -reach..reach) moon(x * p / r, y * p / r, n.coerceAtMost(FULL_MOON) / FULL_MOON.toFloat())?.let { led(c, cx + x * p, cy + y * p, p, it) }
    }

    private fun countWide(context: Context, c: Canvas, w: Float, h: Float, n: Int) {
        val p = h / 21
        for (y in 0 until 21) for (x in 21 until (w / p).toInt()) {
            val seed = (x * 73 + y * 151) % 131
            if (seed < 4) led(c, (x + .5f) * p, (y + .5f) * p, p, if (seed == 0) .5f else .12f)
        }
        // Past a full moon each time adds a red star.
        for (i in 0 until min(n - FULL_MOON, 12)) led(c, w - (2.5f + i % 6 * 3) * p, (2.5f + i / 6 * 3 + i % 2) * p, p, 1f, RED)
        moonDots(c, h * .52f, h / 2, h * .41f, p, n)
        val dp = h * .06f
        val left = h * 1.12f
        digits(c, n, left + DotGlyph.digits(n)[0].length * dp / 2, h * .2f, dp)
        text(context, c, context.getString(R.string.look_turned_back), left, h * .82f, h * .15f, w - left - h * .1f, align = Paint.Align.LEFT)
    }

    /** The moon fills with each time turned back; past a full one, each time adds a red star. */
    private fun count(context: Context, c: Canvas, s: Float, n: Int) {
        val cols = 27
        val p = s / cols
        val r = 8.6f
        val cx = 13f
        val cy = 9.9f
        moonDots(c, (cx + .5f) * p, (cy + .5f) * p, r * p, p, n)
        val stars = listOf(3 to 3, 23 to 4, 2 to 13, 24 to 14, 4 to 18, 22 to 18, 1 to 8, 25 to 9)
        stars.forEachIndexed { i, (x, y) ->
            val extra = i < n - FULL_MOON
            led(c, (x + .5f) * p, (y + .5f) * p, p, if (extra) 1f else if (i % 2 == 0) .3f else .12f, if (extra) RED else WHITE)
        }
        val dp = s * .026f
        val wide = DotGlyph.digits(n)[0].length * dp
        digits(c, n, s * .1f + wide / 2, s * .755f, dp)
        text(context, c, context.getString(R.string.look_turned_back), s * .1f + wide + s * .05f, s * .885f, s * .085f, s * .82f - wide, align = Paint.Align.LEFT)
    }

    /** A city at night: a tower for each day, one floor for each time turned back, today's in red. */
    private fun skyline(context: Context, c: Canvas, w: Float, h: Float, week: List<Int>, today: LocalDate) {
        val days = week.takeLast(7)
        val cols = 30
        val p = w / cols
        val names = h * .13f
        val rows = ((h - names) / p).toInt().coerceAtLeast(4)
        val floors = (rows - 3).coerceAtLeast(2)
        val most = max(days.maxOrNull() ?: 0, 4)
        val top = h - names - rows * p
        fun height(i: Int) = if (days[i] == 0) 1 else max(2, (days[i] * floors / most.toFloat()).roundToInt())
        // The moon needs free sky above the last two towers.
        val moonlit = rows > 9 && days.size == 7 && max(height(5), height(6)) < rows - 7
        for (y in 0 until rows) for (x in 0 until cols) {
            val i = (x - 1) / 4
            val inside = x in 1..28 && (x - 1) % 4 < 3 && i < days.size
            val tall = if (inside) height(i) else 0
            val up = rows - 1 - y
            val rgb = if (i == days.lastIndex) RED else WHITE
            val px = (x + .5f) * p
            val py = top + (y + .5f) * p
            when {
                // Lit and dark windows, always the same ones for a tower.
                up < tall && days[i] > 0 -> led(c, px, py, p, if (up == tall - 1) 1f else if (((x * 7 + up * 13 + i * 5) % 5) < 2) .28f else .88f, rgb)
                up < tall -> led(c, px, py, p, .2f, rgb)
                else -> {
                    val m = moon((x - 25.5f) / 2.6f, (y - 3f) / 2.6f, .3f)
                    if (moonlit && m != null && m > 0) led(c, px, py, p, .75f)
                    else if ((x * 31 + y * 17) % 47 == 0) led(c, px, py, p, .35f)
                }
            }
        }
        days.indices.forEach { i ->
            val d = today.minusDays((days.lastIndex - i).toLong())
            text(context, c, d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), (i * 4 + 2.5f) * p, h - names * .3f, min(names * .62f, p * 2.6f), p * 3, if (i == days.lastIndex) RED else WHITE)
        }
    }

    /** Where the twelve stars of a sky stand, in shares of its width and height. */
    private val stars = listOf(
        .14f to .62f, .24f to .36f, .37f to .22f, .48f to .40f, .60f to .30f, .72f to .16f,
        .86f to .30f, .80f to .54f, .66f to .62f, .52f to .72f, .36f to .66f, .26f to .84f,
    )

    /** Each time turned back lights a star and draws the line to the one before. The newest one is red, and they twinkle. */
    private fun constellation(c: Canvas, w: Float, h: Float, moods: List<Mood>, frame: Int) {
        val cols = 28
        val p = max(w, h) / cols
        for (y in 0..(h / p).toInt()) for (x in 0..(w / p).toInt()) {
            val seed = (x * 73 + y * 151) % 97
            if (seed < 9) led(c, (x + .5f) * p, (y + .5f) * p, p, if ((seed + frame) % 4 == 0) .42f else .16f)
        }
        val at = stars.map { (x, y) -> x * w to y * h }
        at.take(moods.size).zipWithNext { (ax, ay), (bx, by) ->
            val n = (hypot(bx - ax, by - ay) / (p * .8f)).toInt().coerceAtLeast(1)
            for (i in 1 until n) led(c, ax + (bx - ax) * i / n, ay + (by - ay) * i / n, p * .7f, .22f)
        }
        at.forEachIndexed { i, (x, y) ->
            val mood = moods.getOrNull(i)
            if (mood == null) { led(c, x, y, p * 1.3f, .1f); return@forEachIndexed }
            val rgb = if (i == moods.lastIndex) RED else WHITE
            val size = when (mood) { Mood.CALM -> 1.9f; Mood.SOSO -> 1.55f; Mood.HEAVY -> 1.25f }
            led(c, x, y, p * size, 1f, rgb)
            // The glint of a bright star, on one of them after the other.
            if ((i + frame) % 4 == 0) for (k in 1..2) for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) led(c, x + dx * p * (.4f + .7f * k), y + dy * p * (.4f + .7f * k), p, .5f / k, rgb)
        }
    }

    /** The 17x17 breathing circle; [breath] 0..1 grows the bright middle. */
    fun breathDots(c: Canvas, size: Float, left: Float, top: Float, breath: Float) {
        val p = size / 17
        for (y in 0 until 17) for (x in 0 until 17) {
            val d = hypot(x - 8f, y - 8f)
            if (d < 7.6f) led(c, left + (x + .5f) * p, top + (y + .5f) * p, p, if (d < 2.5f + breath * 4) .9f else 0f)
        }
    }

    /** A drop on dark water: the light swells for a breath in and runs out in rings for a breath out. [t] 0..1 is one breath. */
    private fun ripple(c: Canvas, s: Float, t: Float) {
        val cols = 25
        val p = s * .82f / cols
        val left = s * .09f
        val inhale = .4f
        val swell = if (t < inhale) t / inhale else 1 - (t - inhale) / (1 - inhale)
        val soft = swell * swell * (3 - 2 * swell)
        for (y in 0 until cols) for (x in 0 until cols) {
            val d = hypot(x - 12f, y - 12f)
            if (d > 12.2f) continue
            val core = 1 / (1 + exp((d - 2.2f - 5.2f * soft) * 1.5f))
            val ring = if (t < inhale) 0f else { val r = 7 + (t - inhale) / (1 - inhale) * 7; exp(-(d - r) * (d - r) / 1.6f) * .8f * (1 - (t - inhale) / (1 - inhale) * .6f) }
            led(c, left + (x + .5f) * p, s * .02f + (y + .5f) * p, p, max(core, ring) * (1 - d / 40))
        }
    }

    private fun rippleWide(c: Canvas, w: Float, h: Float, t: Float) {
        val p = h / 15
        val cols = (w / p).toInt()
        val inhale = .4f
        val out = ((t - inhale) / (1 - inhale)).coerceAtLeast(0f)
        val swell = if (t < inhale) t / inhale else 1 - out
        val soft = swell * swell * (3 - 2 * swell)
        for (y in 0 until 15) for (x in 0 until cols) {
            val d = hypot(x - (cols - 1) / 2f, y - 7f)
            val core = 1 / (1 + exp((d - 1.6f - 4.6f * soft) * 1.5f))
            // The rings run on to both ends.
            val r = 5 + out * cols / 2
            val ring = if (out == 0f) 0f else exp(-(d - r) * (d - r) / 1.8f) * (1 - out * .7f)
            led(c, (w - cols * p) / 2 + (x + .5f) * p, (y + .5f) * p, p, max(core, ring))
        }
    }

    /** Columns and rows of the drawer widget: as many places as fit a finger, larger ones when [apps] and the "more" place need fewer. */
    fun grid(widthDp: Int, heightDp: Int, apps: Int): Pair<Int, Int> {
        val w = widthDp.takeIf { it > 0 } ?: FALLBACK_DP
        val h = heightDp.takeIf { it > 0 } ?: FALLBACK_DP
        val all = (1..(w / PLACE_DP).coerceIn(1, 6)).flatMap { c -> (1..(h / PLACE_DP).coerceIn(1, 6)).map { c to it } }
        val need = min(apps + 1, all.maxOf { it.first * it.second })
        return all.filter { it.first * it.second >= need }.maxWith(compareBy({ min(w / it.first, h / it.second) }, { -it.first * it.second }))
    }

    /** The apps in their places; the one after the last opens the whole drawer. */
    private fun drawer(context: Context, c: Canvas, w: Float, h: Float, data: WidgetData) {
        val (cols, rows) = data.grid
        val icon = min(w / cols, h / rows) * .74f
        val shown = data.drawer.take(cols * rows - 1)
        for (i in 0..shown.size) {
            c.save()
            c.translate(w / cols * (i % cols + .5f) - icon / 2, h / rows * (i / cols + .5f) - icon / 2)
            // A darker circle would vanish on the widget background, so it gets a lighter ring.
            Paints.get().let { it.color = 0xFF2A2A2A.toInt(); c.drawCircle(icon / 2, icon / 2, icon / 2 + icon * .02f, it) }
            if (i < shown.size) c.drawBitmap(shown[i].let { Icons.bitmap(context, icon.roundToInt(), it.pkg, it.label, it.asleep) }, 0f, 0f, null)
            else for (y in 0..2) for (x in 0..2) led(c, icon * (.29f + x * .21f), icon * (.29f + y * .21f), icon * .16f, .9f, if (x == 2 && y == 0) RED else WHITE)
            c.restore()
        }
    }

    /** A dot for each day of the month in rows of a week, gone ones dark, today red. */
    private fun month(c: Canvas, left: Float, top: Float, w: Float, h: Float, day: LocalDate) {
        val first = day.withDayOfMonth(1).dayOfWeek.value - 1
        val rows = (first + day.lengthOfMonth() + 6) / 7
        val px = w / 7
        val py = min(px, h / rows)
        for (d in 1..day.lengthOfMonth()) {
            val at = first + d - 1
            led(c, left + (at % 7 + .5f) * px, top + (at / 7 + .5f) * py, min(px, py) * 1.05f, when { d == day.dayOfMonth -> 1f; d < day.dayOfMonth -> .05f; else -> .55f }, if (d == day.dayOfMonth) RED else WHITE)
        }
    }

    private fun dateWide(context: Context, c: Canvas, w: Float, h: Float, day: LocalDate) {
        val locale = Locale.getDefault()
        val p = min(h * .1f, w * .4f / 11)
        val left = h * .16f
        val wide = DotGlyph.digits(day.dayOfMonth)[0].length * p
        digits(c, day.dayOfMonth, left + wide / 2, h / 2 - p * 3.5f, p)
        val x = left + wide + h * .14f
        val grid = min(h * 1.05f, w * .32f)
        val room = w - x - grid - h * .24f
        text(context, c, day.dayOfWeek.getDisplayName(TextStyle.FULL, locale), x, h * .46f, h * .17f, room, align = Paint.Align.LEFT)
        text(context, c, day.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), x, h * .7f, h * .17f, room, RED, Paint.Align.LEFT)
        month(c, w - grid - h * .12f, h * .14f, grid, h * .72f, day)
    }

    /** The day in large dots above its month. */
    private fun date(context: Context, c: Canvas, s: Float, day: LocalDate) {
        val locale = Locale.getDefault()
        text(context, c, day.dayOfWeek.getDisplayName(TextStyle.FULL, locale), s * .1f, s * .165f, s * .095f, s * .48f, align = Paint.Align.LEFT)
        text(context, c, day.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale), s * .9f, s * .165f, s * .095f, s * .3f, RED, Paint.Align.RIGHT)
        digits(c, day.dayOfMonth, s / 2, s * .215f, s * .05f)
        month(c, s * .1f, s * .63f, s * .8f, s * .32f, day)
    }

    /** The glass lying down: the light runs in from the left. */
    private fun glassWide(c: Canvas, w: Float, h: Float, level: Int, charging: Boolean) {
        val p = h / 13
        val cols = (w / p).toInt()
        val low = level <= 20 && !charging
        val dp = h * .06f
        val nw = DotGlyph.digits(level)[0].length * dp / 2 + dp
        val nh = dp * 4.3f
        val ox = (w - cols * p) / 2
        for (y in 0 until 13) for (x in 0 until cols) {
            val px = ox + (x + .5f) * p
            val py = (y + .5f) * p
            if (abs(px - w / 2) < nw && abs(py - h / 2) < nh) continue
            val surface = level.coerceIn(0, 100) / 100f * cols + sin(y * .8f) * .8f
            val bubble = charging && (x * 5 + y * 11) % 23 == 0
            val light = when { x >= surface -> 0f; x >= surface - 1 -> 1f; bubble -> .95f; else -> .18f + .44f * x / cols }
            led(c, px, py, p, light, if (low && x < surface) RED else WHITE)
        }
        digits(c, level, w / 2, h / 2 - dp * 3.5f, dp, if (low) RED else WHITE)
    }

    /** A round glass filled with light. Its surface is a wave; nearly empty it turns red, and charging lets bubbles rise. */
    private fun glass(c: Canvas, s: Float, level: Int, charging: Boolean) {
        val cols = 25
        val p = s * .94f / cols
        val o = s * .03f
        val low = level <= 20 && !charging
        // The dots of the glass stay away from the number.
        val dp = s * .036f
        val nw = DotGlyph.digits(level)[0].length * dp / 2 + dp * .7f
        val nh = dp * 4.2f
        for (y in 0 until cols) for (x in 0 until cols) {
            val d = hypot(x - 12f, y - 12f)
            if (d > 12.3f || abs(o + (x + .5f) * p - s / 2) < nw && abs(o + (y + .5f) * p - s / 2) < nh) continue
            val surface = 24 - level.coerceIn(0, 100) / 100f * 24 + sin(x * .55f) * .9f
            val rim = d > 11.4f
            val bubble = charging && y > surface && (x * 5 + y * 11) % 23 == 0
            val light = when {
                rim -> .5f
                y >= surface + 1 -> if (bubble) .95f else .2f + .42f * ((y - surface) / 24f).coerceIn(0f, 1f)
                y >= surface -> 1f
                else -> 0f
            }
            led(c, o + (x + .5f) * p, o + (y + .5f) * p, p, light, if (low && y >= surface) RED else WHITE)
        }
        digits(c, level, s / 2, s * .5f - dp * 3.5f, dp, if (low) RED else WHITE)
    }

    private fun countdownWide(context: Context, c: Canvas, w: Float, h: Float, day: Countdown?, today: LocalDate) {
        if (day == null) return text(context, c, context.getString(R.string.look_choose_day), w / 2, h * .56f, h * .16f, w * .84f)
        val left = day.left(today)
        val n = abs(left)
        val p = min(h * .085f, w * .4f / DotGlyph.digits(n)[0].length)
        val wide = DotGlyph.digits(n)[0].length * p
        digits(c, n, h * .16f + wide / 2, h * .13f, p, if (left == 0) RED else WHITE)
        val x = h * .3f + wide
        text(context, c, day.name, x, h * .37f, h * .18f, w - x - h * .16f, align = Paint.Align.LEFT)
        text(context, c, unit(context, left), x, h * .6f, h * .14f, w - x - h * .16f, 0xFFB8B8B8.toInt(), Paint.Align.LEFT)
        // The way so far, as a line of dots.
        val step = h * .085f
        val dots = ((w - h * .32f) / step).toInt()
        val lit = day.done(today) * dots
        for (i in 0 until dots) {
            val head = left > 0 && i == lit.toInt().coerceAtMost(dots - 1)
            led(c, h * .16f + (i + .5f) * step, h * .85f, step, if (head) 1f else if (i < lit) .85f else .06f, if (head) RED else WHITE)
        }
    }

    private fun unit(context: Context, left: Int) =
        if (left == 0) context.getString(R.string.look_day_is_here) else context.resources.getQuantityString(if (left > 0) R.plurals.look_days_left else R.plurals.look_days_ago, abs(left))

    /** The days left inside a ring that closes as the day comes nearer. */
    private fun countdown(context: Context, c: Canvas, s: Float, day: Countdown?, today: LocalDate) {
        if (day == null) return label(context, c, s, context.getString(R.string.look_choose_day))
        val left = day.left(today)
        val dots = 48
        val lit = day.done(today) * dots
        for (i in 0 until dots) {
            val a = i * 2 * PI.toFloat() / dots - PI.toFloat() / 2
            val head = left > 0 && i == lit.toInt().coerceAtMost(dots - 1)
            led(c, s / 2 + cos(a) * s * .44f, s / 2 + sin(a) * s * .44f, s * .052f, if (head) 1f else if (i < lit) .85f else .06f, if (head) RED else WHITE)
        }
        val n = abs(left)
        digits(c, n, s / 2, s * .27f, min(s * .045f, s * .56f / DotGlyph.digits(n)[0].length), if (left == 0) RED else WHITE)
        text(context, c, unit(context, left), s / 2, s * .68f, s * .072f, s * .6f, 0xFFB8B8B8.toInt())
        text(context, c, day.name, s / 2, s * .78f, s * .085f, s * .52f)
    }

    /** The user's photo as it is, or turned into dots: large where it is light, small where it is dark. */
    private fun photo(context: Context, c: Canvas, w: Float, h: Float, b: Bitmap?, dots: Boolean) {
        if (b == null) return text(context, c, context.getString(R.string.look_choose_photo), w / 2, h / 2, min(w, h) * .09f, w * .84f)
        val by = max(w / b.width, h / b.height)
        val x0 = (b.width - w / by) / 2
        val y0 = (b.height - h / by) / 2
        if (!dots) {
            c.scale(by, by)
            c.translate(-x0, -y0)
            c.drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            return
        }
        val cols = 46
        val p = max(w, h) / cols
        val nx = (w / p).toInt().coerceAtLeast(1)
        val ny = (h / p).toInt().coerceAtLeast(1)
        // Each dot takes the average of its field, which shrinking the picture does by itself.
        val cut = Bitmap.createBitmap(b, x0.toInt(), y0.toInt(), (w / by).toInt().coerceIn(1, b.width - x0.toInt()), (h / by).toInt().coerceIn(1, b.height - y0.toInt()))
        val small = generateSequence(cut) { if (it.width / 2 > nx && it.height / 2 > ny) Bitmap.createScaledBitmap(it, it.width / 2, it.height / 2, true) else null }.last().let { Bitmap.createScaledBitmap(it, nx, ny, true) }
        val px = IntArray(nx * ny).also { small.getPixels(it, 0, nx, 0, 0, nx, ny) }
        val lights = Tones.spread(px.map { (.299f * (it shr 16 and 255) + .587f * (it shr 8 and 255) + .114f * (it and 255)) / 255 })
        val ox = (w - nx * p) / 2
        val oy = (h - ny * p) / 2
        val paint = Paints.get()
        lights.forEachIndexed { i, l ->
            if (l < .03f) return@forEachIndexed
            paint.color = (WHITE and 0xFFFFFF) or (((.35f + .65f * l) * 255).toInt() shl 24)
            c.drawCircle(ox + (i % nx + .5f) * p, oy + (i / nx + .5f) * p, p * (.1f + .38f * l), paint)
        }
    }
}

/** Uses the whole range from dark to light, so a dull photo still reads in dots. The outermost points do not count. */
internal object Tones {
    fun spread(all: List<Float>): List<Float> {
        if (all.isEmpty()) return all
        val sorted = all.sorted()
        val lo = sorted[(all.size * .03f).toInt()]
        val hi = sorted[(all.size * .97f).toInt().coerceAtMost(all.size - 1)]
        if (hi - lo < .02f) return all
        return all.map { ((it - lo) / (hi - lo)).coerceIn(0f, 1f) }
    }
}
