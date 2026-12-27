package app.nightsky.home

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import app.nightsky.core.ClockFace
import app.nightsky.core.Gate
import app.nightsky.core.HomePage
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.core.PageSlot
import app.nightsky.look.Look
import app.nightsky.ui.Card
import app.nightsky.ui.Character
import app.nightsky.ui.Chip
import app.nightsky.ui.DotIcon
import app.nightsky.ui.DragList
import app.nightsky.ui.Heading
import app.nightsky.ui.IconStyles
import app.nightsky.ui.LetterRail
import app.nightsky.ui.LineButton
import app.nightsky.ui.MainButton
import app.nightsky.ui.Note
import app.nightsky.ui.RailWidth
import app.nightsky.ui.SearchBox
import app.nightsky.ui.SwitchRow
import app.nightsky.ui.Title
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeSetup(
    gate: Gate, start: String?, changes: Int, modifier: Modifier, setFullTheme: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val apps = homeApps(Unit)
    LaunchedEffect(apps != null) { if (apps != null) withContext(Dispatchers.IO) { FullTheme.ensurePages(context, gate, apps) } }
    val pages = remember(rev) { s.homePages }
    val links = remember(rev) { s.lockLinks }
    var editing by rememberSaveable { mutableStateOf(start) }
    val dock = remember(rev, apps) { s.dock.mapNotNull { pkg -> apps?.firstOrNull { it.pkg == pkg } } }
    var adding by rememberSaveable { mutableStateOf(false) }
    var docking by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<HomePage?>(null) }
    val page = pages.firstOrNull { it.id == editing }
    if (page != null) {
        BackHandler { editing = null }
        return PageEditor(page, apps, changes, modifier, { new -> s.homePages = s.homePages.map { if (it.id == new.id) new else it } }) { editing = null }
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
            Heading(stringResource(R.string.dock_title, dock.size, HomePages.MAX_DOCK))
            Note(stringResource(R.string.dock_note))
            DragList(dock, { it.pkg }, { new -> s.dock = new.map { it.pkg } }) { a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Character(a, asleep = false, size = 40)
                    Text(a.label, Modifier.weight(1f))
                    Remove(a.label) { s.dock = dock.map { it.pkg } - a.pkg }
                }
            }
            if (apps != null && dock.size < HomePages.MAX_DOCK) LineButton(stringResource(R.string.dock_add)) { docking = true }
        }
        item {
            val face = remember(rev) { s.clockFace }
            Heading(stringResource(R.string.clock_title))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClockFace.entries.forEach { f -> Chip(stringResource(faceName(f)), f == face) { s.clockFace = f } }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) { Clock(face) }
            Heading(stringResource(R.string.all_apps))
            Card { SwitchRow(stringResource(R.string.search_first), remember(rev) { s.searchFirst }, stringResource(R.string.search_first_note)) { s.searchFirst = it } }
        }
        item {
            Heading(stringResource(R.string.lock_title))
            Card { SwitchRow(stringResource(R.string.lock_switch), remember(rev) { s.lockLinksOn }, stringResource(R.string.lock_note)) { s.lockLinksOn = it } }
        }
        item {
            DragList(links, { it.encode() }, { Shortcuts.saveLinks(context, s, it) }) { l ->
                val name = LockLinks.name(context, l)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(remember(rev, l) { LockLinks.icon(context, l, 120).asImageBitmap() }, null, Modifier.size(44.dp))
                    Column(Modifier.weight(1f)) { Text(name); when (l.kind) {
                        Link.Kind.PAGE -> Note(stringResource(R.string.link_page))
                        Link.Kind.SHORTCUT -> Note(LockLinks.appName(context, l.pkg.orEmpty()))
                        Link.Kind.APP -> Unit
                    } }
                    Remove(name) { Shortcuts.saveLinks(context, s, links - l) }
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
            { TextButton({ HomeWidgets.save(context, p.id, emptyList()); s.homePages = s.homePages.filter { it.id != p.id }; removing = null }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.remove_named, p.name)) },
            text = { Text(stringResource(R.string.page_remove_note)) },
        )
    }
    if (adding) LinkPicker(pages, apps.orEmpty(), links, { adding = false }) { Shortcuts.saveLinks(context, s, links + it); s.lockLinksOn = true; adding = false }
    if (docking) LinkPicker(emptyList(), apps.orEmpty(), dock.map { Link(Link.Kind.APP, it.pkg) }, { docking = false }, R.string.dock_add) {
        s.dock = dock.map { a -> a.pkg } + it.value
        docking = false
    }
}

