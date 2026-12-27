package app.nightsky.home

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.HomePage
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.ui.DotIcon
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

/** What holding an app offers: first the app's own shortcuts, each with a pin for the lock screen, then Night Sky's. */
@Composable
fun AppMenu(gate: Gate, app: AppItem, open: Boolean, page: HomePage? = null, edit: () -> Unit = {}, close: () -> Unit) {
    // Pressing home closes the menu, as on any home screen.
    val press = LocalHomePress.current
    LaunchedEffect(press) { close() }
    if (!open) return
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val px = with(LocalDensity.current) { 32.dp.roundToPx() }
    // The menu opens once the shortcuts are read, so nothing moves under the finger.
    val offers by produceState<List<Offer>?>(null, app.pkg) {
        value = withContext(Dispatchers.IO) { Shortcuts.of(context, app.pkg).map { Offer(it, Shortcuts.icon(context, it, px)) } }
    }
    val links = remember(rev) { s.lockLinks }
    val dock = remember(rev) { FullTheme.dock(context, gate) }
    val added = stringResource(R.string.lock_added)
    val removed = stringResource(R.string.lock_removed)
    val full = stringResource(R.string.lock_full, HomePages.MAX_LINKS)

    DropdownMenu(offers != null, close) {
        offers.orEmpty().forEach { o ->
            val on = o.link in links
            val says = stringResource(if (on) R.string.lock_unpin_named else R.string.lock_pin_named, o.label)
            DropdownMenuItem(
                { Text(o.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { close(); Shortcuts.start(context, o.info) },
                leadingIcon = { o.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(32.dp)) } },
                trailingIcon = {
                    IconButton({
                        val text = when (Shortcuts.toggle(context, s, o.link)) {
                            Shortcuts.Pinned.ON -> added
                            Shortcuts.Pinned.OFF -> removed
                            Shortcuts.Pinned.FULL -> full
                        }
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    }, Modifier.semantics { contentDescription = says }) { DotIcon(pin, if (on) Red else Color(0xFF8A8A8A)) }
                },
            )
        }
        if (!offers.isNullOrEmpty()) HorizontalDivider()
        val docked = app.pkg in dock
        val room = docked || dock.size < HomePages.MAX_DOCK
        DropdownMenuItem(
            { Text(stringResource(if (docked) R.string.dock_off else if (room) R.string.dock_on else R.string.dock_full)) },
            { close(); s.dock = HomePages.toggleDock(dock, app.pkg) }, enabled = room,
        )
        if (page != null) {
            DropdownMenuItem({ Text(stringResource(R.string.page_take_off)) }, {
                close()
                s.homePages = s.homePages.map { if (it.id == page.id) it.copy(apps = it.apps - app.pkg) else it }
            })
            DropdownMenuItem({ Text(stringResource(R.string.page_edit)) }, { close(); edit() })
        }
        DropdownMenuItem({ Text(stringResource(R.string.app_info)) }, { close(); FullTheme.info(context, app.pkg) })
    }
}
