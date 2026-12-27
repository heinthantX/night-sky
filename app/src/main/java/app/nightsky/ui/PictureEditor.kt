package app.nightsky.ui

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nightsky.R
import app.nightsky.look.OwnPictures
import app.nightsky.look.Placing

/** The size of the whole screen in pixels, bars included. */
fun screenSize(c: android.content.Context): Pair<Int, Int> =
    c.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.let { minOf(it.width(), it.height()) to maxOf(it.width(), it.height()) }

/** Places a photo or drawing on a small copy of the screen: one finger moves it, two make it larger or smaller. */
@Composable
fun PictureEditor(picture: Bitmap, cancel: () -> Unit, use: (Placing) -> Unit) {
    val context = LocalContext.current
    val (sw, sh) = remember { screenSize(context) }
    val around = remember(picture) { OwnPictures.around(picture) }
    var placing by remember(picture) { mutableStateOf(Placing()) }
    val whole = remember(picture) { OwnPictures.wholeZoom(picture, sw.toFloat(), sh.toFloat()) }
    val says = stringResource(R.string.own_place_note)
    Dialog(cancel, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading(stringResource(R.string.own_place))
            Note(says)
            NativeCanvas(
                Modifier.weight(1f).aspectRatio(sw.toFloat() / sh, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(20.dp))
                    .semantics { contentDescription = says }
                    .pointerInput(picture) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val z = (placing.zoom * zoom).coerceIn(whole, OwnPictures.MAX_ZOOM)
                            val by = z / placing.zoom
                            placing = OwnPictures.hold(Placing(z, placing.dx * by + pan.x / w, placing.dy * by + pan.y / h), picture, w, h)
                        }
                    },
            ) { canvas, w, h -> OwnPictures.draw(canvas, w, h, picture, around, placing) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.own_fill), placing.zoom == 1f) { placing = Placing() }
                if (whole < 0.99f) Chip(stringResource(R.string.own_whole), placing.zoom == whole) { placing = Placing(whole) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton(stringResource(R.string.cancel), onClick = cancel)
                MainButton(stringResource(R.string.own_use)) { use(placing) }
            }
        }
    }
}
