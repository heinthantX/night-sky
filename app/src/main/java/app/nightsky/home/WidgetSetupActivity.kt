package app.nightsky.home

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.R
import app.nightsky.look.Countdown
import app.nightsky.look.Look
import app.nightsky.look.OwnPictures
import app.nightsky.look.SkyWidget
import app.nightsky.look.WidgetNotes
import app.nightsky.ui.LineButton
import app.nightsky.ui.MainButton
import app.nightsky.ui.NightTheme
import app.nightsky.ui.Note
import app.nightsky.ui.SwitchRow
import app.nightsky.ui.Title
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks for the photo or the day of one widget: when it is added, and again whenever it is tapped. */
class WidgetSetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Leaving without a choice must not leave an empty widget behind.
        setResult(Activity.RESULT_CANCELED, answer)
        val kind = Look.kindOf(this, AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider)
        if (kind != SkyWidget.PHOTO && kind != SkyWidget.COUNTDOWN) return finish()
        val done = { Look.refreshWidgets(this); setResult(Activity.RESULT_OK, answer); finish() }
        setContent {
            NightTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) { Title(stringResource(Look.label(kind))) }
                            LineButton(stringResource(R.string.cancel), onClick = ::finish)
                        }
                        if (kind == SkyWidget.PHOTO) PhotoSetup(id, done) else CountdownSetup(id, done)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoSetup(id: Int, done: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var dots by rememberSaveable { mutableStateOf(WidgetNotes.dots(context, id)) }
    var busy by remember { mutableStateOf(false) }
    fun failed() = Toast.makeText(context, R.string.own_failed, Toast.LENGTH_LONG).show()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) picked = it }
    val photo by produceState<Bitmap?>(null, picked) {
        value = withContext(Dispatchers.IO) { runCatching { picked?.let { OwnPictures.load(context, it) } ?: WidgetNotes.photo(context, id) }.getOrNull() }
        if (picked != null && value == null) { picked = null; failed() }
    }
    val shown by produceState<Bitmap?>(null, photo, dots) {
        value = withContext(Dispatchers.Default) { photo?.let { WidgetNotes.preview(context, it, dots, 600) } }
    }
    shown?.let { Image(it.asImageBitmap(), stringResource(Look.label(SkyWidget.PHOTO)), Modifier.size(260.dp).clip(RoundedCornerShape(28.dp))) }
    LineButton(stringResource(R.string.widget_photo_pick)) {
        runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { failed() }
    }
    SwitchRow(stringResource(R.string.widget_photo_dots), dots, stringResource(R.string.widget_photo_dots_note)) { dots = it }
    MainButton(stringResource(R.string.done), enabled = photo != null && !busy) {
        busy = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { WidgetNotes.save(context.applicationContext, id, picked, dots) } }
            busy = false
            saved.onSuccess { done() }.onFailure { Log.w("NightSky", "widget photo", it); failed() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountdownSetup(id: Int, done: () -> Unit) {
    val context = LocalContext.current
    val before = remember { WidgetNotes.countdown(context, id) }
    val today = remember { LocalDate.now() }
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    var day by rememberSaveable { mutableStateOf((before?.day ?: today.plusDays(30)).toString()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(day)
    OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.widget_day_name)) }, singleLine = true)
    LineButton(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))) { choosing = true }
    Note(stringResource(R.string.widget_day_note))
    MainButton(stringResource(R.string.done), enabled = name.isNotBlank()) {
        // The ring starts on the day the date was chosen; a new name alone does not start it again.
        WidgetNotes.save(context, id, Countdown(name.trim(), date, before?.takeIf { it.day == date }?.since ?: today))
        done()
    }
    if (!choosing) return
    val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        { choosing = false },
        {
            LineButton(stringResource(R.string.done)) {
                state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                choosing = false
            }
        },
    ) { DatePicker(state) }
}
