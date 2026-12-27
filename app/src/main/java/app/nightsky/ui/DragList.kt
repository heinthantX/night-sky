package app.nightsky.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.nightsky.R
import app.nightsky.core.HomePages

private val grip = List(7) { y -> if (y % 2 == 1) "..1.1.." else "......." }

/**
 * A short list the user sorts by dragging: at once by the dots on the right, or after a long press
 * anywhere on the row. The order is given to [save] once, when the finger lifts.
 */
@Composable
fun <T> DragList(items: List<T>, key: (T) -> Any, save: (List<T>) -> Unit, row: @Composable (T) -> Unit) {
    // A new list makes a new state, so the gestures below start again with it; else they would save the old list.
    var order by remember(items) { mutableStateOf(items) }
    var held by remember { mutableStateOf<Any?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val touch = LocalHapticFeedback.current
    val store by rememberUpdatedState(save)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)

    fun move(from: Int, to: Int) {
        val next = HomePages.move(order, from, to)
        if (next != order) { order = next; store(next) }
    }
    val from = order.indexOfFirst { key(it) == held }
    val to = if (from < 0) from else HomePages.dropIndex(order.map { heights[key(it)] ?: 0 }, from, dy)

    Column(Modifier.fillMaxWidth()) {
        order.forEachIndexed { i, item ->
            val id = key(item)
            key(id) {
                fun start() { held = id; dy = 0f; touch.performHapticFeedback(HapticFeedbackType.LongPress) }
                fun drop() {
                    val at = order.indexOfFirst { key(it) == held }
                    if (at >= 0) move(at, HomePages.dropIndex(order.map { heights[key(it)] ?: 0 }, at, dy))
                    held = null
                    dy = 0f
                }
                fun cancel() { held = null; dy = 0f }
                val room = when {
                    from < 0 || i == from -> 0
                    i in (from + 1)..to -> -(heights[held] ?: 0)
                    i in to..<from -> heights[held] ?: 0
                    else -> 0
                }
                // Rows glide while one is held; at the drop the new order is already in place.
                val shift by animateFloatAsState(room.toFloat(), if (from < 0) snap() else spring(), label = "room")
                val lifted = i == from
                Row(
                    Modifier.fillMaxWidth().zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) dy else if (from < 0) 0f else shift }
                        .background(if (lifted) Color(0xFF2E2E2E) else Color.Transparent, RoundedCornerShape(16.dp))
                        .onSizeChanged { heights[id] = it.height }
                        .heightIn(min = 60.dp)
                        .semantics {
                            customActions = listOfNotNull(
                                if (i > 0) CustomAccessibilityAction(up) { move(i, i - 1); true } else null,
                                if (i < order.lastIndex) CustomAccessibilityAction(down) { move(i, i + 1); true } else null,
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Not on the whole row: a finger resting on the dots would start both gestures, and one ends the other.
                    Box(
                        Modifier.weight(1f).pointerInput(id, items) {
                            detectDragGesturesAfterLongPress({ start() }, { drop() }, { cancel() }) { change, by -> change.consume(); dy += by.y }
                        },
                    ) { row(item) }
                    if (order.size > 1) Box(
                        Modifier.size(48.dp).pointerInput(id, items) {
                            detectVerticalDragGestures({ start() }, { drop() }, { cancel() }) { change, by -> change.consume(); dy += by }
                        },
                        Alignment.Center,
                    ) { DotIcon(grip, Color(0xFFBBBBBB)) }
                }
            }
        }
    }
}
