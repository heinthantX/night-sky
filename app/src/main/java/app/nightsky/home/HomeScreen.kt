package app.nightsky.home

import kotlinx.coroutines.delay
import app.nightsky.core.Spot
import app.nightsky.core.Link
import app.nightsky.core.HomePages
import app.nightsky.core.Grid
import androidx.compose.ui.unit.round
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import android.appwidget.AppWidgetHost
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.nightsky.AppGroup
import app.nightsky.AppItem
import app.nightsky.Since
import app.nightsky.AppLists
import app.nightsky.MainActivity
import app.nightsky.Phone
import app.nightsky.Pull
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePage
import app.nightsky.look.Look
import app.nightsky.ui.Chip
import app.nightsky.ui.LineButton
import app.nightsky.ui.LetterRail
import app.nightsky.ui.Menu
import app.nightsky.ui.RailWidth
import app.nightsky.ui.Note
import app.nightsky.ui.SearchBox
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What to show: a page, and whether to open it for editing. [number] lets the same page be asked for twice. */
data class Wanted(val number: Int, val page: String, val edit: Boolean)

@Composable
fun homeApps(key: Any): List<AppItem>? {
    val context = LocalContext.current
    val apps by produceState<List<AppItem>?>(null, key) { value = withContext(Dispatchers.IO) { FullTheme.apps(context) } }
    return apps
}

