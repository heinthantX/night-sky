package app.nightsky.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.nightsky.Looser
import app.nightsky.R
import app.nightsky.RecapReceiver
import app.nightsky.Watch
import app.nightsky.core.Gate
import app.nightsky.core.Part
import app.nightsky.core.Rules
import kotlin.math.roundToInt

@Composable
fun RulesPage(gate: Gate, tick: Long) {
    val first = remember(tick) { gate.settings.firstPause }
    val step = remember(tick) { gate.settings.stepPause }
    val minutes = remember(tick) { gate.settings.minutesInside }
    val extras = remember(tick) { Part.entries.associateWith { gate.settings.extra(it) } }
    val limit = remember(tick) { gate.settings.skipLimit }

    val guard = rememberGuard(gate)
    val context = LocalContext.current
    var recap by remember { mutableStateOf(RecapReceiver.enabled(context)) }

    Page {
        Title(stringResource(R.string.rules_title))
        Amount(stringResource(R.string.first_pause), first, R.string.unit_seconds, 5..120, 5) { new, back ->
            guard.ask(Looser.shorterWait(first, new), back) { gate.settings.firstPause = new }
        }
        Amount(stringResource(R.string.step_pause), step, R.string.unit_seconds, 0..60, 5) { new, back ->
            guard.ask(Looser.shorterWait(step, new), back) { gate.settings.stepPause = new }
        }
        Amount(stringResource(R.string.minutes_inside), minutes, R.string.unit_minutes, 1..60, 1) { new, back ->
            guard.ask(Looser.moreInside(minutes, new), back) { gate.settings.minutesInside = new }
        }
        Heading(stringResource(R.string.extra_title))
        Part.entries.forEach { part ->
            val extra = extras.getValue(part)
            Amount(partName(part), extra, R.string.unit_seconds, 0..120, 5) { new, back ->
                guard.ask(Looser.shorterWait(extra, new), back) { gate.settings.setExtra(part, new) }
            }
        }
        Heading(stringResource(R.string.skips_title))
        Skips(limit) { new, back -> guard.ask(Looser.moreSkips(limit, new), back) { gate.settings.skipLimit = new } }
        Heading(stringResource(R.string.recap_heading))
        SwitchRow(stringResource(R.string.recap_switch), recap) {
            recap = it
            RecapReceiver.setEnabled(context, it)
        }
    }
}

/** [onPick] is asked once, when the finger lifts; calling its second argument puts the slider back. */
@Composable
private fun Amount(label: String, value: Int, unit: Int, range: IntRange, step: Int, onPick: (Int, () -> Unit) -> Unit) {
    var shown by remember(value) { mutableIntStateOf(value) }
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(stringResource(unit, shown))
    }
    Slider(
        shown.toFloat(), { shown = (it / step).roundToInt() * step },
        Modifier.semantics { contentDescription = label },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        onValueChangeFinished = { if (shown != value) onPick(shown) { shown = value } },
    )
}

/** A typed number counts when the user presses Set or Done, not at every digit. */
@Composable
private fun Skips(limit: Int, onPick: (Int, () -> Unit) -> Unit) {
    val context = LocalContext.current
    val unlimited = limit == Rules.UNLIMITED
    // The last number is kept, so switching Unlimited off brings it back.
    val number = if (unlimited) Watch.prefs(context).getInt("last_skips", 2) else limit
    var typed by rememberSaveable(number) { mutableStateOf(number.toString()) }
    val parsed = Rules.parseSkipLimit(typed)
    fun keep(n: Int) = Watch.prefs(context).edit().putInt("last_skips", n).apply()
    fun pick(n: Int) {
        keep(number)
        onPick(n) { typed = number.toString() }
    }
    SwitchRow(stringResource(R.string.unlimited), unlimited) {
        keep(number)
        onPick(if (it) Rules.UNLIMITED else number) {}
    }
    val less = stringResource(R.string.fewer_skips)
    val more = stringResource(R.string.more_skips)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!unlimited) LineButton("-", Modifier.size(56.dp).semantics { contentDescription = less }) { pick((number - 1).coerceAtLeast(0)) }
        OutlinedTextField(
            typed, { typed = it },
            Modifier.weight(1f), enabled = !unlimited, singleLine = true, isError = parsed == null,
            label = { Text(stringResource(R.string.skips_per_day)) },
            supportingText = { if (parsed == null) Text(stringResource(R.string.skips_error, Rules.MAX_SKIPS)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { parsed?.let(::pick) }),
        )
        if (!unlimited) LineButton("+", Modifier.size(56.dp).semantics { contentDescription = more }) {
            pick((number + 1).coerceAtMost(Rules.MAX_SKIPS))
        }
    }
    if (!unlimited && parsed != null && parsed != number) MainButton(stringResource(R.string.set)) { pick(parsed) }
}
