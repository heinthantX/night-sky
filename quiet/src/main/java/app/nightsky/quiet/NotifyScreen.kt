package app.nightsky.quiet

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nightsky.core.Digest
import app.nightsky.core.DigestTime
import app.nightsky.core.Gate
import app.nightsky.core.NightSky
import app.nightsky.core.NotifyMode
import app.nightsky.core.QuietTime
import app.nightsky.look.Icons
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun hasNotificationAccess(context: Context) = context.getSystemService(NotificationManager::class.java)
    .isNotificationListenerAccessGranted(ComponentName(context, QuietListener::class.java))

fun notificationAccessIntent(context: Context): Intent = Intent(ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
    .putExtra(EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, QuietListener::class.java).flattenToString())

private data class Row(val pkg: String, val label: String, val asleep: Boolean, val icon: ImageBitmap)

private fun loadApps(context: Context, gate: Gate): List<Row> {
    val pm = context.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .distinctBy { it.activityInfo.packageName }.filter { it.activityInfo.packageName != context.packageName }
        .map {
            val pkg = it.activityInfo.packageName
            val label = it.loadLabel(pm).toString()
            val asleep = gate.isAsleep(pkg)
            Row(pkg, label, asleep, Icons.bitmap(context, 120, pkg, label, asleep).asImageBitmap())
        }.sortedBy { it.label.lowercase() }
}

@Composable private fun name(m: NotifyMode) = stringResource(
    when (m) {
        NotifyMode.ALWAYS -> R.string.quiet_always; NotifyMode.RING -> R.string.quiet_ring; NotifyMode.SILENT -> R.string.quiet_silent
        NotifyMode.DIGEST -> R.string.quiet_digest; NotifyMode.IN_APP -> R.string.quiet_in_app; NotifyMode.BLOCK -> R.string.quiet_block
    },
)

@Composable private fun note(m: NotifyMode) = stringResource(
    when (m) {
        NotifyMode.ALWAYS -> R.string.quiet_always_note; NotifyMode.RING -> R.string.quiet_ring_note; NotifyMode.SILENT -> R.string.quiet_silent_note
        NotifyMode.DIGEST -> R.string.quiet_digest_note; NotifyMode.IN_APP -> R.string.quiet_in_app_note; NotifyMode.BLOCK -> R.string.quiet_block_note
    },
)

