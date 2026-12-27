package app.nightsky.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import android.content.Intent
import app.nightsky.AppLists
import app.nightsky.R
import app.nightsky.home.FullTheme
import app.nightsky.home.HomeSetupActivity
import app.nightsky.core.Gate
import app.nightsky.core.Mood
import app.nightsky.core.Picture
import app.nightsky.core.Scene
import app.nightsky.core.Shuffle
import app.nightsky.look.Frame
import app.nightsky.look.Icons
import app.nightsky.look.Look
import app.nightsky.look.OwnPictures
import app.nightsky.look.SkyArt
import app.nightsky.look.SkyWidget
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private fun sceneName(s: Scene) = when (s) {
    Scene.AURORA -> R.string.scene_aurora
    Scene.KOI -> R.string.scene_koi
    Scene.JELLY -> R.string.scene_jelly
    Scene.HOLE -> R.string.scene_hole
    Scene.WHALE -> R.string.scene_whale
    Scene.LAVA -> R.string.scene_lava
    Scene.CITY -> R.string.scene_city
    Scene.CAT -> R.string.scene_cat
    Scene.PAPER -> R.string.scene_paper
    Scene.INK -> R.string.scene_ink
    Scene.STARS -> R.string.scene_stars
    Scene.MOON -> R.string.scene_moon
    Scene.BOAT -> R.string.scene_boat
    Scene.RAIN -> R.string.scene_rain
    Scene.PEAKS -> R.string.scene_peaks
    Scene.PLANET -> R.string.scene_planet
}

