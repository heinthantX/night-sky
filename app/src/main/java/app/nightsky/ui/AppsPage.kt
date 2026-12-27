package app.nightsky.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.AppFilter
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.Batch
import app.nightsky.R
import app.nightsky.Watch
import app.nightsky.core.Gate
import app.nightsky.core.NightSky

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AppsPage(gate: Gate, tick: Long, resumes: Int) {
    val context = LocalContext.current
    val apps = installedApps(resumes)
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    val locked = remember(resumes) { NightSky.neverPause() }
    val allowed = remember(tick) { gate.settings.allowed }
    val guard = rememberGuard(gate)
    val startedAt = remember { Watch.prefs(context).getLong("started_at", 0) }
    // By name, so the letters on the right lead somewhere; the filters show only the sleeping ones.
    val sorted = remember(apps) { apps?.let(AppLists::byName) }
    val list = rememberLazyListState()
    val now = System.currentTimeMillis()
    val seen = remember(tick, resumes, apps) { gate.settings.seenApps }
    fun isNew(app: AppItem) = AppLists.isNew(app, seen, startedAt, now)
    val shown = AppLists.shown(
        sorted.orEmpty(), query, filter,
        isAwake = { it in locked || it in allowed }, isNew = ::isNew,
    )
    // An app removed from the phone or made always awake in the meantime drops out of the selection.
    val selected = picked.toSet().intersect(sorted.orEmpty().map { it.pkg }.filterNot { it in locked }.toSet())

    fun select(pkgs: Set<String>) { picked = ArrayList(pkgs) }
    fun leave() {
        selecting = false
        select(emptySet())
    }
    /** One write for the whole batch, and one breath if it wakes anything. */
    fun change(pkgs: Set<String>, awake: Boolean) {
        val waking = pkgs - gate.settings.allowed
        val free = gate.settings.newWakesFree && sorted.orEmpty().filter { it.pkg in waking }.all(::isNew)
        guard.ask(awake && !free && Batch.wakes(gate.settings.allowed, pkgs, locked)) {
            // Read again: the list may have changed during the breath.
            gate.settings.allowed = Batch.apply(gate.settings.allowed, pkgs, locked, awake)
        }
    }
    BackHandler(selecting) { leave() }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize().padding(start = 20.dp, end = RailWidth + 4.dp), list) {
            item {
                Title(stringResource(R.string.apps_title))
                Note(stringResource(R.string.apps_note))
                Card {
                    Text(stringResource(R.string.shorts_card_title))
                    Note(stringResource(R.string.shorts_card_steps))
                }
                Card {
                    Text(stringResource(R.string.new_title), style = MaterialTheme.typography.titleMedium)
                    SwitchRow(stringResource(R.string.new_free), remember(tick) { gate.settings.newWakesFree }, stringResource(R.string.new_free_note)) { on -> guard.ask(on) { gate.settings.newWakesFree = on } }
                    SwitchRow(stringResource(R.string.new_awake), remember(tick) { gate.settings.newStartsAwake }, stringResource(R.string.new_awake_note)) { on -> guard.ask(on) { gate.settings.newStartsAwake = on } }
                    Note(stringResource(R.string.new_back_note))
                }
            }
            stickyHeader {
                Column(Modifier.fillMaxWidth().background(Color.Black)) {
                    AppSearch(query, { query = it }, filter) { filter = it }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selecting) {
                            LineButton(stringResource(R.string.select_all)) { select(Batch.selectAll(selected, shown, locked)) }
                            LineButton(stringResource(R.string.clear)) { select(emptySet()) }
                        } else {
                            LineButton(stringResource(R.string.select)) { selecting = true }
                        }
                    }
                }
            }
            if (sorted == null) item { Note(stringResource(R.string.loading)) }
            else if (shown.isEmpty()) item { Note(stringResource(R.string.no_match)) }
            items(shown, key = { it.pkg }) { app ->
                AppRow(
                    app, locked = app.pkg in locked, awake = app.pkg in allowed,
                    isNew = isNew(app),
                    onAwake = { change(setOf(app.pkg), it) },
                    selected = if (selecting) app.pkg in selected else null,
                    onSelect = { on -> select(if (on) selected + app.pkg else selected - app.pkg) },
                    onHold = {
                        selecting = true
                        select(setOf(app.pkg))
                    },
                )
            }
        }
        // The note and the search bar come first in the list; the bar stays on top and must not cover the row.
        fun bar() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }?.size ?: 0
        fun top() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= 2 && it.offset + it.size > bar() + 1 }?.let { it.index - 2 } ?: 0
        LetterRail(shown.map { it.label }, ::top) { list.scrollToItem(2 + it, -bar()) }
        }
        if (selecting) FlowRow(
            Modifier.fillMaxWidth().background(Tile).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(pluralStringResource(R.plurals.selected_count, selected.size, selected.size))
            MainButton(stringResource(R.string.put_to_sleep), enabled = selected.isNotEmpty()) { change(selected, awake = false) }
            MainButton(stringResource(R.string.wake_up), enabled = selected.isNotEmpty()) { change(selected, awake = true) }
            LineButton(stringResource(R.string.done), onClick = ::leave)
        }
    }
}
