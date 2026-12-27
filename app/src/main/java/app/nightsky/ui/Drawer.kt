package app.nightsky.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.Settings
import app.nightsky.home.Remove

/**
 * The calm page of secondary apps. Hold one to take it out, or choose them all in one list. [widget] is the drawer widget it was opened from:
 * it shows the main list until its own is changed here. 0 is the main drawer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Drawer(gate: Gate, widget: Int, resumes: Int, launch: (String) -> Unit, info: (String) -> Unit) {
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val apps = installedApps(resumes)
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val chosen = remember(rev, apps) {
        val saved = s.drawerOrNull
        s.ownDrawer(widget) ?: when { apps == null -> saved; saved == null -> AppLists.drawerDefault(apps); s.drawerOrdered -> saved; else -> AppLists.byName(apps, saved) }
    }.orEmpty()
    val own = remember(rev) { s.ownDrawer(widget) != null }
    val called = remember(rev) { s.drawerName(widget) }
    // The first list is saved, so the drawer widget shows the same apps in the same order.
    LaunchedEffect(apps != null) { if (apps != null && !own && !s.drawerOrdered) s.drawer = chosen }
    // Read again at the tap, so quick taps never undo each other.
    fun put(pkg: String, inside: Boolean) { val now = s.drawerOf(widget).orEmpty(); s.setDrawer(widget, if (inside) now + pkg else now - pkg) }
    val inside = remember(apps, chosen) { AppLists.inOrder(apps.orEmpty(), chosen) }
    val found = remember(apps, query) { AppLists.search(apps.orEmpty(), query) }
    BackHandler(editing || query.isNotEmpty()) { if (query.isNotEmpty()) query = "" else editing = false }

    var name by rememberSaveable { mutableStateOf(called) }
    // Saved once, on leaving the edit list in any way: each save draws every widget again.
    if (editing && widget != 0) DisposableEffect(Unit) { onDispose { s.setDrawerName(widget, name) } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (editing) stringResource(R.string.drawer_choose) else called.ifEmpty { stringResource(R.string.drawer_label) }, style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            if (editing) MainButton(stringResource(R.string.done)) { editing = false; query = "" }
            else LineButton(stringResource(R.string.edit)) { editing = true; query = "" }
        }
        Box(Modifier.weight(1f).padding(top = 12.dp)) {
            if (apps == null) Note(stringResource(R.string.loading))
            else if (editing) Choose(inside, found, query.isNotBlank(), chosen.toSet(), ::put, if (widget == 0) null else ({
                WidgetHead(name, own, { name = it.take(Settings.MAX_DRAWER_NAME) }) { s.shareDrawer(widget) }
            })) { order -> s.setDrawer(widget, order.map { it.pkg }.let { it + (s.drawerOf(widget).orEmpty() - it.toSet()) }) }
            else {
                val shown = if (query.isBlank()) inside else found
                if (shown.isEmpty()) Note(stringResource(R.string.drawer_empty))
                LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(shown, key = { it.pkg }) { app ->
                        var menu by remember { mutableStateOf(false) }
                        val isIn = app.pkg in chosen
                        Box {
                            Column(
                                Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = stringResource(R.string.options), onLongClick = { menu = true }) { launch(app.pkg) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Character(app, asleep = gate.isAsleep(app.pkg))
                                Text(app.label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                            Menu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(if (isIn) R.string.drawer_out else R.string.drawer_in)) }, { menu = false; put(app.pkg, !isIn) })
                                DropdownMenuItem({ Text(stringResource(R.string.app_info)) }, { menu = false; info(app.pkg) })
                            }
                        }
                    }
                }
            }
        }
        SearchBox(query, Modifier.padding(vertical = 8.dp)) { query = it }
    }
}

/** Above the list of a drawer widget: its name, and whose apps it shows. */
@Composable
private fun WidgetHead(name: String, own: Boolean, rename: (String) -> Unit, share: () -> Unit) = Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(name, rename, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.drawer_name)) }, singleLine = true)
    Note(stringResource(if (own) R.string.drawer_own else R.string.drawer_shared))
    if (own) LineButton(stringResource(R.string.drawer_share), onClick = share)
}

/** What is in the drawer first, to drag or take out; below it every app with a tick box. [head] stands above both. */
@Composable
private fun Choose(
    inside: List<AppItem>, found: List<AppItem>, searching: Boolean, chosen: Set<String>, put: (String, Boolean) -> Unit,
    head: (@Composable () -> Unit)?, sort: (List<AppItem>) -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val list = rememberLazyListState()
    val above = if (searching) 0 else if (head == null) 3 else 4
    LazyColumn(Modifier.fillMaxSize().padding(end = RailWidth + 4.dp), list, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!searching) {
            if (head != null) item(key = "head") { head() }
            item(key = "in") { Heading(stringResource(R.string.drawer_count, inside.size)); Note(stringResource(if (inside.isEmpty()) R.string.drawer_none else R.string.drawer_sort)) }
            item(key = "order") {
                DragList(inside, { it.pkg }, sort) { app ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Tile).padding(start = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Character(app, asleep = false, size = 40)
                        Text(app.label, Modifier.weight(1f))
                        Remove(app.label) { put(app.pkg, false) }
                    }
                }
            }
            item(key = "all") { Heading(stringResource(R.string.all_apps)); Note(stringResource(R.string.drawer_edit_note)) }
        }
        if (found.isEmpty()) item(key = "none") { Note(stringResource(R.string.no_match)) }
        items(found, { it.pkg }) { app ->
            val on = app.pkg in chosen
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Tile else Color.Transparent)
                    .toggleable(on, role = Role.Checkbox) { put(app.pkg, it) }.padding(horizontal = 12.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Character(app, asleep = false, size = 40)
                Text(app.label, Modifier.weight(1f))
                Checkbox(on, null)
            }
        }
    }
    LetterRail(found.map { it.label }, { list.firstVisibleItemIndex - above }) { list.scrollToItem(above + it) }
}
