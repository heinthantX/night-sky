package app.nightsky.ui

import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.PopupProperties

/**
 * The only way to show a menu here. A plain DropdownMenu closes when a finger touches beside it, which is also how a back swipe starts:
 * the swipe then reaches a menu that is gone and androidx.navigationevent (still in 1.2.0) throws. This one closes when the finger lifts;
 * a back swipe takes the finger away before that, and closes the menu itself.
 */
@Composable
fun Menu(
    open: Boolean, close: () -> Unit, modifier: Modifier = Modifier,
    color: Color = MenuDefaults.containerColor, shadow: Dp = MenuDefaults.ShadowElevation, content: @Composable ColumnScope.() -> Unit,
) = DropdownMenu(
    open, close, modifier, properties = PopupProperties(focusable = true, dismissOnClickOutside = false), containerColor = color, shadowElevation = shadow,
) {
    ClosesBeside(close)
    content()
}

@Composable
private fun ClosesBeside(close: () -> Unit) {
    val closes by rememberUpdatedState(close)
    val window = LocalView.current.parent as? View
    DisposableEffect(window) {
        var beside = false
        window?.setOnTouchListener { v, e ->
            val out = e.x < 0 || e.y < 0 || e.x >= v.width || e.y >= v.height
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> beside = out
                MotionEvent.ACTION_CANCEL -> beside = false
                MotionEvent.ACTION_UP -> if (beside) { beside = false; closes() }
            }
            out
        }
        onDispose { window?.setOnTouchListener(null) }
    }
}
