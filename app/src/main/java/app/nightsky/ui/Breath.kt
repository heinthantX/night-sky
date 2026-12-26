package app.nightsky.ui

import android.os.SystemClock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.nightsky.R
import app.nightsky.Skipping
import app.nightsky.core.Gate
import kotlinx.coroutines.delay

private const val BREATH_MS = 30_000L

/** Holds a change that loosens a rule until the user has waited and confirmed it. */
class Guard(private val gate: Gate) {
    class Change(val apply: () -> Unit, val cancel: () -> Unit)

    var waiting by mutableStateOf<Change?>(null)
        private set

    fun ask(looser: Boolean, cancel: () -> Unit = {}, apply: () -> Unit) {
        // Nothing to protect while the pause is off, as during the first setup.
        if (looser && gate.settings.running) waiting = Change(apply, cancel) else apply()
    }

    fun close(confirmed: Boolean) {
        val change = waiting ?: return
        waiting = null
        if (confirmed) change.apply() else change.cancel()
    }
}

/** Also shows the dialog for the changes asked through it. */
@Composable
fun rememberGuard(gate: Gate): Guard {
    val guard = remember(gate) { Guard(gate) }
    val change = guard.waiting ?: return guard
    var left by remember(change) { mutableIntStateOf(Skipping.secondsLeft(BREATH_MS)) }
    LaunchedEffect(change) {
        val end = SystemClock.elapsedRealtime() + BREATH_MS
        while (left > 0) {
            delay(200)
            left = Skipping.secondsLeft(end - SystemClock.elapsedRealtime())
        }
    }
    AlertDialog(
        onDismissRequest = { guard.close(false) },
        title = { Text(stringResource(R.string.breath_title)) },
        text = { Text(if (left > 0) stringResource(R.string.breath_wait, left) else stringResource(R.string.breath_ready)) },
        confirmButton = {
            TextButton({ guard.close(true) }, enabled = left == 0) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton({ guard.close(false) }) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
    return guard
}
