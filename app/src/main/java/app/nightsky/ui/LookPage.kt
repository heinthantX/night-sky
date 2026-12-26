package app.nightsky.ui

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import app.nightsky.core.Scene
import app.nightsky.core.Shuffle
import app.nightsky.look.DotArt
import app.nightsky.look.Icons
import app.nightsky.look.Look
import app.nightsky.look.SkyWidget
import kotlin.math.roundToInt

private fun sceneName(s: Scene) = when (s) {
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

private fun widgetName(w: SkyWidget) = when (w) {
    SkyWidget.COUNT -> R.string.widget_count
    SkyWidget.WEEK -> R.string.widget_week
    SkyWidget.SKY -> R.string.widget_sky
    SkyWidget.BREATHE -> R.string.widget_breathe
    SkyWidget.DRAWER -> R.string.widget_drawer
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookPage(gate: Gate, tick: Long, iconsPage: () -> Unit) {
    val context = LocalContext.current
    val current = remember(tick) { gate.settings.scene }
    val shuffle = remember(tick) { gate.settings.shuffle }
    val glow = remember(tick) { gate.settings.glow }
    val on = remember(tick) { Look.isWallpaperOn(context) }
    val moods = remember(tick) { gate.constellation() }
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
        Heading(stringResource(R.string.background_title))
        Scene.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { scene ->
                    Column(Modifier.weight(1f).selectable(scene == current, role = Role.RadioButton) { gate.settings.scene = scene }) {
                        NativeCanvas(
                            Modifier.fillMaxWidth().aspectRatio(9f / 15f)
                                .border(if (scene == current) 3.dp else 1.dp, if (scene == current) Color.White else Color(0xFF3A3A3A), RoundedCornerShape(12.dp))
                                .padding(3.dp).clip(RoundedCornerShape(10.dp)),
                        ) { canvas, w, h -> DotArt.draw(canvas, w, h, scene, time(), 0.3f, moods, cols = 32) }
                        Text(stringResource(sceneName(scene)))
                    }
                }
            }
        }
        Heading(stringResource(R.string.brightness, glow))
        val brightness = stringResource(R.string.brightness_label)
        Slider(
            glow.toFloat(), { gate.settings.glow = (it / 5).roundToInt() * 5 },
            Modifier.semantics { contentDescription = brightness }, valueRange = 10f..100f,
        )
        MainButton(stringResource(R.string.shuffle_now)) { gate.settings.shuffleScene() }
        Heading(stringResource(R.string.shuffle_title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Shuffle.entries.forEach { Chip(stringResource(shuffleName(it)), it == shuffle) { gate.settings.shuffle = it } }
        }
        Heading(stringResource(R.string.wallpaper_title))
        if (on) Note(stringResource(R.string.wallpaper_on))
        MainButton(stringResource(R.string.set_wallpaper)) {
            runCatching { context.startActivity(Look.wallpaperIntent(context)) }
                .onFailure { Toast.makeText(context, R.string.wallpaper_failed, Toast.LENGTH_LONG).show() }
        }
        Heading(stringResource(R.string.widgets_title))
        SkyWidget.entries.forEach { widget ->
            val name = stringResource(widgetName(widget))
            val add = stringResource(R.string.add_named, name)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                LineButton(stringResource(R.string.add), Modifier.semantics { contentDescription = add }) {
                    if (!Look.pin(context, widget)) Toast.makeText(context, R.string.pin_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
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
