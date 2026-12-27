package app.nightsky.core

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

enum class Outcome { BACK, WENT_IN, SKIPPED }
enum class Mood { CALM, SOSO, HEAVY }
enum class Reason { BORED, NEED, URGENT }
enum class Shuffle { MANUAL, UNLOCK, DAY, TURN_BACK }
/**
 * The pictures of the wallpaper and the pause. [dots] are the dot-matrix ones;
 * [bright] ones need a darker ground behind white text.
 */
enum class Scene(val dots: Boolean = false, val bright: Boolean = false) {
    AURORA, KOI, JELLY, HOLE, WHALE(bright = true), LAVA, CITY, CAT(bright = true), PAPER(bright = true), INK(bright = true),
    STARS(dots = true), MOON(dots = true), BOAT(dots = true), RAIN(dots = true), PEAKS(dots = true), PLANET(dots = true),
}

/** What the wallpaper and the pause show: a drawn [scene], or a picture of the user's own. [key] is what gets saved. */
data class Picture(val key: String) {
    constructor(scene: Scene) : this(scene.name)
    val scene: Scene? get() = Scene.entries.firstOrNull { it.name == key }
    /** A photo can have any colour, so it is treated as a bright one. */
    val bright: Boolean get() = scene?.bright ?: true
}

/** How the time looks on the first home page. */
enum class ClockFace { DOTS, THIN, STACKED, ANALOG, WORDS }

/** Part of the day; order is the row order of the week view. */
enum class Part { MORNING, MIDDAY, AFTERNOON, EVENING, NIGHT }

enum class CodeState { TYPING, WRONG, DONE }

data class Suggestion(val part: Part, val extraSeconds: Int, val topReason: Reason?)

/** Every decision that needs no Android class lives here, so it can be unit tested. */
object Rules {
    const val MAX_WAIT = 300
    const val MAX_SKIPS = 999
    const val UNLIMITED = -1
    const val CODE_LENGTH = 10
    const val MIN_EVENTS_FOR_TIP = 10
    const val TIP_SECONDS = 30
    private const val LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"

    /** A day runs from 04:00 to 04:00, so a late night still belongs to the evening before. */
    fun dayOf(t: LocalDateTime): LocalDate = t.minusHours(4).toLocalDate()

    fun partOf(hour: Int): Part = when (hour) {
        in 4..9 -> Part.MORNING
        in 10..13 -> Part.MIDDAY
        in 14..17 -> Part.AFTERNOON
        in 18..21 -> Part.EVENING
        else -> Part.NIGHT
    }

    fun waitSeconds(first: Int, step: Int, visit: Int, extra: Int): Int =
        (first.toLong() + step.toLong() * (visit - 1).coerceAtLeast(0) + extra).coerceIn(0, MAX_WAIT.toLong()).toInt()

    /** null = unlimited. */
    fun skipsLeft(limit: Int, used: Int): Int? = if (limit == UNLIMITED) null else (limit - used).coerceAtLeast(0)

    /** What the user typed as a daily limit; null when it is not a whole number from 0 to 999. */
    fun parseSkipLimit(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..MAX_SKIPS }

    fun newCode(random: Random = Random.Default): String =
        String(CharArray(CODE_LENGTH) { LETTERS[random.nextInt(LETTERS.length)] })

    fun checkCode(code: String, typed: String): CodeState {
        val t = typed.trim().lowercase()
        return when {
            t == code -> CodeState.DONE
            code.startsWith(t) -> CodeState.TYPING
            else -> CodeState.WRONG
        }
    }

    /** One change to try: the busiest part of the day, once there is enough data and it stands out. */
    fun suggest(events: List<PauseEvent>, extra: (Part) -> Int): Suggestion? {
        if (events.size < MIN_EVENTS_FOR_TIP) return null
        val (part, inPart) = events.groupBy { it.part }.maxByOrNull { it.value.size } ?: return null
        if (inPart.size * 100 < events.size * 30 || extra(part) > 0) return null
        val reason = events.mapNotNull { it.reason }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return Suggestion(part, TIP_SECONDS, reason)
    }

    /** Dots lit in the growing sky: the moods of the current constellation of 12. */
    fun constellation(moods: List<Mood>): List<Mood> =
        if (moods.isEmpty()) moods else moods.takeLast((moods.size - 1) % 12 + 1)
}