@Composable
fun NotifyScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val gate = remember { NightSky.gate(context) }
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val store = remember { HeldStore.get(context) }
    val heldRev by store.rev.collectAsState()
    var access by remember { mutableStateOf(hasNotificationAccess(context)) }
    LifecycleResumeEffect(Unit) { access = hasNotificationAccess(context); onPauseOrDispose {} }
    val apps by produceState(emptyList<Row>(), rev) { value = withContext(Dispatchers.Default) { loadApps(context, gate) } }
    val held by produceState(emptyList<Held>(), heldRev) { value = withContext(Dispatchers.IO) { store.all() } }
    val waiting by produceState(0, heldRev) { value = withContext(Dispatchers.IO) { store.waiting().size } }
    // Changed times need a new alarm, and what no longer has to wait comes at once.
    LaunchedEffect(rev) { DigestRun.check(context) }
    var timing by remember { mutableStateOf<DigestTime?>(null) }
    var editing by remember { mutableStateOf<QuietTime?>(null) }
    var choosing by remember { mutableStateOf<Row?>(null) }
    var search by remember { mutableStateOf("") }
    val on = remember(rev) { s.manageNotifications }
    val times = remember(rev) { s.quietTimes }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.quiet_title), style = MaterialTheme.typography.headlineLarge) }
        item {
            Tile {
                Row(
                    Modifier.fillMaxWidth().toggleable(on, enabled = access, role = Role.Switch) { s.manageNotifications = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.quiet_switch), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(on && access, null, enabled = access)
                }
                Text(stringResource(if (access) R.string.quiet_switch_note else R.string.quiet_need_access), color = soft)
                if (!access) Button({ context.startActivity(notificationAccessIntent(context)) }) { Text(stringResource(R.string.quiet_allow)) }
            }
        }
        if (on && access) {
            item { Head(R.string.quiet_digest_heading) }
            item { DigestCard(remember(rev) { s.digestAsleep }, remember(rev) { s.digestTimes }, waiting, { s.digestAsleep = it }, { DigestRun.check(context, now = true) }, { s.digestTimes = s.digestTimes - it }) { timing = it } }
            item { Head(R.string.quiet_times) }
            if (times.isEmpty()) item { Text(stringResource(R.string.quiet_times_empty), color = soft) }
            items(times, { "t" + it.id }) { q ->
                Tile(Modifier.clickable { editing = q }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(q.name, style = MaterialTheme.typography.titleMedium)
                            Text("${clock(q.from)} – ${clock(q.to)}  ·  ${days(q.days, locale())}", color = soft)
                        }
                        Switch(q.on, { v -> s.quietTimes = times.map { if (it.id == q.id) it.copy(on = v) else it } }, Modifier.semantics { contentDescription = q.name })
                    }
                }
            }
            item {
                val fresh = stringResource(R.string.quiet_name_default)
                OutlinedButton({
                    editing = QuietTime(UUID.randomUUID().toString(), fresh, DayOfWeek.entries.toSet(), LocalTime.of(22, 0), LocalTime.of(7, 0), NotifyMode.IN_APP, NotifyMode.SILENT)
                }) { Text(stringResource(R.string.quiet_add)) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Head(R.string.quiet_waiting, Modifier.weight(1f))
                if (held.isNotEmpty()) TextButton({ store.clear() }) { Text(stringResource(R.string.quiet_clear)) }
            }
        }
        if (held.isEmpty()) item { Text(stringResource(R.string.quiet_waiting_empty), color = soft) }
        items(held, { "h" + it.key + it.at }) { h ->
            Tile(Modifier.clickable { open(context, store, h) }) {
                Text(
                    "${apps.firstOrNull { it.pkg == h.pkg }?.label ?: h.pkg}  ·  ${DateUtils.getRelativeTimeSpanString(h.at)}",
                    color = soft, style = MaterialTheme.typography.bodySmall,
                )
                if (h.title.isNotEmpty()) Text(h.title, style = MaterialTheme.typography.titleMedium)
                if (h.text.isNotEmpty()) Text(h.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        if (on && access) {
            item { Head(R.string.quiet_apps) }
            item { OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.quiet_search)) }, singleLine = true) }
            items(apps.filter { it.label.contains(search.trim(), ignoreCase = true) }, { "a" + it.pkg }) { a ->
                val mode = remember(rev, a.pkg) { s.notifyMode(a.pkg, a.asleep) }
                Row(
                    Modifier.fillMaxWidth().clickable { choosing = a }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(a.icon, null, Modifier.size(44.dp))
                    Text(a.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(name(mode), color = if (mode == NotifyMode.BLOCK) MaterialTheme.colorScheme.primary else soft)
                }
            }
        }
    }

    timing?.let { t ->
        DigestEditor(t, { timing = null }) { new -> s.digestTimes = s.digestTimes.filter { it.time != t.time && it.time != new.time } + new; timing = null }
    }
    editing?.let { q ->
        TimeEditor(q, isNew = times.none { it.id == q.id }, onClose = { editing = null }, onDelete = { s.quietTimes = times.filter { it.id != q.id }; editing = null }) { saved ->
            s.quietTimes = if (times.any { it.id == saved.id }) times.map { if (it.id == saved.id) saved else it } else times + saved
            editing = null
        }
    }
    choosing?.let { a ->
        AlertDialog(
            { choosing = null }, { TextButton({ s.setNotify(a.pkg, null); choosing = null }) { Text(stringResource(R.string.quiet_default)) } },
            title = { Text(a.label) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ModeList(NotifyMode.entries, s.notifyMode(a.pkg, a.asleep)) { s.setNotify(a.pkg, it); choosing = null }
                    TextButton({ context.startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, a.pkg)) }) { Text(stringResource(R.string.quiet_android)) }
                }
            },
        )
    }
}

private fun open(context: Context, store: HeldStore, h: Held) {
    val sent = runCatching {
        val options = android.app.ActivityOptions.makeBasic()
        // Android 14 and up opens nothing for a sender that has not opted in.
        if (Build.VERSION.SDK_INT >= 34) options.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        val allow = options.toBundle()
        store.targets[h.key]!!.send(context, 0, null, null, null, null, allow)
    }.isSuccess
    if (!sent) context.packageManager.getLaunchIntentForPackage(h.pkg)?.let { runCatching { context.startActivity(it) } }
    store.remove(h)
}

@Composable private fun Head(text: Int, modifier: Modifier = Modifier) =
    Text(stringResource(text), modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)

@Composable private fun Tile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface) {
        Column(modifier.padding(18.dp), Arrangement.spacedBy(6.dp), content = content)
    }

