package app.nightsky.ui

import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nightsky.AppItem
import app.nightsky.DayUse
import app.nightsky.R
import app.nightsky.Session
import app.nightsky.Usage
import app.nightsky.UseStore
import app.nightsky.core.Gate
import app.nightsky.core.Outcome
import app.nightsky.core.Part
import app.nightsky.core.PauseEvent
import app.nightsky.core.Reason
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Grey = Color(0xFF8D8D8D)
private val NAME = 92.dp
private const val FIRST_ROWS = 6
private const val FIRST_PAUSES = 8

private fun color(o: Outcome) = when (o) { Outcome.BACK -> Color.White; Outcome.WENT_IN -> Grey; Outcome.SKIPPED -> Red }

@Composable
private fun outcomeName(o: Outcome) = stringResource(
    when (o) { Outcome.BACK -> R.string.outcome_back; Outcome.WENT_IN -> R.string.outcome_in; Outcome.SKIPPED -> R.string.outcome_skipped },
)

/** "1 h 20 min", for text and for screen readers. */
@Composable
private fun long(ms: Long): String {
    val m = (ms / 60_000).toInt()
    return when {
        m >= 60 && m % 60 == 0 -> stringResource(R.string.time_h, m / 60)
        m >= 60 -> stringResource(R.string.time_hm, m / 60, m % 60)
        else -> stringResource(R.string.time_m, m)
    }
}

/** The same in a small cell: "1h20" or "45". */
@Composable
private fun short(ms: Long): String {
    val m = ((ms + 30_000) / 60_000).toInt()
    return if (m >= 60) stringResource(R.string.time_cell, m / 60, m % 60) else "$m"
}

@Composable
private fun dayName(d: LocalDate, today: LocalDate, style: TextStyle = TextStyle.FULL): String =
    if (d == today) stringResource(R.string.today) else d.dayOfWeek.getDisplayName(style, LocalConfiguration.current.locales[0])

/**
 * The week at a glance: how long, which day, then one table of apps and times. Everything below the day bars belongs to
 * the chosen day, or to the whole week. Opens on today.
 */
@Composable
fun WeekView(gate: Gate, tick: Long, apps: List<AppItem>?) {
    val context = LocalContext.current
    val week = remember(tick) { gate.week() }
    val today = week.days.last()
    val use by produceState<List<DayUse?>?>(null, tick) { value = withContext(Dispatchers.IO) { UseStore.get(context).read(week.days) } }
    // The saved choice goes when a new day starts. An empty text is the whole week.
    var chosen by rememberSaveable(today.toString()) { mutableStateOf(today.toString()) }
    var pauses by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable(chosen) { mutableStateOf<String?>(null) }
    val at = week.days.indexOfFirst { it.toString() == chosen }
    val day = week.days.getOrNull(at)
    val days = use?.takeIf { apps != null } ?: return Note(stringResource(R.string.loading), Modifier.padding(vertical = 24.dp))

    val names = remember(apps) { apps.orEmpty().associateBy { it.pkg } }
    val asleep = remember(tick, apps) { names.keys.filter(gate::isAsleep).toSet() }
    val sums = remember(days, asleep) { days.map { Usage.sum(it, asleep::contains) } }

    Head(sums, at, week.on(day), if (day == null) stringResource(R.string.whole_week) else dayName(day, today))
    Bars(week.days, today, sums, at) { chosen = it?.toString().orEmpty() }

    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.table_minutes), !pauses) { pauses = false }
        Chip(stringResource(R.string.table_pauses), pauses) { pauses = true }
    }
    val table = remember(days, week, at, pauses, all, asleep, names) {
        // An app without a name is not one the user opens: the home screen, Android's own dialogs.
        val wanted = { p: String -> p in names && (all || p in asleep) }
        if (pauses) Usage.pauses(week.events, week.days, day) else if (day != null) Usage.minutes(days[at], wanted) else Usage.minutes(days, wanted)
    }
    val unknown = !pauses && day != null && days[at] == null
    if (unknown) Note(stringResource(R.string.day_unknown))
    else if (table.rows.isEmpty()) Note(stringResource(if (pauses) R.string.no_pauses else if (all) R.string.no_minutes_all else R.string.no_minutes))
    else {
        table.top?.takeIf { !pauses || table.most > 1 }?.let { (row, i) ->
            val app = names[row.pkg]?.label ?: row.pkg
            val time = if (day != null) partName(Part.entries[i]) else dayName(week.days[i], today)
            val much = if (pauses) pluralStringResource(R.plurals.day_pauses, table.most.toInt(), table.most.toInt()) else long(table.most)
            Text(stringResource(if (pauses) R.string.insight_pauses else R.string.insight, app, time, much), Modifier.padding(vertical = 6.dp))
        }
        val heads = if (day != null) listOf("4–10", "10–14", "14–18", "18–22", "22–4") else week.days.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, LocalConfiguration.current.locales[0]).take(2) }
        val spoken = if (day != null) Part.entries.map { partName(it) } else week.days.map { dayName(it, today) }
        UseTable(table, heads, spoken, pauses, names, open, { open = if (open == it) null else it }) { pkg ->
            AppDetails(week.on(day).filter { it.pkg == pkg }, day, pkg, tick)
        }
    }
    if (!pauses) SwitchRow(stringResource(R.string.table_all), all) { all = it }
    Outcomes(week.on(day))
}

