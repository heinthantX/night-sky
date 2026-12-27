package app.nightsky.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.nightsky.Letters
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Space a list leaves free on the right for its letters. */
val RailWidth = 30.dp

/**
 * A to Z on the right edge of a list. Tap a letter or slide along them; [jump] gets the place of that
 * letter's first app. Faint letters have no app, and the finger skips to the closest one that has.
 * [first] is the place of the row at the top of the list; its letter stays marked while the list is scrolled.
 * Screen readers use the search instead, so the letters stay silent.
 */
@Composable
fun BoxScope.LetterRail(labels: List<String>, first: () -> Int, jump: suspend (Int) -> Unit) {
    val letters = remember(labels) { Letters.rail(labels) }
    if (letters.count { it.second != null } < 2) return
    val scope = rememberCoroutineScope()
    val touch = LocalHapticFeedback.current
    val go by rememberUpdatedState(jump)
    var held by remember(letters) { mutableIntStateOf(-1) }
    // Near the end of a list a letter cannot come to the top, so a chosen one stays marked until the list moves again.
    var chosen by remember(letters) { mutableStateOf<Pair<Int, Int>?>(null) }
    val topRow by rememberUpdatedState(first)
    val here by remember(letters) { derivedStateOf { topRow().let { at -> chosen?.takeIf { it.second == at }?.first ?: Letters.at(letters, at) } } }
    BoxWithConstraints(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(RailWidth).clearAndSetSemantics { }) {
        // Whole pixels: rounded up, the last letter would be cut off.
        val cell = with(LocalDensity.current) { minOf(22.dp.roundToPx(), constraints.maxHeight / letters.size).toDp() }
        val text = with(LocalDensity.current) { minOf(13.dp, cell * 0.78f).toSp() }
        val top = (maxHeight - cell * letters.size) / 2
        Column(
            Modifier.fillMaxHeight().width(RailWidth).pointerInput(letters, cell, top) {
                awaitEachGesture {
                    var job: Job? = null
                    fun follow(y: Float) {
                        val at = Letters.nearest(letters, ((y - top.toPx()) / cell.toPx()).toInt().coerceIn(letters.indices))
                        if (at == held) return
                        held = at
                        touch.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        job?.cancel()
                        job = letters[at].second?.let { scope.launch { go(it); withFrameNanos { }; chosen = at to topRow() } }
                    }
                    try {
                        val down = awaitFirstDown()
                        down.consume()
                        follow(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            follow(change.position.y)
                        }
                    } finally {
                        held = -1
                    }
                }
            }.offset(y = top),
        ) {
            letters.forEachIndexed { i, (letter, place) ->
                val on = i == if (held >= 0) held else here
                Box(Modifier.height(cell).width(RailWidth), Alignment.Center) {
                    if (on) Box(Modifier.requiredSize(minOf(24.dp, cell * 1.3f)).background(Red, CircleShape))
                    Text(letter, color = if (on) Color.Black else if (place != null) Color.White else Color(0xFF6A6A6A), fontSize = text, lineHeight = text, maxLines = 1)
                }
            }
        }
        letters.getOrNull(held)?.let { (letter, _) ->
            Box(
                Modifier.offset(x = (-58).dp, y = top + cell * held + cell / 2 - 30.dp).requiredSize(60.dp).background(Color.White, CircleShape),
                Alignment.Center,
            ) { Text(letter, color = Color(0xFF111111), style = MaterialTheme.typography.headlineMedium, maxLines = 1) }
        }
    }
}
