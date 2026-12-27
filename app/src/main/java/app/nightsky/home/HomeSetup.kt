package app.nightsky.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import app.nightsky.look.Look
import app.nightsky.ui.Card
import app.nightsky.ui.Character
import app.nightsky.ui.Chip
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
    gate: Gate, changes: Int, modifier: Modifier, setFullTheme: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val apps = homeApps(Unit)
    LaunchedEffect(apps != null) { if (apps != null) withContext(Dispatchers.IO) { FullTheme.ensurePages(context, gate, apps) } }
    val pages = remember(rev) { s.homePages }
    val links = remember(rev) { s.lockLinks }
    fun edit(page: String) = context.startActivity(FullTheme.pageIntent(context, page, edit = true))
    val docked = remember(rev) { s.dock }
    val looks = shortcutLooks(docked + pages.flatMap { it.apps }, rev to changes)
    val dock = remember(docked, apps, looks) { docked.mapNotNull { HomeItem.of(it, apps, looks) } }
    var adding by rememberSaveable { mutableStateOf(false) }
    var docking by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<HomePage?>(null) }
    val on = remember(changes) { FullTheme.isOn(context) }
    val fresh = stringResource(R.string.page_new)

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item {
            Title(stringResource(R.string.home_label))
            Card { SwitchRow(stringResource(R.string.full_theme), on, stringResource(R.string.full_theme_note), setFullTheme) }
            if (on) remember(changes) { FullTheme.swiper(context) }?.let { SwipeTip(it) }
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
                        val names = p.apps.mapNotNull { HomeItem.of(it, apps, looks)?.label }.joinToString()
                        Text(
                            if (apps == null) "" else names.ifEmpty { stringResource(R.string.page_empty) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    LineButton(stringResource(R.string.edit)) { edit(p.id) }
                    if (pages.size > 1) Remove(p.name) { removing = p }
                }
            }
        }
        if (pages.size < HomePages.MAX_PAGES) item {
            LineButton(stringResource(R.string.page_add)) {
                val new = HomePage(UUID.randomUUID().toString(), fresh, emptyList())
                s.homePages = pages + new
                edit(new.id)
            }
        }
        item {
            Heading(stringResource(R.string.dock_title, dock.size, HomePages.MAX_DOCK))
            Note(stringResource(R.string.dock_note))
            DragList(dock, { it.entry }, { new -> s.dock = new.map { it.entry } }) { a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ItemIcon(a, asleep = false, size = 40)
                    Text(a.label, Modifier.weight(1f))
                    Remove(a.label) { s.dock = dock.map { it.entry } - a.entry }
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
            Card {
                var asking by remember { mutableStateOf(false) }
                SwitchRow(stringResource(R.string.double_title), remember(rev) { s.doubleTapOff }, stringResource(R.string.double_note)) { on ->
                    if (on && !ScreenOff.allowed(context)) asking = true else s.doubleTapOff = on
                }
                if (asking) AlertDialog(
                    { asking = false }, { TextButton({ asking = false; s.doubleTapOff = true; ScreenOff.ask(context) }) { Text(stringResource(R.string.allow)) } },
                    dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.not_now)) } },
                    title = { Text(stringResource(R.string.double_title)) }, text = { Text(stringResource(R.string.double_ask)) },
                )
                if (remember(rev, changes) { s.doubleTapOff && !ScreenOff.allowed(context) }) LineButton(stringResource(R.string.double_allow)) { ScreenOff.ask(context) }
            }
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
    if (docking) LinkPicker(emptyList(), apps.orEmpty(), dock.map { it.link }, { docking = false }, R.string.dock_add) {
        s.dock = dock.map { a -> a.entry } + it.entry
        docking = false
    }
}

@Composable
fun LinkPicker(
    pages: List<HomePage>, apps: List<AppItem>, used: List<Link>, close: () -> Unit, title: Int = R.string.lock_add, stays: Boolean = false, pick: (Link) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val shownPages = pages.filter { it.name.contains(query.trim(), true) && Link(Link.Kind.PAGE, it.id) !in used }
    val shown = AppLists.search(apps, query).filter { Link(Link.Kind.APP, it.pkg) !in used }
    AlertDialog(
        close, { TextButton(close) { Text(stringResource(if (stays) R.string.done else R.string.cancel)) } },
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
                LetterRail(shown.map { it.label }, { list.firstVisibleItemIndex - shownPages.size }) { list.scrollToItem(shownPages.size + it) }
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

