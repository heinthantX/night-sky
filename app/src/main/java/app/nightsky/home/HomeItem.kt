package app.nightsky.home

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.core.Link
import app.nightsky.ui.Character
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How a shortcut looks; [alive] is false once its app has taken it back. */
class ShortcutLook(val label: String, val icon: Bitmap?, val alive: Boolean)

/** One thing on a page or in the bottom row: an app, or one of an app's own shortcuts. */
class HomeItem(val entry: String, val app: AppItem, private val look: ShortcutLook? = null) {
    val link: Link = Link.ofEntry(entry)
    val isApp get() = link.kind == Link.Kind.APP
    /** A shortcut that is gone still opens its app, so it takes the app's name. */
    val label get() = look?.takeIf { it.alive }?.label ?: app.label
    val icon get() = look?.icon
    val faded get() = look?.alive == false

    fun open(c: Context) = if (isApp) FullTheme.launch(c, app.pkg) else Shortcuts.open(c, link)

    companion object {
        /** Null for an app that is no longer on the phone. */
        fun of(entry: String, apps: List<AppItem>?, looks: Map<String, ShortcutLook>): HomeItem? {
            val pkg = Link.ofEntry(entry).pkg ?: return null
            return apps?.firstOrNull { it.pkg == pkg }?.let { HomeItem(entry, it, looks[entry]) }
        }
    }
}

/** Names and pictures of the shortcuts among [entries], read off the main thread. */
@Composable
fun shortcutLooks(entries: List<String>, key: Any): Map<String, ShortcutLook> {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 56.dp.roundToPx() }
    val wanted = entries.filter { Link.ofEntry(it).kind == Link.Kind.SHORTCUT }.distinct()
    val looks by produceState(emptyMap<String, ShortcutLook>(), wanted, key) {
        value = withContext(Dispatchers.IO) {
            wanted.associateWith { e ->
                val link = Link.ofEntry(e)
                val info = Shortcuts.find(context, link)
                ShortcutLook(info?.let(Shortcuts::label).orEmpty(), info?.let { Shortcuts.icon(context, it, px) }, info != null || !Shortcuts.isGone(context, link))
            }
        }
    }
    return looks
}

/** The app's character, or the shortcut's own picture with its app small in the corner. */
@Composable
fun ItemIcon(item: HomeItem, asleep: Boolean, size: Int) {
    val icon = item.icon
    if (icon == null) return Box(Modifier.alpha(if (item.faded) 0.45f else 1f)) { Character(item.app, asleep, size) }
    Box(Modifier.size(size.dp)) {
        Image(icon.asImageBitmap(), null, Modifier.fillMaxSize().padding(2.dp).clip(CircleShape))
        Box(Modifier.align(Alignment.BottomEnd)) { Character(item.app, asleep, size * 2 / 5) }
    }
}
