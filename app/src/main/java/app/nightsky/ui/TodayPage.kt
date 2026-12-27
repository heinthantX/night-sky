package app.nightsky.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.Looser
import app.nightsky.UseStore
import app.nightsky.R
import app.nightsky.Watch
import app.nightsky.core.Gate
import app.nightsky.core.Part
import app.nightsky.core.Suggestion
import app.nightsky.quiet.HeldStore

@Composable
fun TodayPage(gate: Gate, tick: Long) {
    val context = LocalContext.current
    val tip = remember(tick) { gate.suggestion() }
    val running = remember(tick) { gate.settings.running }
    val apps = installedApps(tick)
    var off by remember(tick) { mutableStateOf(Watch.offText(context)) }
    val guard = rememberGuard(gate)
    var confirm by rememberSaveable { mutableStateOf(false) }

    Page {
        val pause = @Composable {
            Card {
                SwitchRow(
                    stringResource(R.string.pause_on), running,
                    stringResource(if (running) R.string.pause_on_note else R.string.pause_off_note),
                ) { on -> guard.ask(Looser.switchedOff(running, on)) { Watch.setRunning(context, on) } }
            }
        }
        // While everything is off, that is the first thing to know; else the numbers are.
        if (!running) pause()
        off?.let { text ->
            Card {
                Text(text)
                LineButton(stringResource(R.string.ok)) {
                    Watch.prefs(context).edit().remove("off_from").apply()
                    off = null
                }
            }
        }
        HealthCard(tick)
        WeekView(gate, tick, apps)
        Heading(stringResource(R.string.tip_title))
        Tip(gate, tip)
        if (running) pause()
        Heading(stringResource(R.string.data_title))
        Note(stringResource(R.string.data_note))
        LineButton(stringResource(R.string.delete_data), Modifier.padding(top = 8.dp)) { confirm = true }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.delete_title)) },
        text = { Text(stringResource(R.string.delete_text)) },
        confirmButton = {
            TextButton({
                gate.deleteData()
                HeldStore.get(context).clear()
                UseStore.get(context).clear()
                Watch.prefs(context).edit().remove("baseline").remove("off_from").apply()
                confirm = false
            }) { Text(stringResource(R.string.delete_yes), color = Red) }
        },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}

@Composable
fun partName(part: Part) = stringResource(
    when (part) {
        Part.MORNING -> R.string.part_morning
        Part.MIDDAY -> R.string.part_midday
        Part.AFTERNOON -> R.string.part_afternoon
        Part.EVENING -> R.string.part_evening
        Part.NIGHT -> R.string.part_night
    },
)

@Composable
private fun Tip(gate: Gate, tip: Suggestion?) {
    if (tip == null) {
        Note(stringResource(R.string.tip_none))
        return
    }
    val part = partName(tip.part)
    Text(stringResource(R.string.tip_busy, part))
    tip.topReason?.let { Note(stringResource(R.string.tip_reason, reasonName(it))) }
    MainButton(stringResource(R.string.tip_apply, tip.extraSeconds, part), Modifier.padding(top = 8.dp)) {
        gate.settings.setExtra(tip.part, tip.extraSeconds)
    }
}
