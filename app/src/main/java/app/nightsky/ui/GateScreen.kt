package app.nightsky.ui

import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.nightsky.Breath
import app.nightsky.GateActivity
import app.nightsky.R
import app.nightsky.Skipping
import app.nightsky.Step
import app.nightsky.core.Mood
import app.nightsky.core.Reason
import app.nightsky.look.DotGlyph
import app.nightsky.look.Frame
import app.nightsky.look.SkyArt

/** A water level below the screen. */
private const val GONE = -0.12f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GateScreen(a: GateActivity) {
    var time by remember { mutableFloatStateOf(0f) }
    var left by remember { mutableLongStateOf(a.remainingMs()) }
    val still = remember { a.reducedMotion() }
    val picture = remember { a.gate.settings.picture }
    val moods = remember { a.gate.constellation() }
    val art = remember { SkyArt(a) }
    // The picture goes on over all steps; the wave comes with the breathing and drains away after it.
    val opened = remember { SystemClock.elapsedRealtime() }
    var clock by remember { mutableFloatStateOf(0f) }
    var water by remember { mutableFloatStateOf(GONE) }
    LaunchedEffect(a.step) {
        val begin = SystemClock.elapsedRealtime()
        while (true) {
            withFrameMillis { }
            val now = (SystemClock.elapsedRealtime() - begin) / 1000f
            // 25 frames a second is smooth for these pictures and much lighter than every frame.
            if (now - time >= 0.04f || now < time) {
                time = now
                val before = clock
                clock = (SystemClock.elapsedRealtime() - opened) / 1000f
                val goal = if (a.step == Step.BREATHE) SkyArt.level(Breath.full(now)) else GONE
                water += (goal - water) * ((clock - before) * 5f).coerceIn(0f, 1f)
            }
            left = a.remainingMs()
            if (a.step == Step.BREATHE && left <= 0) a.waited()
        }
    }
    val view = LocalView.current
    // Only the countdown keeps the screen on; a phone put down afterwards may sleep.
    SideEffect { view.keepScreenOn = a.step == Step.BREATHE }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The picture stays in the upper part, so the words and buttons never cover it.
        NativeCanvas(Modifier.fillMaxWidth().fillMaxHeight(0.72f)) { canvas, w, h ->
            val breathing = a.step == Step.BREATHE && !still
            val wave = if (still || water < GONE + 0.02f) null else water
            val full = if (wave == null) 0f else ((water - SkyArt.level(0f)) / (SkyArt.level(1f) - SkyArt.level(0f))).coerceIn(0f, 1f)
            val at = SkyArt.STILL_SECONDS + if (still) 0f else clock
            art.draw(canvas, w, h, Frame(picture, at, if (breathing) Breath.curve(time) else 0.3f, moods, zoom = 1f + 0.14f * full, water = wave))
        }
        // It fades into the black below, also when the words under it are few.
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.72f).background(Brush.verticalGradient(0.72f to Color.Transparent, 1f to Color.Black)))
        if (a.step == Step.BREATHE) SkipButton(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp), a::startSkip)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 1f to Color.Black))
                .navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 60.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val none = a.step == Step.REASON && a.gate.skipsLeft() == 0
            val minutes = a.gate.settings.minutesInside
            val title = when (a.step) {
                Step.BREATHE -> stringResource(if (Breath.isIn(time)) R.string.gate_in else R.string.gate_out)
                Step.CHOOSE -> stringResource(R.string.gate_want)
                Step.MOOD -> stringResource(R.string.gate_feel)
                Step.REASON -> stringResource(if (none) R.string.gate_no_skips else R.string.gate_why)
                Step.CODE -> a.code
            }
            val sub = when (a.step) {
                Step.BREATHE -> stringResource(R.string.gate_seconds, Skipping.secondsLeft(left))
                Step.CHOOSE -> stringResource(R.string.gate_tap_away, a.appName)
                Step.MOOD -> stringResource(R.string.gate_mood_sub)
                Step.REASON -> reasonNote(a.gate.skipsLeft(), Skipping.secondsLeft(left))
                Step.CODE -> stringResource(if (a.wrongCode) R.string.gate_wrong else R.string.gate_type)
            }
            Text(
                title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.graphicsLayer {
                    // The words swell and fade with the picture.
                    if (a.step != Step.BREATHE || still) return@graphicsLayer
                    val breath = Breath.full(time)
                    scaleX = 0.9f + 0.3f * breath
                    scaleY = scaleX
                    alpha = 0.6f + 0.4f * breath
                },
            )
            Text(sub, color = Soft, textAlign = TextAlign.Center)
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (a.step) {
                    Step.BREATHE -> MainButton(stringResource(R.string.gate_turn_now), onClick = a::askMood)
                    Step.CHOOSE -> {
                        MainButton(stringResource(R.string.gate_turn), onClick = a::askMood)
                        LineButton(pluralStringResource(R.plurals.gate_go_in, minutes, minutes), onClick = a::goIn)
                    }
                    Step.MOOD -> {
                        MoodDot(stringResource(R.string.mood_calm), Color.White) { a.turnBack(Mood.CALM) }
                        MoodDot(stringResource(R.string.mood_soso), Color(0xFF8D8D8D)) { a.turnBack(Mood.SOSO) }
                        MoodDot(stringResource(R.string.mood_heavy), Red) { a.turnBack(Mood.HEAVY) }
                    }
                    Step.REASON -> {
                        if (!none) Reason.entries.forEach { r -> LineButton(reasonName(r)) { a.choose(r) } }
                        MainButton(stringResource(R.string.gate_keep_waiting), onClick = a::keepWaiting)
                    }
                    Step.CODE -> {
                        AndroidView({ a.codeField(it).apply {
                            requestFocus()
                            postDelayed({ context.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0) }, 200)
                        } }, Modifier.fillMaxWidth(), update = { field ->
                            // A new code starts from an empty box.
                            if (field.tag != a.code) { field.tag = a.code; field.text.clear() }
                        })
                        MainButton(stringResource(R.string.gate_keep_waiting), onClick = a::keepWaiting)
                    }
                }
            }
        }
    }
}