@Composable
fun HomeScreen(gate: Gate, resumes: Int, wanted: Wanted, widgets: AppWidgetHost, leave: () -> Unit) {
    val context = LocalContext.current
    val rev by gate.settings.rev.collectAsState()
    val apps = homeApps(resumes)
    LaunchedEffect(apps != null) { if (apps != null) withContext(Dispatchers.IO) { FullTheme.ensurePages(context, gate, apps) } }
    val pages = remember(rev) { gate.settings.homePages }
    var all by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState { pages.size.coerceAtLeast(1) }
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(wanted, pages.isEmpty()) {
        if (pages.isEmpty()) return@LaunchedEffect
        all = false
        editing = wanted.page.takeIf { wanted.edit }
        pager.scrollToPage(pages.indexOfFirst { it.id == wanted.page }.coerceAtLeast(0))
    }
    // Back never leaves a home screen; it returns to the first page.
    var toFirst by remember { mutableIntStateOf(0) }
    LaunchedEffect(toFirst) { if (toFirst > 0) pager.animateScrollToPage(0) }
    // Opened for editing from the settings, the way back leads there again.
    fun done() { editing = null; if (wanted.edit) leave() }
    BackHandler { if (editing != null) done() else if (all) all = false else toFirst++ }
    // Another app's wallpaper can be bright, so white text gets a darker ground on it.
    val shade = if (remember(resumes) { Look.isWallpaperOn(context) }) (if (remember(rev) { gate.settings.picture.bright }) 0.34f else 0.2f) else 0.5f
    val docked = remember(rev) { gate.settings.dock }
    val looks = shortcutLooks(docked + pages.flatMap { it.apps }, rev to resumes)
    val dock = remember(docked, apps, looks) { docked.mapNotNull { HomeItem.of(it, apps, looks) } }
    // Whatever changed them, Android has to know which shortcuts are in use.
    LaunchedEffect(rev, resumes) { withContext(Dispatchers.IO) { Shortcuts.syncPins(context, gate.settings) } }
    val edited = pages.firstOrNull { it.id == editing }

    val drag = remember { HomeDrag() }
    val touch = LocalHapticFeedback.current
    val density = LocalDensity.current
    val phone = remember(apps) { apps.orEmpty().mapTo(HashSet()) { it.pkg } }
    fun here(entry: String) = Link.ofEntry(entry).pkg in phone
    val aim by remember(pages, docked, phone) {
        derivedStateOf {
            val page = pages.getOrNull(pager.currentPage).takeIf { !pager.isScrollInProgress }
            drag.aim(page, page?.apps.orEmpty().filter(::here), docked.filter(::here), with(density) { GridGap.toPx() }) { HomeWidgets.slots(context, it) }
        }
    }
    fun drop(held: Held, to: Aim?) {
        val s = gate.settings
        when (held) {
            is Held.App -> {
                val land = to as? Aim.Apps
                if (land == null && (to != Aim.Bin || held.from == null)) return
                val (p, d) = HomePages.drop(s.homePages, s.dock, held.item.entry, held.from, land?.spot, land?.index ?: 0, ::here)
                // The new place is saved first, so nothing gets lost in between.
                if (land?.spot == Spot.Bottom && d != s.dock) s.dock = d
                if (p != s.homePages) s.homePages = p
                if (d != s.dock) s.dock = d
            }
            is Held.Widget -> when (to) {
                is Aim.Cell -> HomeWidgets.move(context, held.page, to.page, to.slot)
                Aim.Bin -> HomeWidgets.save(context, held.page, Grid.remove(HomeWidgets.slots(context, held.page), held.slot.id))
                else -> Unit
            }
        }
    }
    SideEffect {
        drag.released = { held, moved ->
            if (moved) {
                drop(held, aim)
                scope.launch { repeat(2) { withFrameNanos { } }; drag.end() }
            } else if (held is Held.Widget) editing = held.page
        }
    }
    LaunchedEffect(drag.moving) { if (drag.moving) all = false }
    LaunchedEffect(aim) { if (aim != null) touch.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    // Held at the side of the screen, the next page comes, and then the next.
    val side by remember(pages.size, density) {
        val edge = with(density) { 24.dp.toPx() }
        derivedStateOf {
            if (!drag.moving || drag.at.y !in drag.pages.top..drag.pages.bottom || drag.bin.contains(drag.at)) 0
            else if (drag.at.x < drag.pages.left + edge) -1 else if (drag.at.x > drag.pages.right - edge) 1 else 0
        }
    }
    LaunchedEffect(side) {
        while (side != 0) {
            delay(450)
            val next = pager.currentPage + side
            if (next !in pages.indices) break
            pager.animateScrollToPage(next)
            delay(350)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (all) 0.92f else if (edited != null) 0.7f else shade)).safeDrawingPadding().onPlaced { drag.home = it }.follows(drag)) {
        if (edited != null) PageEdit(gate, edited, apps, widgets, resumes, ::done)
        else if (all) AllApps(gate, apps, rev, drag) { all = false }
        else Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f).onGloballyPositioned { drag.pages = drag.bounds(it) }) { i ->
                pages.getOrNull(i)?.let { PageView(gate, it, i == 0, i == pager.currentPage, apps, looks, resumes, rev, widgets, drag, aim, { editing = it.id }) { all = true } }
            }
            if (remember(rev) { gate.settings.swipeTip }) remember(resumes) { FullTheme.swiper(context) }?.let {
                Box(Modifier.padding(horizontal = 16.dp)) { SwipeTip(it) { gate.settings.swipeTip = false } }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (pages.size > 1) PageDots(pages.map { it.name }, pager.currentPage) { scope.launch { pager.animateScrollToPage(it) } }
                }
                LineButton(stringResource(R.string.all_apps)) { all = true }
            }
            val shown = drag.preview(dock, Spot.Bottom, aim)
            if (shown.isNotEmpty() || drag.moving && drag.held is Held.App) Dock(gate, shown, rev, drag, aim)
        }
        drag.menu?.let { m ->
            key(m) {
                Box(Modifier.offset { m.at.topLeft.round() }.size(with(density) { m.at.size.toDpSize() })) {
                    AppMenu(gate, m.item, m.from, drag, { editing = (m.from as? Spot.Page)?.id }) { if (drag.menu === m) drag.menu = null }
                }
            }
        }
        Carried(gate, drag)
        Bin(drag, aim)
    }
}