/** The one number of the day, and how it compares. */
@Composable
private fun Head(sums: List<Long?>, at: Int, events: List<PauseEvent>, name: String) = Card {
    val back = events.count { it.outcome == Outcome.BACK }
    val now = if (at < 0) sums.filterNotNull().takeIf { it.isNotEmpty() }?.sum() else sums[at]
    Text(stringResource(R.string.head_title, name), color = Soft)
    Text(now?.let { long(it) } ?: stringResource(R.string.head_unknown), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp, lineHeight = 50.sp))
    if (at < 0) sums.filterNotNull().let { if (it.size > 1) Text(stringResource(R.string.head_average, long(it.average().toLong()))) }
    else {
        // Other days only: a day must not be compared with itself, and today is not over yet.
        val usual = Usage.usual(sums.filterIndexed { i, _ -> i != at && i != sums.lastIndex })
        if (now != null && usual != null) {
            val more = now - usual
            val text = when {
                kotlin.math.abs(more) < 60_000 -> stringResource(R.string.head_same)
                more > 0 -> stringResource(R.string.head_more, long(more))
                at == sums.lastIndex -> stringResource(R.string.head_left, long(-more))
                else -> stringResource(R.string.head_less, long(-more))
            }
            Text(text, color = if (more >= 60_000) Red else Color.White)
        }
    }
    if (events.isNotEmpty()) Text(pluralStringResource(R.plurals.head_back, events.size, back, events.size), color = Soft)
}

/** Seven bars to choose a day, and the whole week. */
@Composable
private fun Bars(days: List<LocalDate>, today: LocalDate, sums: List<Long?>, at: Int, choose: (LocalDate?) -> Unit) {
    val most = sums.maxOf { it ?: 0 }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
        days.forEachIndexed { i, d ->
            val on = i == at
            val name = dayName(d, today)
            val sum = sums[i]
            val says = name + ", " + (sum?.let { long(it) } ?: stringResource(R.string.head_unknown))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0xFF2A2A2A) else Color.Transparent)
                    .selectable(on, role = Role.Tab) { choose(d) }.semantics { contentDescription = says }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(sum?.let { short(it) } ?: "–", Modifier.clearAndSetSemantics { }, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, color = if (on) Color.White else Soft)
                Box(Modifier.height(72.dp), Alignment.BottomCenter) {
                    if (sum == null) Box(Modifier.size(22.dp, 8.dp).border(1.dp, Grey, RoundedCornerShape(4.dp)))
                    else Box(Modifier.width(22.dp).height((6 + 66 * sum / most).toInt().dp).background(if (on) Red else Color(0xFF6A6A6A), RoundedCornerShape(6.dp)))
                }
                Text(
                    d.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, LocalConfiguration.current.locales[0]), Modifier.clearAndSetSemantics { },
                    fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
    Row(Modifier.padding(top = 8.dp)) { Chip(stringResource(R.string.whole_week), at < 0) { choose(if (at < 0) today else null) } }
}

