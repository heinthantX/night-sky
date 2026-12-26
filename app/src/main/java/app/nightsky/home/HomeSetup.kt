package app.nightsky.home

import android.appwidget.AppWidgetManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePage
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.look.Look
import app.nightsky.ui.Card
import app.nightsky.ui.Character
import app.nightsky.ui.DotIcon
import app.nightsky.ui.DragList
import app.nightsky.ui.Heading
import app.nightsky.ui.IconStyles
import app.nightsky.ui.LineButton
import app.nightsky.ui.MainButton
import app.nightsky.ui.Note
import app.nightsky.ui.SearchBox
import app.nightsky.ui.SwitchRow
import app.nightsky.ui.Title
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeSetup(
    gate: Gate, start: String?, changes: Int, modifier: Modifier, setFullTheme: (Boolean) -> Unit,
    pickWidget: (String) -> Unit, removeWidget: (String) -> Unit,
) {
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val apps = homeApps(Unit)
    LaunchedEffect(apps != null) { if (apps != null) withContext(Dispatchers.IO) { FullTheme.ensurePages(context, gate, apps) } }
    val pages = remember(rev) { s.homePages }
    val links = remember(rev) { s.lockLinks }
    var editing by rememberSaveable { mutableStateOf(start) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<HomePage?>(null) }
    val page = pages.firstOrNull { it.id == editing }
    if (page != null) {
        BackHandler { editing = null }
        return PageEditor(page, apps, changes, modifier, { new -> s.homePages = s.homePages.map { if (it.id == new.id) new else it } }, pickWidget, removeWidget) { editing = null }
    }
    val on = remember(changes) { FullTheme.isOn(context) }
    val fresh = stringResource(R.string.page_new)

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item {
            Title(stringResource(R.string.home_label))
            Card { SwitchRow(stringResource(R.string.full_theme), on, stringResource(R.string.full_theme_note), setFullTheme) }
            if (on && !remember(changes) { Look.isWallpaperOn(context) }) {
                LineButton(stringResource(R.string.set_wallpaper)) { runCatching { context.startActivity(Look.wallpaperIntent(context)) } }
            }
            LineButton(stringResource(R.string.page_look)) { context.startActivity(FullTheme.pageIntent(context, "")) }
            Heading(stringResource(R.string.pages_title))
            Note(stringResource(R.string.pages_note))
        }
        item {
            DragList(pages, { it.id }, { s.homePages = it }) { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        val names = p.apps.mapNotNull { pkg -> apps?.firstOrNull { it.pkg == pkg }?.label }.joinToString()
                        Text(
                            if (apps == null) "" else names.ifEmpty { stringResource(R.string.page_empty) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    LineButton(stringResource(R.string.edit)) { editing = p.id }
                    if (pages.size > 1) Remove(p.name) { removing = p }
                }
            }
        }
        if (pages.size < HomePages.MAX_PAGES) item {
            LineButton(stringResource(R.string.page_add)) {
                val new = HomePage(UUID.randomUUID().toString(), fresh, emptyList())
                s.homePages = pages + new
                editing = new.id
            }
        }
        item {
            Heading(stringResource(R.string.lock_title))
            Card { SwitchRow(stringResource(R.string.lock_switch), remember(rev) { s.lockLinksOn }, stringResource(R.string.lock_note)) { s.lockLinksOn = it } }
        }
        item {
            DragList(links, { it.encode() }, { s.lockLinks = it }) { l ->
                val name = LockLinks.name(context, l)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(remember(rev, l) { LockLinks.icon(context, l, 120).asImageBitmap() }, null, Modifier.size(44.dp))
                    Column(Modifier.weight(1f)) { Text(name); if (l.kind == Link.Kind.PAGE) Note(stringResource(R.string.link_page)) }
                    Remove(name) { s.lockLinks = links - l }
                }
            }
        }
        if (links.size < HomePages.MAX_LINKS) item { MainButton(stringResource(R.string.lock_add)) { adding = true } }
        item {
            Heading(stringResource(R.string.icons_title))
            IconStyles(gate)
        }
    }
    removing?.let { p ->
        AlertDialog(
            { removing = null },
            { TextButton({ removeWidget(p.id); s.homePages = s.homePages.filter { it.id != p.id }; removing = null }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.remove_named, p.name)) },
            text = { Text(stringResource(R.string.page_remove_note)) },
        )
    }
    if (adding) LinkPicker(pages, apps.orEmpty(), links, { adding = false }) { s.lockLinks = links + it; s.lockLinksOn = true; adding = false }
}