@Composable private fun ModeList(modes: List<NotifyMode>, now: NotifyMode, pick: (NotifyMode) -> Unit) = Column {
    modes.forEach { m ->
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(m == now, role = Role.RadioButton) { pick(m) }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(m == now, null)
            Column(Modifier.padding(start = 12.dp)) {
                Text(name(m)); Text(note(m), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun clock(t: LocalTime): String {
    val h24 = DateFormat.is24HourFormat(LocalContext.current)
    return t.format(java.time.format.DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a"))
}

@Composable private fun locale(): Locale = LocalConfiguration.current.locales[0]

private fun days(d: Set<DayOfWeek>, locale: Locale) = d.sorted().joinToString(" ") { it.getDisplayName(TextStyle.SHORT, locale) }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TimeEditor(q: QuietTime, isNew: Boolean, onClose: () -> Unit, onDelete: () -> Unit, onSave: (QuietTime) -> Unit) {
    var t by remember(q.id) { mutableStateOf(q) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = from, false = to
    AlertDialog(
        onClose,
        { TextButton({ onSave(t.copy(name = t.name.trim().ifEmpty { q.name })) }, enabled = t.days.isNotEmpty()) { Text(stringResource(R.string.quiet_save)) } },
        dismissButton = {
            if (isNew) TextButton(onClose) { Text(stringResource(R.string.quiet_cancel)) } else TextButton(onDelete) { Text(stringResource(R.string.quiet_delete)) }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(t.name, { t = t.copy(name = it.take(30)) }, label = { Text(stringResource(R.string.quiet_name)) }, singleLine = true)
                DayChips(t.days) { t = t.copy(days = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picking = true }) { Text(stringResource(R.string.quiet_from) + " " + clock(t.from)) }
                    OutlinedButton({ picking = false }) { Text(stringResource(R.string.quiet_to) + " " + clock(t.to)) }
                }
                if (t.to <= t.from) Text(stringResource(R.string.quiet_next_day), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val modes = NotifyMode.entries - NotifyMode.ALWAYS
                Text(stringResource(R.string.quiet_for_asleep), style = MaterialTheme.typography.titleMedium)
                ModeList(modes, t.asleep) { t = t.copy(asleep = it) }
                Text(stringResource(R.string.quiet_for_others), style = MaterialTheme.typography.titleMedium)
                ModeList(modes, t.others) { t = t.copy(others = it) }
                Text(stringResource(R.string.quiet_people), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
    picking?.let { from ->
        val start = if (from) t.from else t.to
        val state = rememberTimePickerState(start.hour, start.minute, DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog(
            { picking = null },
            { TextButton({ val v = LocalTime.of(state.hour, state.minute); t = if (from) t.copy(from = v) else t.copy(to = v); picking = null }) { Text(stringResource(R.string.quiet_ok)) } },
            text = { TimePicker(state) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DigestCard(
    asleep: Boolean, times: List<DigestTime>, waiting: Int, setAsleep: (Boolean) -> Unit, showNow: () -> Unit, remove: (DigestTime) -> Unit, edit: (DigestTime) -> Unit,
) = Tile {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().toggleable(asleep, role = Role.Switch, onValueChange = setAsleep), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.quiet_digest_switch), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(asleep, null)
    }
    Text(stringResource(R.string.quiet_digest_switch_note), color = soft)
    if (times.isEmpty()) Text(stringResource(R.string.quiet_digest_none), color = MaterialTheme.colorScheme.primary)
    times.forEach { t ->
        val says = stringResource(R.string.quiet_digest_remove, clock(t.time))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { edit(t) }, verticalAlignment = Alignment.CenterVertically) {
            Text(clock(t.time), Modifier.width(112.dp), style = MaterialTheme.typography.titleLarge)
            Text(if (t.days.size == 7) stringResource(R.string.quiet_every_day) else days(t.days, locale()), Modifier.weight(1f), color = soft)
            TextButton({ remove(t) }, Modifier.semantics { contentDescription = says }) { Text("✕", color = soft) }
        }
    }
    Digest.next(times, LocalDateTime.now())?.let { next ->
        val day = if (next.toLocalDate() == java.time.LocalDate.now()) "" else next.dayOfWeek.getDisplayName(TextStyle.SHORT, locale()) + " "
        Text(stringResource(R.string.quiet_digest_next, day + clock(next.toLocalTime())), color = soft)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (times.size < Digest.MAX_TIMES) OutlinedButton({ edit(DigestTime(LocalTime.of(9, 0))) }) { Text(stringResource(R.string.quiet_digest_add)) }
        if (waiting > 0) Button(showNow) { Text(pluralStringResource(R.plurals.quiet_digest_now, waiting, waiting)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DigestEditor(t: DigestTime, close: () -> Unit, save: (DigestTime) -> Unit) {
    var on by remember(t) { mutableStateOf(t.days) }
    val state = rememberTimePickerState(t.time.hour, t.time.minute, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        close,
        { TextButton({ save(DigestTime(LocalTime.of(state.hour, state.minute), on)) }, enabled = on.isNotEmpty()) { Text(stringResource(R.string.quiet_save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.quiet_cancel)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                TimePicker(state)
                Text(stringResource(R.string.quiet_digest_days), style = MaterialTheme.typography.titleMedium)
                DayChips(on) { on = it }
            }
        },
    )
}

/** The days that count are white, so a look is enough. */
@Composable
private fun DayChips(on: Set<DayOfWeek>, set: (Set<DayOfWeek>) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    val colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.White, selectedLabelColor = Color(0xFF111111))
    DayOfWeek.entries.forEach { d ->
        FilterChip(d in on, { set(if (d in on) on - d else on + d) }, { Text(d.getDisplayName(TextStyle.SHORT, locale())) }, colors = colors)
    }
}