@Composable
fun reasonName(r: Reason) = stringResource(
    when (r) {
        Reason.BORED -> R.string.reason_bored
        Reason.NEED -> R.string.reason_need
        Reason.URGENT -> R.string.reason_urgent
    },
)

@Composable
private fun reasonNote(skips: Int?, seconds: Int) = when {
    skips == 0 -> stringResource(R.string.gate_no_skips_sub)
    seconds < Skipping.WAIT_IS_FASTER_S -> stringResource(R.string.gate_faster, seconds)
    skips == null -> stringResource(R.string.gate_unlimited)
    else -> pluralStringResource(R.plurals.gate_skips_left, skips, skips)
}

@Composable
private fun MoodDot(name: String, color: Color, onClick: () -> Unit) =
    Column(
        Modifier.widthIn(min = 72.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(44.dp).background(color, CircleShape))
        Text(name)
    }

/** A tiny dot X that has to be held for 3 seconds; letting go starts again. */
@Composable
private fun SkipButton(modifier: Modifier, onDone: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val label = stringResource(R.string.gate_skip_label)
    val glyph = with(LocalDensity.current) { 14.dp.toPx() }
    LaunchedEffect(holding) {
        progress = 0f
        if (!holding) return@LaunchedEffect
        val begin = SystemClock.elapsedRealtime()
        while (progress < 1f) {
            withFrameMillis { }
            progress = ((SystemClock.elapsedRealtime() - begin).toFloat() / Skipping.HOLD_MS).coerceAtMost(1f)
        }
        holding = false
        onDone()
    }
    NativeCanvas(
        modifier.size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    holding = true
                    tryAwaitRelease()
                    holding = false
                })
            }
            .semantics {
                contentDescription = label
                // Screen readers cannot hold: activating starts the same 3 seconds, activating again stops them.
                onClick { holding = !holding; true }
            },
    ) { canvas, w, h ->
        DotGlyph.draw(canvas, DotGlyph.CLOSE, (w - glyph) / 2, (h - glyph) / 2, glyph, 0xFF8A8A8A.toInt(), progress)
    }
}
