package app.nightsky.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.Phone
import app.nightsky.R
import app.nightsky.core.NightSky
import app.nightsky.look.Icons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed apps, read off the main thread; null while loading. */
@Composable
fun installedApps(key: Any): List<AppItem>? {
    val context: Context = LocalContext.current
    val apps by produceState<List<AppItem>?>(null, key) { value = withContext(Dispatchers.IO) { Phone.apps(context) } }
    return apps
}

@Composable
fun Character(app: AppItem, asleep: Boolean, size: Int = 56) {
    val px = with(LocalDensity.current) { size.dp.roundToPx() }
    val context = LocalContext.current
    val settings = remember { NightSky.gate(context).settings }
    val rev by settings.rev.collectAsState()
    val style = remember(rev) { settings.iconStyle }
    fun make() = Icons.bitmap(context, px, app.pkg, app.label, asleep).asImageBitmap()
    // Another pack's pictures are read from its package, so they come a moment later.
    val image by produceState(remember(style) { if (Icons.isInstant(context)) make() else null }, app.pkg, asleep, px, style) {
        value = withContext(Dispatchers.IO) { make() }
    }
    // The name next to it says which app this is.
    Box(Modifier.size(size.dp)) { image?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) } }
}

@Composable
fun SearchBox(query: String, modifier: Modifier = Modifier, go: () -> Unit = {}, onChange: (String) -> Unit) =
    OutlinedTextField(
        query, onChange, modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
        label = { Text(stringResource(R.string.search_apps)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }),
    )
