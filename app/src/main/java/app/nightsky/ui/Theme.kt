package app.nightsky.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nightsky.look.Look

val Tile = Color(0xFF1A1A1A)
val Soft = Color(0xFFB8B8B8)
val Red = Color(0xFFFF3B30)

@Composable
fun NightTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val title = remember { FontFamily(Look.fontTitle(context)) }
    val text = remember { FontFamily(Look.fontText(context)) }
    val colors = darkColorScheme(
        primary = Red, onPrimary = Color.Black, primaryContainer = Color(0xFF5A1A15), onPrimaryContainer = Color.White, secondary = Color.White, onSecondary = Color(0xFF111111),
        secondaryContainer = Color(0xFF2A2A2A), onSecondaryContainer = Color.White,
        background = Color.Black, onBackground = Color.White, surface = Color.Black, onSurface = Color.White,
        surfaceVariant = Tile, onSurfaceVariant = Soft, surfaceContainer = Tile, surfaceContainerHigh = Tile,
        surfaceContainerHighest = Color(0xFF2A2A2A), outline = Color(0xFF777777), outlineVariant = Color(0xFF333333),
        error = Red,
    )
    val base = Typography()
    val type = Typography(
        headlineLarge = base.headlineLarge.copy(fontFamily = title),
        headlineMedium = base.headlineMedium.copy(fontFamily = title),
        titleLarge = base.titleLarge.copy(fontFamily = text),
        titleMedium = base.titleMedium.copy(fontFamily = text, fontSize = 18.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = text),
        bodyMedium = base.bodyMedium.copy(fontFamily = text),
        bodySmall = base.bodySmall.copy(fontFamily = text),
        labelLarge = base.labelLarge.copy(fontFamily = text, fontSize = 16.sp),
        labelMedium = base.labelMedium.copy(fontFamily = text),
        labelSmall = base.labelSmall.copy(fontFamily = text),
    )
    // Screens without a Surface, like the pause, would otherwise write black on black.
    MaterialTheme(colorScheme = colors, typography = type) { CompositionLocalProvider(LocalContentColor provides Color.White, content = content) }
}

@Composable
fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(vertical = 8.dp).semantics { heading() })

@Composable
fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() })

@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Soft, style = MaterialTheme.typography.bodyMedium, modifier = modifier)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF111111)),
    ) { Text(text) }

@Composable
fun LineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(text) }

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Tile, RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )

/** The whole row toggles, so TalkBack reads the label together with the state. */
@Composable
fun SwitchRow(label: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            if (note != null) Note(note)
        }
        Switch(checked, onCheckedChange = null)
    }

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) =
    Text(
        text,
        color = if (selected) Color(0xFF111111) else Color.White,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .background(if (selected) Color.White else Color.Black, CircleShape)
            .border(1.5.dp, if (selected) Color.White else Color(0xFF666666), CircleShape)
            .toggleable(selected, role = Role.RadioButton) { onClick() }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    )

@Composable
fun Dot(color: Color, size: Int = 10) = androidx.compose.foundation.layout.Box(Modifier.size(size.dp).background(color, CircleShape))