/** The apps that stay at the bottom of every page. Empty, it shows while something is carried that could stay there. */
@Composable
private fun Dock(gate: Gate, items: List<HomeItem>, rev: Long, drag: HomeDrag, aim: Aim?) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp).heightIn(min = 60.dp)
            .onGloballyPositioned { drag.bottom = Strip(drag.bounds(it), items.size) }
            .then(if (items.isEmpty()) Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape) else Modifier),
        Arrangement.SpaceEvenly, Alignment.CenterVertically,
    ) {
        if (items.isEmpty()) Text(stringResource(R.string.drag_dock))
        items.forEach { item ->
            key(item.entry) {
                var here by remember { mutableStateOf<LayoutCoordinates?>(null) }
                val hold = stringResource(R.string.options)
                Box(
                    Modifier.size(60.dp).glide(drag.moving).onPlaced { here = it }.alpha(if (drag.isHeld(item.entry, Spot.Bottom, aim)) 0.25f else 1f)
                        .combinedClickable(onLongClickLabel = hold, onLongClick = { drag.holdApp(item, Spot.Bottom, here) }) { item.open(context) }
                        .semantics { contentDescription = item.label; role = Role.Button },
                    Alignment.Center,
                ) { ItemIcon(item, remember(rev, item) { gate.isAsleep(item.app.pkg) }, 52) }
            }
        }
    }
}

/** One dot per page. Tap a dot to go there, or slide along the dots; the page's name shows above the finger. */
@Composable
private fun PageDots(names: List<String>, current: Int, go: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cell = minOf(48.dp, maxWidth / names.size)
    val touch = LocalHapticFeedback.current
    val open by rememberUpdatedState(go)
    var held by remember { mutableIntStateOf(-1) }
    Row(
        Modifier.pointerInput(names.size, cell) {
            awaitEachGesture {
                fun follow(x: Float) {
                    val at = (x / cell.toPx()).toInt().coerceIn(names.indices)
                    if (at == held) return
                    held = at
                    touch.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    open(at)
                }
                try {
                    val down = awaitFirstDown()
                    follow(down.position.x)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        follow(change.position.x)
                    }
                } finally {
                    held = -1
                }
            }
        },
    ) {
        names.forEachIndexed { i, name ->
            val on = i == if (held >= 0) held else current
            Box(
                Modifier.size(cell, 48.dp).semantics {
                    contentDescription = name
                    role = Role.Tab
                    selected = on
                    onClick { open(i); true }
                },
                Alignment.Center,
            ) {
                val width by animateDpAsState(if (on) 24.dp else 10.dp, label = "dot")
                Box(Modifier.size(width, 10.dp).background(if (on) Color.White else Color(0xFF8A8A8A), CircleShape))
            }
        }
    }
    names.getOrNull(held)?.let {
        Text(
            it, Modifier.offset(x = cell * held, y = (-44).dp).background(Color.White, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
            color = Color(0xFF111111), maxLines = 1, style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun PageView(
    gate: Gate, page: HomePage, first: Boolean, current: Boolean, apps: List<AppItem>?, looks: Map<String, ShortcutLook>, resumes: Int, rev: Long,
    widgets: AppWidgetHost, drag: HomeDrag, aim: Aim?, edit: () -> Unit, openAll: () -> Unit,
) {
    val context = LocalContext.current
    val pull = rememberPull(up = openAll) { Phone.openNotifications(context) }
    val touch = LocalHapticFeedback.current
    var menuAt by remember { mutableStateOf<Offset?>(null) }
    val scroll = rememberScrollState()
    var content by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val spot = remember(page.id) { Spot.Page(page.id) }
    // A page longer than the screen follows what is carried to its top or bottom.
    val zone = with(LocalDensity.current) { 48.dp.toPx() }
    val pace by remember(zone, current) {
        derivedStateOf {
            val y = drag.at.y
            if (!drag.moving || !current) 0f
            else if (y > drag.pages.bottom - zone && y < drag.pages.bottom) 12f
            else if (y > drag.bin.bottom && y < drag.bin.bottom + zone) -12f else 0f
        }
    }
    LaunchedEffect(pace) { while (pace != 0f && withFrameNanos { scroll.dispatchRawDelta(pace) } != 0f) Unit }
    BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(pull)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { if (gate.settings.doubleTapOff && ScreenOff.allowed(context)) ScreenOff.start(context) },
                        onLongPress = { touch.performHapticFeedback(HapticFeedbackType.LongPress); menuAt = it },
                    )
                }.padding(horizontal = 24.dp, vertical = 20.dp).onPlaced { content = it },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (first) Clock(remember(rev) { gate.settings.clockFace })
            else Text(page.name, style = MaterialTheme.typography.headlineLarge.copy(shadow = OnPicture))
            Spacer(Modifier.height(12.dp))
            PageWidgets(widgets, page.id, resumes, drag, aim)
            Spacer(Modifier.weight(1f))
            val shown = drag.preview(page.apps.mapNotNull { HomeItem.of(it, apps, looks) }, spot, aim)
            if (apps != null && shown.isEmpty()) Note(stringResource(R.string.page_empty))
            Column(Modifier.fillMaxWidth().onGloballyPositioned { drag.lines[page.id] = Strip(drag.bounds(it), shown.size) }) {
                shown.forEach { item ->
                    key(item.entry) {
                        Box(Modifier.padding(vertical = 3.dp).glide(drag.moving) { content }.alpha(if (drag.isHeld(item.entry, spot, aim)) 0.25f else 1f)) {
                            AppLine(item, remember(rev, item) { gate.isAsleep(item.app.pkg) }, drag, spot)
                        }
                    }
                }
            }
        }
        menuAt?.let { at -> Box(Modifier.offset { IntOffset(at.x.toInt(), at.y.toInt()) }) { PageMenu(page, edit) { menuAt = null } } }
    }
}