@Composable
private fun LinkPicker(
    pages: List<HomePage>, apps: List<AppItem>, used: List<Link>, close: () -> Unit, title: Int = R.string.lock_add, pick: (Link) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val shownPages = pages.filter { it.name.contains(query.trim(), true) && Link(Link.Kind.PAGE, it.id) !in used }
    val shown = AppLists.search(apps, query).filter { Link(Link.Kind.APP, it.pkg) !in used }
    AlertDialog(
        close, { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(title)) },
        text = {
            Column {
                Box(Modifier.weight(1f, fill = false).height(420.dp)) {
                LazyColumn(Modifier.fillMaxSize().padding(end = RailWidth), list) {
                    items(shownPages, { "p" + it.id }) { p ->
                        TextButton({ pick(Link(Link.Kind.PAGE, p.id)) }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.link_to_page, p.name), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    items(shown, { "a" + it.pkg }) { a ->
                        TextButton({ pick(Link(Link.Kind.APP, a.pkg)) }, Modifier.fillMaxWidth()) {
                            Character(a, asleep = false, size = 36)
                            Text(a.label, Modifier.weight(1f).padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                LetterRail(shown.map { it.label }) { list.scrollToItem(shownPages.size + it) }
                }
                SearchBox(query, Modifier.padding(top = 8.dp)) { query = it }
            }
        },
    )
}

private fun faceName(f: ClockFace) = when (f) {
    ClockFace.DOTS -> R.string.clock_dots
    ClockFace.THIN -> R.string.clock_thin
    ClockFace.STACKED -> R.string.clock_stacked
    ClockFace.ANALOG -> R.string.clock_analog
    ClockFace.WORDS -> R.string.clock_words
}

/** The page's name, its widgets, and its apps in order. Every change is saved at once. */
@Composable
private fun PageEditor(page: HomePage, apps: List<AppItem>?, changes: Int, modifier: Modifier, save: (HomePage) -> Unit, done: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable(page.id) { mutableStateOf(page.name) }
    var slots by remember(changes, page.id) { mutableStateOf(HomeWidgets.slots(context, page.id)) }
    fun keep(new: List<PageSlot>) { HomeWidgets.save(context, page.id, new); slots = new }
    val chosen = page.apps.mapNotNull { pkg -> apps?.firstOrNull { it.pkg == pkg } }
    // Only installed apps count, or a removed one would take a place nobody can free.
    val now = page.copy(apps = chosen.map { it.pkg })
    val full = chosen.size >= HomePages.MAX_APPS
    val list = rememberLazyListState()
    val shown = remember(apps, query) { AppLists.search(apps.orEmpty(), query) }
    Box(modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = 20.dp, end = RailWidth + 8.dp, top = 20.dp, bottom = 20.dp)) {
            item {
                OutlinedTextField(name, { name = it.take(20); if (name.isNotBlank()) save(page.copy(name = name.trim())) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.page_name)) })
                Row(Modifier.padding(vertical = 10.dp)) { MainButton(stringResource(R.string.done), onClick = done) }
                Heading(stringResource(R.string.page_widgets, slots.size, PageSlot.MAX_ON_PAGE))
                DragList(slots, { it.id }, ::keep) { slot ->
                    val info = remember(slot.id) { HomeWidgets.info(context, slot.id) }
                    val label = info?.loadLabel(context.packageManager) ?: stringResource(R.string.widget_gone)
                    fun size(by: Int) = keep(slots.map { if (it.id == slot.id) it.copy(height = (it.height + by).coerceIn(PageSlot.MIN_HEIGHT, PageSlot.MAX_HEIGHT)) else it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Step(less, stringResource(R.string.widget_lower, label)) { size(-20) }
                        Step(more, stringResource(R.string.widget_higher, label)) { size(20) }
                        Remove(label) { keep(slots.filter { it.id != slot.id }) }
                    }
                }
                if (slots.size < PageSlot.MAX_ON_PAGE) LineButton(stringResource(R.string.widget_add)) {
                    context.startActivity(Intent(context, WidgetActivity::class.java).putExtra("page", page.id))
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
            items(shown, { "a" + it.pkg }) { a ->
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
        // Three parts stand above the apps to choose from.
        LetterRail(shown.map { it.label }) { list.scrollToItem(3 + it) }
    }
}

@Composable
private fun Step(rows: List<String>, says: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.semantics { contentDescription = says }) { DotIcon(rows, Color.White) }

/** A cross that takes one thing off a list. */
@Composable
private fun Remove(name: String, onClick: () -> Unit) = Step(cross, stringResource(R.string.remove_named, name), onClick)

private val cross = listOf("1...1", ".1.1.", "..1..", ".1.1.", "1...1")
private val less = listOf(".....", ".....", "11111", ".....", ".....")
private val more = listOf("..1..", "..1..", "11111", "..1..", "..1..")