/** Apps down, times across. The more, the brighter; the highest one is red. Tapping an app opens its details in place. */
@Composable
private fun UseTable(
    table: Usage.Table, heads: List<String>, spoken: List<String>, counts: Boolean, names: Map<String, AppItem>,
    open: String?, toggle: (String) -> Unit, details: @Composable (String) -> Unit,
) = Column(Modifier.fillMaxWidth().animateContentSize()) {
    var more by rememberSaveable { mutableStateOf(false) }
    val small = heads.size > 5
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 6.dp, bottom = 4.dp).clearAndSetSemantics { }, Arrangement.spacedBy(3.dp)) {
        Text(if (counts) stringResource(R.string.table_pauses) else stringResource(R.string.table_unit), Modifier.width(NAME), color = Soft, fontSize = 12.sp)
        heads.forEach { Text(it, Modifier.weight(1f), color = Soft, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
        Text(stringResource(R.string.table_total), Modifier.width(44.dp), color = Soft, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 1)
    }
    if (table.rows.size > 1) Line(stringResource(R.string.table_sum), null, table.columns, table.total, table.columns.maxOf { it ?: 0 }, null, spoken, counts, small)
    // One cell only: several red ones would point nowhere, and one single pause is no peak.
    val peak = table.top?.takeIf { table.most > 1 }
    val rows = if (more) table.rows else table.rows.take(FIRST_ROWS)
    rows.forEach { r ->
        key(r.pkg) {
            val app = names[r.pkg]
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (open == r.pkg) Tile else Color.Transparent)) {
                Box(Modifier.clickable(onClickLabel = stringResource(R.string.table_open), role = Role.Button) { toggle(r.pkg) }) {
                    Line(app?.label ?: r.pkg, app, r.cells, r.total, table.most, peak?.takeIf { it.first == r }?.second, spoken, counts, small)
                }
                if (open == r.pkg) Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) { details(r.pkg) }
            }
        }
    }
    if (table.rows.size > FIRST_ROWS) LineButton(if (more) stringResource(R.string.table_less) else stringResource(R.string.table_more, table.rows.size - FIRST_ROWS), Modifier.padding(top = 6.dp)) { more = !more }
}

