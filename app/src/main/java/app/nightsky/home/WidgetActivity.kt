package app.nightsky.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.PinItemRequest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.core.NightSky
import app.nightsky.core.PageSlot
import app.nightsky.look.Look
import app.nightsky.ui.Card
import app.nightsky.ui.LetterRail
import app.nightsky.ui.LineButton
import app.nightsky.ui.NightTheme
import app.nightsky.ui.Note
import app.nightsky.ui.RailWidth
import app.nightsky.ui.SearchBox
import app.nightsky.ui.Title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Puts a widget on a home page. It is opened with a page, and then lists every widget of the phone,
 * or by Android with a widget or a shortcut some app wants to add, and then asks for the page.
 */
class WidgetActivity : ComponentActivity() {
    private val host by lazy { AppWidgetHost(applicationContext, HomeWidgets.HOST) }
    private val manager by lazy { AppWidgetManager.getInstance(this) }
    private var request: PinItemRequest? = null
    private var page = ""
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    private val bind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configure() else drop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        page = savedInstanceState?.getString("page") ?: intent.getStringExtra("page").orEmpty()
        id = savedInstanceState?.getInt("id") ?: AppWidgetManager.INVALID_APPWIDGET_ID
        request = runCatching { getSystemService(LauncherApps::class.java).getPinItemRequest(intent) }.getOrNull()
            ?.takeIf { it.isValid }
        val offered = request?.getAppWidgetProviderInfo(this)
        val shortcut = request?.shortcutInfo
        if (offered == null && shortcut == null && page.isEmpty()) return finish()
        HomeWidgets.choosing = true
        val gate = NightSky.gate(this)
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (shortcut != null) ShortcutChoice(gate, Shortcuts.label(shortcut), ::finish) { page = it; keepShortcut(Link.shortcut(shortcut.`package`, shortcut.id)) }
                    else if (offered != null) PageChoice(gate, offered.loadLabel(packageManager), ::finish) { page = it; place(offered) }
                    else WidgetChoice(::finish, ::place)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page)
        outState.putInt("id", id)
    }

    override fun onDestroy() {
        if (isFinishing) HomeWidgets.choosing = false
        super.onDestroy()
    }

    private fun place(info: AppWidgetProviderInfo) {
        drop()
        id = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) return configure()
        // Android asks the user once whether Night Sky may show widgets.
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        runCatching { bind.launch(ask) }.onFailure { drop(); say(getString(R.string.widget_failed)) }
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(id) ?: return drop()
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) return keep()
        // Some widgets ask for their settings first; if that screen cannot open, the widget still works.
        runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, CONFIGURE, null) }.onFailure { keep() }
    }

    @Deprecated("AppWidgetHost still answers only through this")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CONFIGURE) if (resultCode == Activity.RESULT_OK) keep() else drop()
    }

    /** Android pins it with the answer; only then it is written down, and pinned together with the others of its app. */
    private fun keepShortcut(link: Link) {
        val s = NightSky.gate(this).settings
        if (runCatching { request?.accept() }.getOrNull() != true) return say(getString(R.string.widget_failed))
        s.homePages = s.homePages.map { p -> if (p.id == page && link.entry !in p.apps) p.copy(apps = FullTheme.here(this, p.apps) + link.entry) else p }
        Shortcuts.syncPins(this, s)
        say(getString(R.string.shortcut_added))
        startActivity(FullTheme.pageIntent(this, page))
        finish()
    }

    private fun keep() {
        HomeWidgets.add(this, page, id)
        request?.let { r ->
            runCatching { r.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }) }
            startActivity(FullTheme.pageIntent(this, page))
        }
        id = AppWidgetManager.INVALID_APPWIDGET_ID
        say(getString(R.string.widget_added))
        finish()
    }

    private fun drop() {
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) host.deleteAppWidgetId(id)
        id = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private companion object { const val CONFIGURE = 41 }
}