@Composable
private fun LinkPicker(pages: List<HomePage>, apps: List<AppItem>, used: List<Link>, close: () -> Unit, pick: (Link) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        close, { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.lock_add)) },
        text = {
            Column {
                SearchBox(query) { query = it }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(pages.filter { it.name.contains(query.trim(), true) && Link(Link.Kind.PAGE, it.id) !in used }, { "p" + it.id }) { p ->
                        TextButton({ pick(Link(Link.Kind.PAGE, p.id)) }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.link_to_page, p.name), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    items(AppLists.search(apps, query).filter { Link(Link.Kind.APP, it.pkg) !in used }, { "a" + it.pkg }) { a ->
                        TextButton({ pick(Link(Link.Kind.APP, a.pkg)) }, Modifier.fillMaxWidth()) {
                            Character(a, asleep = false, size = 36)
                            Text(a.label, Modifier.weight(1f).padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
    )
}

/** The page's name, its widget, and its apps in order. Every change is saved at once. */
@Composable
private fun PageEditor(
    page: HomePage, apps: List<AppItem>?, changes: Int, modifier: Modifier, save: (HomePage) -> Unit,
    pickWidget: (String) -> Unit, removeWidget: (String) -> Unit, done: () -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable(page.id) { mutableStateOf(page.name) }
    val hasWidget = remember(changes, page.id) { HomeWidgets.id(context, page.id) != AppWidgetManager.INVALID_APPWIDGET_ID }
    val chosen = page.apps.mapNotNull { pkg -> apps?.firstOrNull { it.pkg == pkg } }
    // Only installed apps count, or a removed one would take a place nobody can free.
    val now = page.copy(apps = chosen.map { it.pkg })
    val full = chosen.size >= HomePages.MAX_APPS
    LazyColumn(modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(20.dp)) {
        item {
            OutlinedTextField(name, { name = it.take(20); if (name.isNotBlank()) save(page.copy(name = name.trim())) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.page_name)) })
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton(stringResource(R.string.done), onClick = done)
                LineButton(stringResource(if (hasWidget) R.string.widget_change else R.string.widget_add)) { pickWidget(page.id) }
                if (hasWidget) LineButton(stringResource(R.string.remove)) { removeWidget(page.id) }
            }
            Heading(stringResource(R.string.page_apps, chosen.size, HomePages.MAX_APPS))
        }
        item {
            DragList(chosen, { it.pkg }, { new -> save(page.copy(apps = new.map { it.pkg })) }) { a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Character(a, asleep = false, size = 40)
                    Text(a.label, Modifier.weight(1f))
                    Remove(a.label) { save(HomePages.toggle(now, a.pkg)) }
                }
            }
        }
        item {
            Heading(stringResource(R.string.page_choose))
            SearchBox(query) { query = it }
        }
        items(AppLists.search(apps.orEmpty(), query), { "a" + it.pkg }) { a ->
            val inside = a.pkg in page.apps
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(inside, enabled = inside || !full, role = Role.Checkbox) { save(HomePages.toggle(now, a.pkg)) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Character(a, asleep = false, size = 40)
                Text(a.label, Modifier.weight(1f))
                Checkbox(inside, null, Modifier.semantics { contentDescription = a.label }, enabled = inside || !full)
            }
        }
    }
}

/** A cross that takes one thing off a list. */
@Composable
private fun Remove(name: String, onClick: () -> Unit) {
    val says = stringResource(R.string.remove_named, name)
    IconButton(onClick, Modifier.semantics { contentDescription = says }) { DotIcon(cross, androidx.compose.ui.graphics.Color.White) }
}

private val cross = listOf("1...1", ".1.1.", "..1..", ".1.1.", "1...1")
