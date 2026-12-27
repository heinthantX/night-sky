package app.nightsky.home

import app.nightsky.core.Spot
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.ui.DotIcon
import app.nightsky.ui.Menu
import app.nightsky.ui.Red
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Offer(val info: ShortcutInfo, val icon: Bitmap?) {
    val label = Shortcuts.label(info)
    val link = Link.shortcut(info.`package`, info.id)
}

private val pin = listOf(".111.", ".111.", "11111", "..1..", "..1..")

/** Goes up each time the home button is pressed on the home screen. */
val LocalHomePress = compositionLocalOf { 0 }

/** What is being given a place: an app or a shortcut, with its name. */
private class Placing(val label: String, val link: Link)

/**
 * What holding an app offers: first the app's own shortcuts, then Night Sky's. The pin beside a shortcut, and "Put it on",
 * lead to one list of all the places it can go; a held shortcut can also be pulled out onto the page. [from] is where it was held.
 */
@Composable
fun AppMenu(gate: Gate, item: HomeItem, from: Spot?, drag: HomeDrag, edit: () -> Unit, close: () -> Unit) {
    // Pressing home closes the menu, as on any home screen.
    val press = LocalHomePress.current
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(press) { if (first) first = false else close() }
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val app = item.app
    val px = with(LocalDensity.current) { 32.dp.roundToPx() }
    // The menu opens once the shortcuts are read, so nothing moves under the finger.
    val offers by produceState<List<Offer>?>(null, item.entry) {
        value = if (!item.isApp) emptyList() else withContext(Dispatchers.IO) { Shortcuts.of(context, app.pkg).map { Offer(it, Shortcuts.icon(context, it, px)) } }
    }
    var placing by remember { mutableStateOf<Placing?>(null) }
    val used = remember(rev) { HomePages.shortcutsInUse(s.lockLinks, s.dock, s.homePages) }

    // While one of its shortcuts is carried away the menu stays, unseen, because it still gets the finger's moves.
    val carried = drag.moving
    Menu(
        offers != null, close, Modifier.alpha(if (carried) 0f else 1f),
        color = if (carried) Color.Transparent else MenuDefaults.containerColor, shadow = if (carried) 0.dp else MenuDefaults.ShadowElevation,
    ) {
        placing?.let { Places(gate, it, rev); return@Menu }
        offers.orEmpty().forEach { o ->
            val says = stringResource(R.string.place_named, o.label)
            DropdownMenuItem(
                { Text(o.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { close(); Shortcuts.start(context, o.info) },
                Modifier.pullsOut(drag, remember(o) { HomeItem(o.link.entry, app, ShortcutLook(o.label, o.icon, true)) }) { placing = Placing(o.label, o.link) },
                leadingIcon = { o.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(32.dp)) } },
                trailingIcon = {
                    IconButton({ placing = Placing(o.label, o.link) }, Modifier.semantics { contentDescription = says }) {
                        DotIcon(pin, if (o.link in used) Red else Color(0xFF8A8A8A))
                    }
                },
            )
        }
        if (!offers.isNullOrEmpty()) HorizontalDivider()
        DropdownMenuItem({ Text(stringResource(R.string.place_title)) }, { placing = Placing(item.label, item.link) })
        if (from == Spot.Bottom) DropdownMenuItem({ Text(stringResource(R.string.dock_off)) }, { close(); s.dock = s.dock - item.entry })
        if (from is Spot.Page) {
            DropdownMenuItem({ Text(stringResource(R.string.page_take_off)) }, {
                close()
                s.homePages = s.homePages.map { if (it.id == from.id) it.copy(apps = it.apps - item.entry) else it }
            })
            DropdownMenuItem({ Text(stringResource(R.string.page_edit)) }, { close(); edit() })
        }
        DropdownMenuItem({ Text(stringResource(R.string.app_info)) }, { close(); FullTheme.info(context, app.pkg) })
    }
}

/** Every place something can go, each with a tick. The list stays open, so it can go to several at once. */
@Composable
private fun Places(gate: Gate, what: Placing, rev: Long) {
    val context = LocalContext.current
    val s = gate.settings
    val entry = what.link.entry
    val lock = remember(rev) { s.lockLinks.filterNot { Shortcuts.isGone(context, it) } }
    val dock = remember(rev) { FullTheme.here(context, s.dock) }
    val pages = remember(rev) { s.homePages.map { it.copy(apps = FullTheme.here(context, it.apps)) } }
    Text(
        stringResource(R.string.place_named, what.label), Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 240.dp),
        color = Color(0xFFB8B8B8), style = MaterialTheme.typography.bodyMedium,
    )
    Place(stringResource(R.string.for_lock), what.link in lock, lock.size >= HomePages.MAX_LINKS) { Shortcuts.toggle(context, s, what.link) }
    Place(stringResource(R.string.place_dock), entry in dock, dock.size >= HomePages.MAX_DOCK) { s.dock = HomePages.toggleDock(dock, entry) }
    pages.forEach { p ->
        Place(stringResource(R.string.link_to_page, p.name), entry in p.apps, p.apps.size >= HomePages.MAX_APPS) {
            s.homePages = s.homePages.map { if (it.id == p.id) HomePages.toggle(p, entry) else it }
        }
    }
}

@Composable
private fun Place(name: String, on: Boolean, full: Boolean, toggle: () -> Unit) = DropdownMenuItem(
    { Text(if (full && !on) stringResource(R.string.place_full, name) else name) }, toggle,
    Modifier.semantics { selected = on }, enabled = on || !full,
    trailingIcon = { if (on) DotIcon(tick, Red) },
)

private val tick = listOf(".....", "....1", "1..1.", ".11..", ".....")