@Composable
private fun PageChoice(gate: Gate, widget: String, cancel: () -> Unit, pick: (String) -> Unit) {
    val context = LocalContext.current
    val pages = remember { gate.settings.homePages.map { it to HomeWidgets.slots(context, it.id).size } }
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp)) {
        item { Title(stringResource(R.string.widget_where)); Note(widget) }
        items(pages, { it.first.id }) { (page, count) ->
            val full = count >= PageSlot.MAX_ON_PAGE
            Box(Modifier.clickable(!full, role = Role.Button) { pick(page.id) }) {
                Card {
                    Text(page.name, style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(if (full) R.string.widget_page_full else R.string.widget_count_here, count, PageSlot.MAX_ON_PAGE))
                }
            }
        }
        item { LineButton(stringResource(R.string.cancel), onClick = cancel) }
    }
}

@Composable
private fun ShortcutChoice(gate: Gate, name: String, cancel: () -> Unit, pick: (String) -> Unit) {
    val context = LocalContext.current
    val pages = remember { gate.settings.homePages.map { it to FullTheme.here(context, it.apps).size } }
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp)) {
        item { Title(stringResource(R.string.widget_where)); Note(name) }
        items(pages, { it.first.id }) { (page, count) ->
            val full = count >= HomePages.MAX_APPS
            Box(Modifier.clickable(!full, role = Role.Button) { pick(page.id) }) {
                Card {
                    Text(page.name, style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(if (full) R.string.place_apps_full else R.string.place_apps_here, count, HomePages.MAX_APPS))
                }
            }
        }
        item { LineButton(stringResource(R.string.cancel), onClick = cancel) }
    }
}

private class Choice(val info: AppWidgetProviderInfo, val app: String, val name: String)

private fun choices(c: Context) = AppWidgetManager.getInstance(c).installedProviders
    .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
    .map { Choice(it, LockLinks.appName(c, it.provider.packageName), it.loadLabel(c.packageManager)) }
    .sortedWith(compareBy({ it.app.lowercase() }, { it.name.lowercase() }))

@Composable
private fun WidgetChoice(cancel: () -> Unit, pick: (AppWidgetProviderInfo) -> Unit) {
    val context = LocalContext.current
    val all by produceState<List<Choice>?>(null) { value = withContext(Dispatchers.IO) { choices(context) } }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(all, query) { all.orEmpty().filter { "${it.app} ${it.name}".contains(query.trim(), true) } }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Title(stringResource(R.string.widget_add)) }
            LineButton(stringResource(R.string.cancel), onClick = cancel)
        }
        Note(stringResource(R.string.widget_nothing_note), Modifier.padding(bottom = 8.dp, end = 12.dp))
        if (all == null) Note(stringResource(R.string.loading)) else if (shown.isEmpty()) Note(stringResource(R.string.no_match))
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().padding(end = RailWidth), list) {
                items(shown, { it.info.provider.flattenToString() + it.info.profile }) { w ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 96.dp).clickable(role = Role.Button) { pick(w.info) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Preview(w.info)
                        Column(Modifier.weight(1f)) {
                            Text(w.name)
                            Note(w.app)
                        }
                    }
                }
            }
            LetterRail(shown.map { it.app }, { list.firstVisibleItemIndex }) { list.scrollToItem(it) }
        }
        SearchBox(query, Modifier.padding(top = 8.dp, end = 12.dp)) { query = it }
    }
}

@Composable
private fun Preview(info: AppWidgetProviderInfo) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, info.provider) {
        value = withContext(Dispatchers.IO) {
            Look.kindOf(context, info.provider)?.let { return@withContext Look.preview(context, it, 240) }
            runCatching { (info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0))?.let { small(it, 240) } }.getOrNull()
        }
    }
    Box(Modifier.size(80.dp), Alignment.Center) { image?.let { Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize()) } }
}

/** Some previews are as large as the screen, so each is drawn into a small square. */
private fun small(d: Drawable, px: Int): Bitmap {
    val w = d.intrinsicWidth.coerceAtLeast(1)
    val h = d.intrinsicHeight.coerceAtLeast(1)
    val by = px.toFloat() / maxOf(w, h)
    return createBitmap((w * by).toInt().coerceAtLeast(1), (h * by).toInt().coerceAtLeast(1)).also {
        d.setBounds(0, 0, it.width, it.height)
        d.draw(Canvas(it))
    }
}