private fun shuffleName(s: Shuffle) = when (s) {
    Shuffle.MANUAL -> R.string.shuffle_manual
    Shuffle.UNLOCK -> R.string.shuffle_unlock
    Shuffle.DAY -> R.string.shuffle_day
    Shuffle.TURN_BACK -> R.string.shuffle_back
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookPage(gate: Gate, tick: Long, iconsPage: () -> Unit) {
    val context = LocalContext.current
    val current = remember(tick) { gate.settings.picture }
    val shuffle = remember(tick) { gate.settings.shuffle }
    val glow = remember(tick) { gate.settings.glow }
    val on = remember(tick) { Look.isWallpaperOn(context) }
    val moods = remember(tick) { gate.constellation() }
    val ticked = remember(tick) { gate.settings.shufflePictures }
    val time = seconds()

    Page {
        Title(stringResource(R.string.look_title))
        Card {
            Note(stringResource(R.string.home_open_note))
            MainButton(stringResource(R.string.home_open)) { context.startActivity(Intent(context, HomeSetupActivity::class.java)) }
        }
        Heading(stringResource(R.string.icons_title))
        IconStyles(gate)
        // Only another home screen has its own icon pack choice.
        if (!remember(tick) { FullTheme.isOn(context) }) LineButton(stringResource(R.string.icons_how), onClick = iconsPage)
        Pictures(gate, tick, current, ticked, moods, time)
        Card { SwitchRow(stringResource(R.string.still_title), remember(tick) { gate.settings.stillWallpaper }, stringResource(R.string.still_note)) { gate.settings.stillWallpaper = it } }
        Heading(stringResource(R.string.brightness, glow))
        val brightness = stringResource(R.string.brightness_label)
        Slider(
            glow.toFloat(), { gate.settings.glow = (it / 5).roundToInt() * 5 },
            Modifier.semantics { contentDescription = brightness }, valueRange = 10f..100f,
        )
        MainButton(stringResource(R.string.shuffle_now), enabled = (ticked - current).isNotEmpty()) { gate.settings.shufflePicture() }
        Heading(stringResource(R.string.shuffle_title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Shuffle.entries.forEach { Chip(stringResource(shuffleName(it)), it == shuffle) { gate.settings.shuffle = it } }
        }
        if (!on && shuffle != Shuffle.MANUAL) Card {
            Text(stringResource(R.string.other_wallpaper), style = MaterialTheme.typography.titleMedium)
            Note(stringResource(R.string.other_wallpaper_note))
        }
        Heading(stringResource(R.string.wallpaper_title))
        if (on) Note(stringResource(R.string.wallpaper_on))
        MainButton(stringResource(R.string.set_wallpaper)) {
            runCatching { context.startActivity(Look.wallpaperIntent(context)) }
                .onFailure { Toast.makeText(context, R.string.wallpaper_failed, Toast.LENGTH_LONG).show() }
        }
        Heading(stringResource(R.string.widgets_title))
        SkyWidget.entries.forEach { widget ->
            val name = stringResource(Look.label(widget))
            val add = stringResource(R.string.add_named, name)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                WidgetPicture(widget)
                Text(name, Modifier.weight(1f))
                LineButton(stringResource(R.string.add), Modifier.semantics { contentDescription = add }) {
                    if (!Look.pin(context, widget)) Toast.makeText(context, R.string.pin_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
private fun WidgetPicture(kind: SkyWidget) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, kind) { value = withContext(Dispatchers.Default) { Look.preview(context, kind, 240) } }
    Box(Modifier.size(84.dp).background(Tile, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))) { image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
}

/** The pictures to choose from, for the home screen or for the lock screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pictures(gate: Gate, tick: Long, home: Picture, ticked: Set<Picture>, moods: List<Mood>, time: () -> Float) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val own = remember(tick) { gate.settings.ownPictures }
    val lock = remember(tick) { gate.settings.lockPicture }
    var forLock by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Bitmap?>(null) }
    val size = remember { screenSize(context) }
    val turn = remember { Mutex() }
    var setting by remember { mutableStateOf<Job?>(null) }
    fun say(text: Int) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun choose(p: Picture?) {
        if (!forLock) { if (p != null) gate.settings.picture = p; return }
        gate.settings.lockPicture = p
        // Quick taps: the ones before are dropped, or end first, so the last tap wins.
        setting?.cancel()
        setting = scope.launch {
            val result = turn.withLock { withContext(Dispatchers.Default) { Look.showOnLock(context, size.first, size.second, p, moods, gate.settings.glow) } }
            say(
                when (result) {
                    Look.OnLock.MOVES -> R.string.lock_moves
                    Look.OnLock.STILL -> R.string.lock_still
                    Look.OnLock.SAME -> R.string.lock_same_done
                    Look.OnLock.FAILED -> R.string.lock_failed
                },
            )
        }
    }
    fun remove(p: Picture) {
        val locked = p == gate.settings.lockPicture
        gate.settings.removeOwnPicture(p)
        scope.launch {
            OwnPictures.delete(context, p)
            if (locked) turn.withLock { withContext(Dispatchers.Default) { Look.takeOffLock(context) } }
        }
    }
    fun open(uri: Uri?) {
        if (uri != null) scope.launch {
            editing = withContext(Dispatchers.IO) { runCatching { OwnPictures.load(context.applicationContext, uri) }.getOrNull() }
            if (editing == null) say(R.string.own_failed)
        }
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), ::open)
    val drawing = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), ::open)
    editing?.let { bitmap ->
        PictureEditor(bitmap, { editing = null }) { placing ->
            editing = null
            scope.launch {
                val saved = withContext(Dispatchers.IO) { runCatching { OwnPictures.save(context, size.first, size.second, bitmap, placing) }.getOrNull() }
                if (saved == null) say(R.string.own_failed) else { gate.settings.addOwnPicture(saved); choose(saved) }
            }
        }
    }

    Heading(stringResource(R.string.background_title))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.for_home), !forLock) { forLock = false }
        Chip(stringResource(R.string.for_lock), forLock) { forLock = true }
    }
    Note(stringResource(if (forLock) R.string.lock_picture_note else R.string.background_note), Modifier.padding(top = 8.dp))
    if (forLock) SwitchRow(stringResource(R.string.lock_same), lock == null) { choose(if (it) null else home) }
    val chosen = if (forLock) lock else home

    // Each picture is prepared by the graphics chip, so they appear one after another instead of all at once.
    var ready by remember { mutableIntStateOf(0) }
    LaunchedEffect(own.size) { while (ready < Scene.entries.size + own.size) { delay(40); ready++ } }
    val groups = listOf(R.string.scenes_own to own) +
        Scene.entries.groupBy { it.dots }.map { (dots, scenes) -> (if (dots) R.string.scenes_dots else R.string.scenes_art) to scenes.map(::Picture) }
    var before = 0
    groups.forEach { (title, pictures) ->
        val start = before
        before += pictures.size
        Text(stringResource(title), Modifier.padding(top = 10.dp, bottom = 6.dp))
        if (title == R.string.scenes_own) FlowRow(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(stringResource(R.string.own_photo)) { runCatching { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { say(R.string.own_failed) } }
            LineButton(stringResource(R.string.own_svg)) { runCatching { drawing.launch(arrayOf("image/svg+xml", "image/*")) }.onFailure { say(R.string.own_failed) } }
        }
        pictures.withIndex().chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (i, p) ->
                    key(p) {
                        PictureCard(
                            p, p.scene?.let { stringResource(sceneName(it)) } ?: stringResource(R.string.own_name, i + 1), p == chosen,
                            if (forLock) null else p in ticked, start + i < ready, time, moods, Modifier.weight(1f), { choose(p) },
                            { on -> gate.settings.shufflePictures = if (on) ticked + p else ticked - p },
                            if (p.scene != null) null else ({ remove(p) }),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One picture to choose. Only the chosen one moves. The tick in its corner, if any, lets a shuffle use it. */
@Composable
private fun PictureCard(
    picture: Picture, name: String, chosen: Boolean, ticked: Boolean?, ready: Boolean, time: () -> Float, moods: List<Mood>,
    modifier: Modifier, choose: () -> Unit, tick: (Boolean) -> Unit, remove: (() -> Unit)?,
) {
    val context = LocalContext.current
    val art = remember { SkyArt(context) }
    val says = stringResource(R.string.shuffle_uses, name)
    Box(modifier) {
        Column {
            Column(Modifier.selectable(chosen, role = Role.RadioButton, onClick = choose)) {
                NativeCanvas(
                    Modifier.fillMaxWidth().aspectRatio(9f / 15f)
                        .border(if (chosen) 3.dp else 1.dp, if (chosen) Color.White else Color(0xFF3A3A3A), RoundedCornerShape(12.dp))
                        .padding(3.dp).clip(RoundedCornerShape(10.dp)),
                ) { canvas, w, h ->
                    if (ready) art.draw(canvas, w, h, Frame(picture, SkyArt.STILL_SECONDS + if (chosen) time() else 0f, moods = moods, scale = 1f))
                }
                Text(name)
            }
            if (remove != null) {
                val what = stringResource(R.string.own_remove, name)
                Text(
                    stringResource(R.string.remove), color = Soft,
                    modifier = Modifier.clickable(onClick = remove).padding(vertical = 12.dp).semantics { contentDescription = what },
                )
            }
        }
        if (ticked != null) Checkbox(
            ticked, tick, Modifier.align(Alignment.TopEnd).semantics { contentDescription = says },
            colors = CheckboxDefaults.colors(checkedColor = Color.White, checkmarkColor = Color(0xFF111111), uncheckedColor = Color.White),
        )
    }
}

/** Night Sky's own icon style, with a sample of how awake and asleep look in it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconStyles(gate: Gate) {
    val context = LocalContext.current
    val rev by gate.settings.rev.collectAsState()
    val style = remember(rev) { gate.settings.iconStyle }
    val packs = remember { Icons.packs(context) }
    val names = listOf(
        Icons.NIGHT to stringResource(R.string.app_name), Icons.NOTHING to stringResource(R.string.icons_nothing),
        Icons.PHONE to stringResource(R.string.icons_phone),
    ) + packs.map { it.pkg to it.label }
    Note(stringResource(R.string.icons_style_note))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { (key, name) -> Chip(name, key == style) { gate.settings.iconStyle = key } }
    }
    val sample = installedApps(Unit)?.let { AppLists.asleepFirst(it, gate::isAsleep) }.orEmpty()
    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        (sample.take(2) + sample.takeLast(2)).distinct().forEach { Character(it, gate.isAsleep(it.pkg)) }
    }
}

@Composable
fun IconsPage(back: () -> Unit) = Page {
    Title(stringResource(R.string.icons_title))
    listOf(R.string.icons_step1, R.string.icons_step2, R.string.icons_step3).forEachIndexed { i, step ->
        Card { Text("${i + 1}. " + stringResource(step)) }
    }
    MainButton(stringResource(R.string.done), onClick = back)
}
