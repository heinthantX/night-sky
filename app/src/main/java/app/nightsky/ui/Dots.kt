package app.nightsky.ui

import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Seconds since this part of the screen appeared, about 12 times a second like the wallpaper. */
@Composable
fun seconds(): () -> Float {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        while (true) {
            t = (android.os.SystemClock.elapsedRealtime() - start) / 1000f
            delay(80)
        }
    }
    return { t }
}

/** A Compose canvas for the drawing code that widgets and wallpaper share. */
@Composable
fun NativeCanvas(modifier: Modifier, draw: (AndroidCanvas, Float, Float) -> Unit) =
    Canvas(modifier) { drawIntoCanvas { draw(it.nativeCanvas, size.width, size.height) } }

/** Small dot-matrix icon: every '1' is a dot. */
@Composable
fun DotIcon(rows: List<String>, color: Color) = Canvas(Modifier.size(24.dp)) {
    val p = size.width / rows[0].length
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c == '1') drawCircle(color, p * 0.4f, androidx.compose.ui.geometry.Offset((x + 0.5f) * p, (y + 0.5f) * p))
        }
    }
}
