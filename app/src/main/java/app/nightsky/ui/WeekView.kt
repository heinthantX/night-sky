package app.nightsky.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.R
import app.nightsky.WeekGrid
import app.nightsky.core.Outcome
import app.nightsky.core.Part
import app.nightsky.core.PauseEvent
import app.nightsky.core.Reason
import app.nightsky.core.Week
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Date

private val Grey = Color(0xFF8D8D8D)
private val LABEL = 96.dp
private val HEAD = 36.dp
private val CELL = 42.dp
private const val SHOWN = 12

private fun color(o: Outcome) = when (o) { Outcome.BACK -> Color.White; Outcome.WENT_IN -> Grey; Outcome.SKIPPED -> Red }

@Composable
private fun outcomeName(o: Outcome) = stringResource(
    when (o) { Outcome.BACK -> R.string.outcome_back; Outcome.WENT_IN -> R.string.outcome_in; Outcome.SKIPPED -> R.string.outcome_skipped },
)

/** One line for each day, a table of the times of day, and what happened in the chosen spot. Opens on today. */
@Composable
fun WeekView(week: Week) {
    val today = week.days.last()
    // The saved choice goes when a new day starts. An empty text is the whole week.
    var chosen by rememberSaveable(today.toString()) { mutableStateOf(today.toString()) }
    var part by rememberSaveable(today.toString()) { mutableStateOf<Part?>(null) }
    val day = week.days.firstOrNull { it.toString() == chosen }
    fun choose(d: LocalDate?, p: Part?) { chosen = d?.toString().orEmpty(); part = p }

    week.days.asReversed().forEach { d -> DayLine(dayName(d, today), week.on(d), d == day) { choose(d, null) } }
    DayLine(stringResource(R.string.whole_week), week.on(null), day == null) { choose(null, null) }

    Heading(stringResource(R.string.when_title))
    Note(stringResource(R.string.grid_note))
    Grid(week, today, day, part, ::choose)
    Details(week.on(day, part), listOfNotNull(day?.let { dayName(it, today) } ?: stringResource(R.string.whole_week), part?.let { partName(it) }).joinToString(", "))

    val events = week.on(day)
    val name = day?.let { dayName(it, today) } ?: stringResource(R.string.whole_week)
    Heading(stringResource(R.string.of_day, stringResource(R.string.outcomes_title), name))
    Outcome.entries.forEach { o -> CountRow(outcomeName(o), events.count { it.outcome == o }, color(o)) }
    Heading(stringResource(R.string.of_day, stringResource(R.string.why_title), name))
    Reason.entries.forEach { r -> CountRow(reasonName(r), events.count { it.reason == r }, Red) }
}

@Composable
private fun dayName(d: LocalDate, today: LocalDate): String =
    if (d == today) stringResource(R.string.today) else d.dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0])

@Composable
private fun summary(events: List<PauseEvent>): String {
    if (events.isEmpty()) return stringResource(R.string.day_none)
    val back = events.count { it.outcome == Outcome.BACK }
    return pluralStringResource(R.plurals.day_pauses, events.size, events.size) + ", " + stringResource(R.string.day_back, back)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayLine(name: String, events: List<PauseEvent>, chosen: Boolean, choose: () -> Unit) =
    Column(
        Modifier.fillMaxWidth().background(if (chosen) Color(0xFF2A2A2A) else Color.Transparent, RoundedCornerShape(14.dp))
            .selectable(chosen, role = Role.RadioButton, onClick = choose).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(name, Modifier.weight(1f), fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
            Text(summary(events), color = if (events.isEmpty()) Grey else Color.White)
        }
        // The whole week has too many for one line; its numbers say enough.
        if (events.size in 1..40) FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            events.sortedBy { it.outcome }.forEach { Dot(color(it.outcome), 7) }
        }
    }

/** Tap a circle, slide a finger over the table, or hover with a mouse: the spot under it is explained below. */
@Composable
private fun Grid(week: Week, today: LocalDate, day: LocalDate?, part: Part?, choose: (LocalDate?, Part?) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val most = remember(week) { Part.entries.maxOf { p -> week.days.maxOf { week.cell(p, it) } }.coerceAtLeast(1) }
    val pick by rememberUpdatedState { at: Offset, width: Float, label: Float, head: Float, cell: Float ->
        WeekGrid.at(at.x, at.y, width, label, head, cell, week.days.size)?.let { (d, p) -> choose(week.days[d], p) }
    }
    Column(
        Modifier.fillMaxWidth()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pick(change.position, size.width.toFloat(), LABEL.toPx(), HEAD.toPx(), CELL.toPx())
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Enter || event.type == PointerEventType.Move && event.changes.none { it.pressed })
                            pick(event.changes[0].position, size.width.toFloat(), LABEL.toPx(), HEAD.toPx(), CELL.toPx())
                    }
                }
            },
    ) {
        Row(Modifier.fillMaxWidth().height(HEAD)) {
            Box(Modifier.width(LABEL))
            week.days.forEach { d ->
                val name = dayName(d, today)
                Box(
                    Modifier.weight(1f).height(HEAD).background(if (d == day) Tint else Color.Transparent, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .selectable(d == day && part == null, role = Role.RadioButton) { choose(d, null) }.semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), fontWeight = if (d == day) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
                }
            }
        }
        Part.entries.forEach { p ->
            val row = partName(p)
            // A fixed height, since a sliding finger is measured against it.
            Row(Modifier.fillMaxWidth().height(CELL), verticalAlignment = Alignment.CenterVertically) {
                Text(row, Modifier.width(LABEL), maxLines = 1, overflow = TextOverflow.Ellipsis)
                week.days.forEach { d ->
                    val n = week.cell(p, d)
                    val here = d == day && p == part
                    val says = dayName(d, today) + ", " + row + ": " + summary(week.on(d, p))
                    Box(
                        Modifier.weight(1f).height(CELL).background(if (d == day) Tint else Color.Transparent)
                            .selectable(here, role = Role.RadioButton) { choose(d, p) }.semantics { contentDescription = says },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (here) Box(Modifier.size(38.dp).border(2.dp, Color.White, CircleShape))
                        if (n == 0) Dot(Color(0xFF6A6A6A), 4)
                        else Box(Modifier.size((20f + 12f * n / most).dp).background(if (p == Part.NIGHT) Red else Color.White, CircleShape), contentAlignment = Alignment.Center) {
                            Text("$n", color = Color(0xFF111111), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private val Tint = Color(0xFF1E1E1E)

@Composable
private fun Details(events: List<PauseEvent>, title: String) {
    val context = LocalContext.current
    val apps = installedApps(Unit)
    val names = remember(apps) { apps.orEmpty().associate { it.pkg to it.label } }
    val clock = remember { DateFormat.getTimeFormat(context) }
    Card {
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(title, fontWeight = FontWeight.Bold)
            Note(summary(events))
        }
        // The newest first; a long week is cut, the rest is one tap on a day away.
        events.asReversed().take(SHOWN).forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dot(color(e.outcome))
                Column(Modifier.weight(1f)) {
                    Text(names[e.pkg] ?: e.pkg)
                    Note(listOfNotNull(outcomeName(e.outcome), e.reason?.let { reasonName(it) }).joinToString(": "))
                }
                Text(clock.format(Date(e.at)), color = Soft)
            }
        }
        if (events.size > SHOWN) Note(stringResource(R.string.day_more, events.size - SHOWN))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountRow(label: String, n: Int, color: Color) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, Modifier.weight(1f))
        Text("$n", fontWeight = FontWeight.Bold)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(n.coerceAtMost(120)) { Dot(color) }
    }
}