@Composable
private fun Line(name: String, app: AppItem?, cells: List<Long?>, total: Long, most: Long, peak: Int?, spoken: List<String>, counts: Boolean, small: Boolean) {
    val sum = if (counts) "$total" else long(total)
    val says = listOf("$name: $sum") + cells.mapIndexedNotNull { i, v -> if (v == null || v == 0L) null else spoken[i] + " " + if (counts) "$v" else long(v) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp).clearAndSetSemantics { contentDescription = says.joinToString(", ") },
        Arrangement.spacedBy(3.dp), Alignment.CenterVertically,
    ) {
        Row(Modifier.width(NAME), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            app?.let { Character(it, asleep = false, size = 24) }
            Text(name, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = if (app == null) FontWeight.Bold else FontWeight.Normal)
        }
        cells.forEachIndexed { i, v ->
            val part = if (v == null || most == 0L) 0f else v.toFloat() / most
            val top = i == peak
            val ground = when { v == null -> Color.Transparent; top -> Red; else -> Color.White.copy(alpha = if (v == 0L) 0.05f else 0.14f + 0.72f * part) }
            Box(Modifier.weight(1f).height(38.dp).background(ground, RoundedCornerShape(8.dp)), Alignment.Center) {
                val text = when { v == null -> "–"; v == 0L -> ""; counts -> "$v"; v < 30_000 -> "<1"; else -> short(v) }
                Text(text, color = if (top || part > 0.45f) Color.Black else Color.White, fontSize = if (small) 11.sp else 13.sp, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
            }
        }
        Text(if (counts) "$total" else short(total), Modifier.width(44.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

/** When this app was open, as a strip of the day, and each of its pauses. */
@Composable
private fun AppDetails(events: List<PauseEvent>, day: LocalDate?, pkg: String, tick: Long) {
    val context = LocalContext.current
    val clock = remember { DateFormat.getTimeFormat(context) }
    val locale = LocalConfiguration.current.locales[0]
    val open by produceState(emptyList<Session>(), day, pkg, tick) {
        value = if (day == null) emptyList() else withContext(Dispatchers.IO) { UseStore.get(context).sessions(day).filter { it.pkg == pkg } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (day != null && open.isNotEmpty()) {
            val visits = Usage.visits(open).size
            Note(pluralStringResource(R.plurals.opened_times, visits, visits))
            Strip(day, open, events)
        }
        if (day == null) Note(stringResource(R.string.details_day))
        if (events.isEmpty()) Note(stringResource(R.string.details_none))
        events.asReversed().take(FIRST_PAUSES).forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dot(color(e.outcome))
                Text(listOfNotNull(outcomeName(e.outcome), e.reason?.let { reasonName(it) }).joinToString(": "), Modifier.weight(1f), fontSize = 14.sp)
                Text((if (day == null) e.day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) + " " else "") + clock.format(Date(e.at)), color = Soft, fontSize = 14.sp)
            }
        }
        if (events.size > FIRST_PAUSES) Note(stringResource(R.string.details_more, events.size - FIRST_PAUSES))
    }
}

/** The day from 4 to 4: a block where the app was open, a dot where it was paused. */
@Composable
private fun Strip(day: LocalDate, open: List<Session>, events: List<PauseEvent>) {
    val edges = remember(day) { Usage.edges(day, ZoneId.systemDefault()) }
    val from = edges.first()
    val span = (edges.last() - from).toFloat()
    Canvas(Modifier.fillMaxWidth().height(40.dp).clearAndSetSemantics { }) {
        fun x(at: Long) = (at - from) / span * size.width
        val top = 14.dp.toPx()
        drawRoundRect(Color(0xFF333333), Offset(0f, top), Size(size.width, size.height - top), CornerRadius(6.dp.toPx()))
        edges.drop(1).dropLast(1).forEach { drawLine(Color.Black, Offset(x(it), top), Offset(x(it), size.height), 2.dp.toPx()) }
        open.forEach { drawRect(Color.White, Offset(x(it.from), top), Size((x(it.to) - x(it.from)).coerceAtLeast(2.dp.toPx()), size.height - top)) }
        events.forEach { drawCircle(color(it.outcome), 4.dp.toPx(), Offset(x(it.at).coerceIn(0f, size.width), 5.dp.toPx())) }
    }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        listOf("4" to 6f, "10" to 4f, "14" to 4f, "18" to 4f, "22" to 6f).forEach { (t, w) -> Text(t, Modifier.weight(w), color = Soft, fontSize = 12.sp) }
    }
}

/** One bar split by what happened at the pauses; the reasons for skipping stay folded until asked for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Outcomes(events: List<PauseEvent>) {
    if (events.isEmpty()) return
    var why by rememberSaveable { mutableStateOf(false) }
    val counts = Usage.outcomes(events)
    Heading(stringResource(R.string.outcomes_title))
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(22.dp).clip(CircleShape).clearAndSetSemantics { }, Arrangement.spacedBy(2.dp)) {
        counts.filter { it.second > 0 }.forEach { (o, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(color(o))) }
    }
    counts.forEach { (o, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Dot(color(o)); Text(outcomeName(o), Modifier.weight(1f)); Text("$n", fontWeight = FontWeight.Bold)
        }
    }
    val reasons = Reason.entries.map { r -> r to events.count { it.reason == r } }.filter { it.second > 0 }
    if (reasons.isEmpty()) return
    LineButton(stringResource(if (why) R.string.why_hide else R.string.why_title), Modifier.padding(top = 6.dp)) { why = !why }
    if (why) reasons.sortedByDescending { it.second }.forEach { (r, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(reasonName(r), Modifier.weight(1f)); Text("$n", fontWeight = FontWeight.Bold) }
    }
}
