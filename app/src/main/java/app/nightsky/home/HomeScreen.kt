package app.nightsky.home

import android.appwidget.AppWidgetHost
import android.content.Intent
import android.text.format.DateFormat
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePage
import app.nightsky.look.DotGlyph
import app.nightsky.look.Look
import app.nightsky.ui.Character
import app.nightsky.ui.LineButton
import app.nightsky.ui.NativeCanvas
import app.nightsky.ui.Note
import app.nightsky.ui.SearchBox
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun homeApps(key: Any): List<AppItem>? {
    val context = LocalContext.current
    val apps by produceState<List<AppItem>?>(null, key) { value = withContext(Dispatchers.IO) { FullTheme.apps(context) } }
    return apps
}

@Composable
fun HomeScreen(gate: Gate, resumes: Int, wanted: Pair<Int, String>, widgets: AppWidgetHost) {
    val context = LocalContext.current
    val rev by gate.settings.rev.collectAsState()
    val apps = homeApps(resumes)
    LaunchedEffect(apps != null) { if (apps != null) withContext(Dispatchers.IO) { FullTheme.ensurePages(context, gate, apps) } }
    val pages = remember(rev) { gate.settings.homePages }
    var all by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState { pages.size.coerceAtLeast(1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(wanted, pages.isEmpty()) {
        if (pages.isEmpty()) return@LaunchedEffect
        all = false
        pager.scrollToPage(pages.indexOfFirst { it.id == wanted.second }.coerceAtLeast(0))
    }
    // Back never leaves a home screen; it returns to the first page.
    var toFirst by remember { mutableIntStateOf(0) }
    LaunchedEffect(toFirst) { if (toFirst > 0) pager.animateScrollToPage(0) }
    BackHandler { if (all) all = false else toFirst++ }
    val setup = { edit: String? -> context.startActivity(Intent(context, HomeSetupActivity::class.java).putExtra("edit", edit)) }
    // Another app's wallpaper can be bright, so white text gets a darker ground on it.
    val shade = if (remember(resumes) { Look.isWallpaperOn(context) }) 0.25f else 0.5f

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (all) 0.92f else shade)).safeDrawingPadding()) {
        if (all) AllApps(gate, apps, rev) { all = false }
        else Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                pages.getOrNull(i)?.let { PageView(gate, it, i == 0, apps, resumes, rev, widgets, setup) { all = true } }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (pages.size > 1) PageDots(pages.map { it.name }, pager.currentPage) { scope.launch { pager.animateScrollToPage(it) } }
                }
                LineButton(stringResource(R.string.all_apps)) { all = true }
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
    gate: Gate, page: HomePage, first: Boolean, apps: List<AppItem>?, resumes: Int, rev: Long,
    widgets: AppWidgetHost, setup: (String?) -> Unit, openAll: () -> Unit,
) {
    val context = LocalContext.current
    val pull = with(LocalDensity.current) { 60.dp.toPx() }
    val up = remember(pull) { SwipeUp(pull, openAll) }
    BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(up)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { setup(null) }) }.padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (first) Clock() else Text(page.name, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            PageWidget(widgets, page.id, resumes)
            Spacer(Modifier.weight(1f))
            val shown = page.apps.mapNotNull { pkg -> apps?.firstOrNull { it.pkg == pkg } }
            if (apps != null && shown.isEmpty()) Note(stringResource(R.string.page_empty))
            shown.forEach { app ->
                var menu by remember(app.pkg) { mutableStateOf(false) }
                Box {
                    AppLine(app, remember(rev, app.pkg) { gate.isAsleep(app.pkg) }, stringResource(R.string.options), { menu = true })
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.page_take_off)) }, {
                            menu = false
                            gate.settings.homePages = gate.settings.homePages.map { if (it.id == page.id) it.copy(apps = it.apps - app.pkg) else it }
                        })
                        DropdownMenuItem({ Text(stringResource(R.string.page_edit)) }, { menu = false; setup(page.id) })
                        DropdownMenuItem({ Text(stringResource(R.string.app_info)) }, { menu = false; FullTheme.info(context, app.pkg) })
                    }
                }
            }
        }
    }
}

/** Opens the app list when the user keeps pulling up and the page has nothing left to scroll. */
private class SwipeUp(private val needed: Float, private val open: () -> Unit) : NestedScrollConnection {
    private var pulled = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) pulled = if (available.y < 0) pulled - available.y else 0f
        return Offset.Zero
    }
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pulled > needed) open()
        pulled = 0f
        return Velocity.Zero
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppLine(app: AppItem, asleep: Boolean, holdLabel: String, hold: () -> Unit, opened: () -> Unit = {}) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).combinedClickable(
            onLongClickLabel = holdLabel, onLongClick = hold,
        ) { FullTheme.launch(context, app.pkg); opened() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Character(app, asleep, 44)
        Text(app.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AllApps(gate: Gate, apps: List<AppItem>?, rev: Long, opened: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        SearchBox(query) { query = it }
        if (apps == null) Note(stringResource(R.string.loading))
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            items(AppLists.search(apps.orEmpty(), query), key = { it.pkg }) { app ->
                AppLine(app, remember(rev, app.pkg) { gate.isAsleep(app.pkg) }, stringResource(R.string.app_info), { FullTheme.info(context, app.pkg) }, opened)
            }
        }
    }
}

/** Hours and minutes as dots, with the date below. */
@Composable
private fun Clock() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            // A short step also follows a changed clock or time zone.
            delay(1_000L * (if (now.second >= 50) 1 else 10))
        }
    }
    val time = now.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm"))
    val rows = remember(time) { clockRows(time) }
    val locale = LocalConfiguration.current.locales[0]
    NativeCanvas(Modifier.padding(top = 12.dp).width(236.dp).height(236.dp * rows.size / rows[0].length).semantics { contentDescription = time }) { canvas, w, _ ->
        DotGlyph.draw(canvas, rows, 0f, 0f, w, android.graphics.Color.WHITE)
    }
    Text(now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)), Modifier.padding(top = 10.dp), color = Color.White)
}

/** "02:56" as rows of dots; one empty column between signs. */
internal fun clockRows(time: String): List<String> {
    val signs = time.map { ch -> if (ch == ':') List(7) { y -> if (y == 2 || y == 4) "1" else "." } else DotGlyph.digits(ch.digitToInt()) }
    return List(7) { y -> signs.joinToString(".") { it[y] } }
}
