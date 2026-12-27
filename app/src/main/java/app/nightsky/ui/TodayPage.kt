package app.nightsky.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.Looser
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.Watch
import app.nightsky.core.Gate
import app.nightsky.core.Part
import app.nightsky.core.Suggestion
import app.nightsky.quiet.HeldStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun TodayPage(gate: Gate, tick: Long) {
    val context = LocalContext.current
    val week = remember(tick) { gate.week() }
    val tip = remember(tick) { gate.suggestion() }
    val running = remember(tick) { gate.settings.running }
    val turned = remember(tick) { gate.turnedBackToday() }
    var off by remember(tick) { mutableStateOf(Watch.offText(context)) }
    val guard = rememberGuard(gate)
    var confirm by rememberSaveable { mutableStateOf(false) }

    Page {
        Title(stringResource(R.string.today_title))
        Card {
            SwitchRow(
                stringResource(R.string.pause_on), running,
                stringResource(if (running) R.string.pause_on_note else R.string.pause_off_note),
            ) { on -> guard.ask(Looser.switchedOff(running, on)) { Watch.setRunning(context, on) } }
        }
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
        Card {
            Text(pluralStringResource(R.plurals.turned_today, turned, turned))
            TimeInSleepingApps(gate, tick)
        }
        Title(stringResource(R.string.week_title))
        if (week.events.isEmpty()) Note(stringResource(R.string.week_empty)) else WeekView(week)
        Heading(stringResource(R.string.tip_title))
        Tip(gate, tip)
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
                Watch.prefs(context).edit().remove("baseline").remove("off_from").apply()
                confirm = false
            }) { Text(stringResource(R.string.delete_yes), color = Red) }
        },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel), color = Color.White) } },
    )
}

@Composable
private fun TimeInSleepingApps(gate: Gate, tick: Long) {
    val context = LocalContext.current
    val times by produceState<Pair<Long, Long?>?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            if (!Phone.hasUsageAccess(context)) return@withContext null
            val asleep = Phone.apps(context).map { it.pkg }.filter(gate::isAsleep)
            val today = Phone.usedToday(context)
            val before = Watch.prefs(context).getString("baseline", null)?.let(app.nightsky.Watching::decodeTimes)
            asleep.sumOf { today[it] ?: 0 } to before?.let { b -> asleep.sumOf { b[it] ?: 0 } }
        }
    }
    val (today, before) = times ?: return
    Text(stringResource(R.string.minutes_today, (today / 60_000).toInt()))
    if (before != null) Note(stringResource(R.string.minutes_before, (before / 60_000).toInt()))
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
