package app.nightsky.home

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nightsky.core.ClockFace
import app.nightsky.look.DotGlyph
import app.nightsky.ui.NativeCanvas
import app.nightsky.ui.Red
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Keeps white words readable on a colourful picture. */
val OnPicture = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 2f), 14f)

/** The time in the user's chosen face, with the date below. */
@Composable
fun Clock(face: ClockFace) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val life = LocalLifecycleOwner.current
    // The wait stands still while the phone sleeps, so the time is read again each time the screen comes back.
    LaunchedEffect(life) {
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = LocalDateTime.now()
                // A short step also follows a changed clock or time zone.
                delay(1_000L * (if (now.second >= 50) 1 else 10))
            }
        }
    }
    val hour = now.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH" else "hh"))
    val minute = now.format(DateTimeFormatter.ofPattern("mm"))
    val time = "$hour:$minute"
    val says = Modifier.semantics { contentDescription = time }
    when (face) {
        ClockFace.DOTS -> {
            val rows = remember(time) { clockRows(time) }
            NativeCanvas(says.padding(top = 12.dp).width(236.dp).height(236.dp * rows.size / rows[0].length)) { canvas, w, _ ->
                DotGlyph.draw(canvas, rows, 0f, 0f, w, android.graphics.Color.WHITE)
            }
        }
        ClockFace.THIN -> Text(time, says, style = big(92.dp, 1f).copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Thin))
        ClockFace.STACKED -> {
            val style = big(128.dp, 0.78f).copy(fontFamily = MaterialTheme.typography.headlineLarge.fontFamily)
            // One text, so the two lines stand as close as the line height says.
            Text(buildAnnotatedString { append(hour + "\n"); withStyle(SpanStyle(Red)) { append(minute) } }, says, style = style)
        }
        ClockFace.ANALOG -> Hands(now.toLocalTime(), says)
        ClockFace.WORDS -> Text(ClockWords.say(now.hour, now.minute), style = big(40.dp, 1.15f).copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily))
    }
    val locale = LocalConfiguration.current.locales[0]
    Text(
        now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)),
        Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge.copy(color = Color.White, shadow = OnPicture),
    )
}

/** Clock faces keep their size when the phone's text size is large, so they never leave the screen. */
@Composable
private fun big(size: Dp, line: Float): TextStyle = with(LocalDensity.current) {
    TextStyle(color = Color.White, fontSize = size.toSp(), lineHeight = (size * line).toSp(), shadow = OnPicture)
}

/** A round clock: one dot a minute, larger ones on the hours, and a red dot in the middle. */
@Composable
private fun Hands(time: LocalTime, modifier: Modifier) = Canvas(modifier.padding(top = 12.dp).size(196.dp)) {
    val r = size.width / 2
    fun at(turn: Float, far: Float) = center + Offset(sin(turn * 2 * PI).toFloat(), -cos(turn * 2 * PI).toFloat()) * (r * far)
    val passed = time.minute
    for (i in 0 until 60) {
        val hour = i % 5 == 0
        drawCircle(Color.White.copy(alpha = if (hour) 1f else if (i <= passed) 0.75f else 0.35f), if (hour) r * 0.034f else r * 0.016f, at(i / 60f, 0.95f))
    }
    val minutes = time.minute / 60f
    drawLine(Color.White, center, at((time.hour % 12 + minutes) / 12f, 0.5f), r * 0.075f, StrokeCap.Round)
    drawLine(Color.White, center, at(minutes, 0.78f), r * 0.045f, StrokeCap.Round)
    drawCircle(Red, r * 0.07f, center)
}

/** The exact time as people say it, always on two lines, so nothing below moves when the minute changes. */
internal object ClockWords {
    private val ones = listOf(
        "", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen",
        "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )

    fun say(hour: Int, minute: Int): String {
        val past = minute <= 30
        val name = ones[((if (past) hour else hour + 1) + 11) % 12 + 1]
        val left = if (past) minute else 60 - minute
        val side = if (past) "past" else "to"
        return "It's " + when {
            left == 0 -> "$name\no'clock"
            left == 15 -> "quarter\n$side $name"
            left == 30 -> "half\n$side $name"
            left % 5 == 0 -> "${number(left)}\n$side $name"
            else -> "${number(left)}\n${if (left == 1) "minute" else "minutes"} $side $name"
        }
    }

    private fun number(n: Int) = if (n < 20) ones[n] else if (n == 20) "twenty" else "twenty-" + ones[n - 20]
}

/** "02:56" as rows of dots; one empty column between signs. */
internal fun clockRows(time: String): List<String> {
    val signs = time.map { ch -> if (ch == ':') List(7) { y -> if (y == 2 || y == 4) "1" else "." } else DotGlyph.digits(ch.digitToInt()) }
    return List(7) { y -> signs.joinToString(".") { it[y] } }
}
