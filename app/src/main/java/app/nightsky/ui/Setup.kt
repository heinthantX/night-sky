package app.nightsky.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.AppFilter
import app.nightsky.AppItem
import app.nightsky.AppLists
import app.nightsky.Batch
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.Watch
import app.nightsky.Watching
import app.nightsky.core.Gate
import app.nightsky.core.NightSky
import app.nightsky.core.Sleepy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val steps = listOf(usageNeed, overlayNeed, notifyNeed, batteryNeed)

/** First run: welcome, one permission per screen, then the list of sleeping apps. */
@Composable
fun Setup(gate: Gate, resumes: Int) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    when {
        step == 0 -> Page {
            Title(stringResource(R.string.welcome_title))
            Text(stringResource(R.string.welcome_text))
            MainButton(stringResource(R.string.welcome_go), Modifier.padding(top = 20.dp)) { step++ }
        }
        step <= steps.size -> Permission(steps[step - 1], resumes) { step++ }
        else -> Review(gate, resumes)
    }
}

@Composable
private fun Permission(need: Need, resumes: Int, next: () -> Unit) {
    val context = LocalContext.current
    var answers by remember { mutableIntStateOf(0) }
    val granted = remember(need, resumes, answers) { need.ok(context) }
    var asked by remember(need) { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { answers++ }
    // The pause cannot work at all without these two.
    val required = need == usageNeed || need == overlayNeed
    Page {
        Title(stringResource(need.title))
        Text(stringResource(need.why))
        if (granted) {
            Note(stringResource(R.string.allowed_now))
            MainButton(stringResource(R.string.next), Modifier.padding(top = 20.dp), onClick = next)
        } else {
            MainButton(stringResource(R.string.allow), Modifier.padding(top = 20.dp)) {
                // Android shows its own question once or twice; after that only the settings page works.
                if (need == notifyNeed && !asked) request.launch(Manifest.permission.POST_NOTIFICATIONS) else open(context, need)
                asked = true
            }
            if (!required) LineButton(stringResource(R.string.not_now), Modifier.padding(top = 8.dp), onClick = next)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Review(gate: Gate, resumes: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps = installedApps(resumes)
    val locked = remember(resumes) { NightSky.neverPause() }
    var awake by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    var starting by remember { mutableStateOf(false) }
    if (apps != null && awake == null) {
        val browsers = Phone.browsers(context)
        awake = ArrayList(apps.filterNot { Sleepy.byDefault(it.pkg, it.category, it.pkg in browsers) }.map { it.pkg })
    }
    val chosen = awake?.toSet()
    val sorted = remember(apps) { apps?.let(AppLists::byName) }
    val list = rememberLazyListState()
    val shown = AppLists.shown(
        sorted.orEmpty(), query, filter,
        // Nothing is new before the first Start.
        isAwake = { it in locked || it in chosen.orEmpty() }, isNew = { false },
    )
    fun setShown(on: Boolean) {
        awake = ArrayList(Batch.apply(chosen.orEmpty(), shown.map { it.pkg }, locked, on))
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().padding(start = 20.dp, end = RailWidth + 4.dp), list) {
        item {
            Title(stringResource(R.string.review_title))
            Note(stringResource(R.string.review_note))
            AppSearch(query, { query = it }, filter) { filter = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton(stringResource(R.string.all_asleep)) { setShown(false) }
                LineButton(stringResource(R.string.all_awake)) { setShown(true) }
            }
        }
        if (chosen == null) item { Note(stringResource(R.string.loading)) }
        else {
            if (shown.isEmpty()) item { Note(stringResource(R.string.no_match)) }
            items(shown, key = { it.pkg }) { app ->
                AppRow(app, app.pkg in locked, app.pkg in chosen, isNew = false, onAwake = { on ->
                    awake = ArrayList(Batch.apply(chosen, listOf(app.pkg), locked, on))
                })
            }
        }
        item {
            MainButton(stringResource(R.string.start), Modifier.fillMaxWidth().padding(vertical = 16.dp), enabled = chosen != null && !starting) {
                starting = true
                scope.launch { start(context, gate, apps.orEmpty(), chosen.orEmpty()) }
            }
        }
    }
    LetterRail(shown.map { it.label }, { list.firstVisibleItemIndex - 1 }) { list.scrollToItem(1 + it) }
    }
}

private suspend fun start(context: android.content.Context, gate: Gate, apps: List<AppItem>, awake: Set<String>) {
    val before = withContext(Dispatchers.IO) { Phone.usedPerDayBefore(context) }
    Watch.prefs(context).edit()
        .putLong("started_at", System.currentTimeMillis())
        .putString("baseline", Watching.encodeTimes(before))
        .apply()
    if (gate.settings.drawerOrNull == null) gate.settings.drawer = AppLists.drawerDefault(apps)
    gate.settings.allowed = awake
    Watch.setRunning(context, true)
}