/** What holding an empty place offers. */
@Composable
private fun PageMenu(page: HomePage, edit: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val press = LocalHomePress.current
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(press) { if (first) first = false else close() }
    fun open(intent: Intent) { close(); context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    Menu(true, close) {
        DropdownMenuItem({ Text(stringResource(R.string.page_edit)) }, { close(); edit() })
        DropdownMenuItem({ Text(stringResource(R.string.widget_add)) }, { close(); addWidget(context, page.id) })
        DropdownMenuItem({ Text(stringResource(R.string.menu_look)) }, { open(Intent(context, MainActivity::class.java).setAction("app.nightsky.LOOK")) })
        DropdownMenuItem({ Text(stringResource(R.string.menu_home)) }, { open(Intent(context, HomeSetupActivity::class.java)) })
        HorizontalDivider()
        DropdownMenuItem({ Text(stringResource(R.string.menu_app)) }, { open(Intent(context, MainActivity::class.java)) })
    }
}

/** Pull down past the top for [down], at once; pull up past the end and let go for [up]. */
@Composable
private fun rememberPull(up: () -> Unit = {}, down: () -> Unit): NestedScrollConnection {
    val needed = with(LocalDensity.current) { 60.dp.toPx() }
    val opens by rememberUpdatedState(up)
    val closes by rememberUpdatedState(down)
    return remember(needed) {
        object : NestedScrollConnection {
            private val pull = Pull(needed)
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && pull.move(consumed.y, available.y)) closes()
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.end()) opens()
                return Velocity.Zero
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppLine(item: HomeItem, asleep: Boolean, drag: HomeDrag, from: Spot?, opened: () -> Unit = {}) {
    val context = LocalContext.current
    var here by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        // On a page only the icon and the name are the app; the space beside them is an empty place, so a stray tap opens nothing.
        (if (from == null) Modifier.fillMaxWidth() else Modifier).heightIn(min = 60.dp).onPlaced { here = it }.combinedClickable(
            onLongClickLabel = stringResource(R.string.options), onLongClick = { drag.holdApp(item, from, here) },
        ) { item.open(context); opened() }.padding(end = if (from == null) 0.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ItemIcon(item, asleep, 44)
        Text(item.label, style = MaterialTheme.typography.titleLarge.copy(shadow = OnPicture), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Every app. The search sits at the bottom, by the thumb and above the keyboard; pull down for the home page. */
@Composable
private fun AllApps(gate: Gate, apps: List<AppItem>?, rev: Long, drag: HomeDrag, close: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val pull = rememberPull(down = close)
    val newest = remember(rev) { gate.settings.newestFirst }
    val locale = LocalConfiguration.current.locales[0]
    val groups = remember(apps, newest, locale) {
        if (newest) AppLists.byDate(apps.orEmpty(), LocalDate.now(), ZoneId.systemDefault(), WeekFields.of(locale).firstDayOfWeek) else emptyList()
    }
    val shown = remember(apps, groups, query) { AppLists.search(if (newest) groups.flatMap { it.apps } else apps.orEmpty(), query) }
    LaunchedEffect(Unit) { if (gate.settings.searchFirst) focus.requestFocus() }
    LaunchedEffect(query, newest) { list.scrollToItem(0) }
    fun open(app: AppItem) { FullTheme.launch(context, app.pkg); close() }
    Column(Modifier.fillMaxSize().imePadding().padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
        if (apps == null) Note(stringResource(R.string.loading)) else if (shown.isEmpty()) Note(stringResource(R.string.no_match))
        Box(Modifier.weight(1f).nestedScroll(pull)) {
            LazyColumn(
                Modifier.fillMaxSize().padding(end = RailWidth), list,
                // The few matches of a search sit right above the words typed.
                verticalArrangement = if (query.isBlank()) Arrangement.Top else Arrangement.Bottom,
            ) {
                fun lines(some: List<AppItem>) = items(some, key = { it.pkg }) { app ->
                    AppLine(remember(app) { HomeItem(app.pkg, app) }, remember(rev, app.pkg) { gate.isAsleep(app.pkg) }, drag, null, close)
                }
                if (newest && query.isBlank()) groups.forEach { g ->
                    item(key = "since ${g.since} ${g.month}", contentType = "since") { SinceTitle(g, locale) }
                    lines(g.apps)
                } else lines(shown)
            }
            // Letters only find their place in a list from A to Z.
            if (!newest) LetterRail(shown.map { it.label }, { list.firstVisibleItemIndex }) { list.scrollToItem(it) }
        }
        val search = @Composable { m: Modifier ->
            SearchBox(query, m.focusRequester(focus), { shown.firstOrNull()?.takeIf { query.isNotBlank() }?.let(::open) }) { query = it }
        }
        val order = @Composable {
            Row(Modifier.selectableGroup().padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
                Chip(stringResource(R.string.order_name), !newest) { gate.settings.newestFirst = false }
                Chip(stringResource(R.string.order_newest), newest) { gate.settings.newestFirst = true }
            }
        }
        // With large letters the two would leave no room to type.
        if (LocalDensity.current.fontScale > 1.3f) { order(); search(Modifier.padding(end = 16.dp)) }
        else Row(Modifier.padding(top = 8.dp, end = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { search(Modifier.weight(1f)); order() }
    }
}

@Composable
private fun SinceTitle(group: AppGroup, locale: Locale) = Text(
    when (group.since) {
        Since.WEEK -> stringResource(R.string.since_week)
        Since.MONTH -> stringResource(R.string.since_month)
        Since.PHONE -> stringResource(R.string.since_phone)
        Since.EARLIER -> group.month!!.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
    },
    Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(shadow = OnPicture),
)
