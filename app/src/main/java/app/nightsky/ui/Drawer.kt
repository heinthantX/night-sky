package app.nightsky.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.AppLists
import app.nightsky.R
import app.nightsky.core.Gate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Drawer(gate: Gate, resumes: Int, launch: (String) -> Unit, info: (String) -> Unit) {
    val rev by gate.settings.rev.collectAsState()
    val apps = installedApps(resumes)
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val chosen = remember(rev, apps) { gate.settings.drawerOrNull ?: apps?.let(AppLists::drawerDefault) }
    // The first preselection is saved, so the drawer widget shows the same apps.
    LaunchedEffect(apps != null) {
        if (apps != null && gate.settings.drawerOrNull == null) gate.settings.drawer = AppLists.drawerDefault(apps)
    }
    // Editing and searching look through every app; otherwise only the chosen ones show.
    val shown = AppLists.search(apps.orEmpty(), query).filter { editing || query.isNotBlank() || it.pkg in chosen.orEmpty() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.drawer_label), style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            LineButton(stringResource(if (editing) R.string.done else R.string.edit)) { editing = !editing }
        }
        if (editing) Note(stringResource(R.string.drawer_edit_note), Modifier.padding(top = 8.dp))
        if (apps == null) Note(stringResource(R.string.loading)) else if (shown.isEmpty()) Note(stringResource(R.string.drawer_empty))
        Box(Modifier.weight(1f).padding(top = 12.dp)) {
        LazyVerticalGrid(
            GridCells.Adaptive(76.dp), Modifier.fillMaxSize().padding(end = if (editing) RailWidth else 0.dp), grid,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shown, key = { it.pkg }) { app ->
                val inDrawer = app.pkg in chosen.orEmpty()
                val press = if (editing) {
                    Modifier.toggleable(inDrawer, role = Role.Checkbox) {
                        gate.settings.drawer = if (it) chosen.orEmpty() + app.pkg else chosen.orEmpty() - app.pkg
                    }
                } else {
                    Modifier.combinedClickable(
                        onClick = { launch(app.pkg) },
                        onLongClickLabel = stringResource(R.string.app_info), onLongClick = { info(app.pkg) },
                    )
                }
                Column(press, horizontalAlignment = Alignment.CenterHorizontally) {
                    Character(app, asleep = gate.isAsleep(app.pkg))
                    Text(app.label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (editing) Note(stringResource(if (inDrawer) R.string.in_drawer else R.string.not_in_drawer))
                }
            }
        }
        // The few apps outside editing need no letters.
        if (editing) LetterRail(shown.map { it.label }) { grid.scrollToItem(it) }
        }
        SearchBox(query, Modifier.padding(vertical = 8.dp)) { query = it }
    }
}
