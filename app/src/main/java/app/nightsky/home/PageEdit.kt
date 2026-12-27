package app.nightsky.home

import android.appwidget.AppWidgetHost
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.nightsky.AppItem
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.core.Grid
import app.nightsky.core.HomePage
import app.nightsky.core.HomePages
import app.nightsky.core.Link
import app.nightsky.core.PageSlot
import app.nightsky.ui.DotIcon
import app.nightsky.ui.DragList
import app.nightsky.ui.Heading
import app.nightsky.ui.LineButton
import app.nightsky.ui.MainButton
import app.nightsky.ui.Note
import app.nightsky.ui.Red
import kotlin.math.roundToInt

fun addWidget(c: Context, page: String) = c.startActivity(Intent(c, WidgetActivity::class.java).putExtra("page", page))

/** One page, changed right where it is: its name, its widgets on the grid, and its apps. Every change is saved at once. */
@Composable
fun PageEdit(gate: Gate, page: HomePage, apps: List<AppItem>?, host: AppWidgetHost, resumes: Int, done: () -> Unit) {
    val context = LocalContext.current
    val s = gate.settings
    val rev by s.rev.collectAsState()
    val scroll = rememberScrollState()
    var name by remember(page.id) { mutableStateOf(page.name) }
    var adding by remember { mutableStateOf(false) }
    val slots = remember(page.id, resumes, HomeWidgets.changes) { HomeWidgets.slots(context, page.id) }
    val looks = shortcutLooks(page.apps, rev to resumes)
    val items = remember(page.apps, apps, looks) { page.apps.mapNotNull { HomeItem.of(it, apps, looks) } }
    fun save(new: HomePage) { s.homePages = s.homePages.map { if (it.id == new.id) new else it } }
    // Only what is still on the phone counts, or a removed app would take a place nobody can free.
    val now = page.copy(apps = items.map { it.entry })

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it.take(20); if (name.isNotBlank()) save(page.copy(name = name.trim())) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.page_name)) })
            MainButton(stringResource(R.string.done), onClick = done)
        }
        Heading(stringResource(R.string.page_widgets, slots.size, PageSlot.MAX_ON_PAGE))
        if (slots.isNotEmpty()) {
            Note(stringResource(R.string.widget_move_note))
            EditGrid(host, slots, scroll) { HomeWidgets.save(context, page.id, it) }
        }
        if (slots.size < PageSlot.MAX_ON_PAGE) LineButton(stringResource(R.string.widget_add)) { addWidget(context, page.id) }
        Heading(stringResource(R.string.page_apps, items.size, HomePages.MAX_APPS))
        if (apps != null) DragList(items, { it.entry }, { new -> save(page.copy(apps = new.map { it.entry })) }) { a ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ItemIcon(a, asleep = false, size = 40)
                Text(a.label, Modifier.weight(1f))
                Remove(a.label) { save(now.copy(apps = now.apps - a.entry)) }
            }
        }
        if (apps != null && items.size < HomePages.MAX_APPS) LineButton(stringResource(R.string.page_choose)) { adding = true }
        Note(stringResource(R.string.shortcut_how))
    }
    if (adding) LinkPicker(emptyList(), apps.orEmpty(), items.map { it.link }, { adding = false }, R.string.page_choose, stays = true) {
        val next = HomePages.toggle(now, it.entry)
        save(next)
        if (next.apps.size >= HomePages.MAX_APPS) adding = false
    }
}

/** What the finger is doing with one widget. */
private class Hold(val slot: PageSlot, val sizing: Boolean)

/**
 * The widgets on their grid. Drag one to move it, drag its corner to resize it. The others make room while the finger is
 * still down, so what is seen is what will be saved.
 */
@Composable
private fun EditGrid(host: AppWidgetHost, slots: List<PageSlot>, scroll: ScrollState, save: (List<PageSlot>) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val context = LocalContext.current
    val touch = LocalHapticFeedback.current
    val at = Cells(maxWidth)
    val step = with(LocalDensity.current) { at.step.toPx() }
    var hold by remember { mutableStateOf<Hold?>(null) }
    var by by remember { mutableStateOf(Offset.Zero) }
    var topPx by remember { mutableFloatStateOf(0f) }
    val screen = LocalWindowInfo.current.containerSize.height
    val store by rememberUpdatedState(save)
    val now by rememberUpdatedState(slots)

    fun target(h: Hold): PageSlot {
        val dx = (by.x / step).roundToInt()
        val dy = (by.y / step).roundToInt()
        return Grid.inside(if (h.sizing) h.slot.copy(w = (h.slot.w + dx).coerceIn(1, PageSlot.COLUMNS - h.slot.x), h = h.slot.h + dy) else h.slot.copy(x = h.slot.x + dx, y = h.slot.y + dy))
    }
    val goal = hold?.let(::target)
    val shown = remember(slots, goal) { goal?.let { Grid.drop(slots, it) } ?: slots }
    LaunchedEffect(goal) { if (goal != null) touch.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    // Near the edge of the screen the page follows the finger.
    LaunchedEffect(hold) {
        val h = hold ?: return@LaunchedEffect
        val edge = step * 0.6f
        while (true) withFrameNanos {
            val end = topPx + by.y + (if (h.sizing) h.slot.bottom else h.slot.y) * step
            val low = end + if (h.sizing) 0f else h.slot.h * step
            val want = if (low > screen - edge) 14f else if (end < edge * 2) -14f else 0f
            if (want != 0f) by += Offset(0f, scroll.dispatchRawDelta(want))
        }
    }
    val rows = shown.maxOf { it.bottom } + if (hold == null) 0 else 1
    Box(Modifier.fillMaxWidth().height(at.long(rows)).onGloballyPositioned { topPx = it.positionInRoot().y }) {
        slots.forEach { saved ->
            key(saved.id) {
                val s = shown.firstOrNull { it.id == saved.id } ?: saved
                val lifted = hold?.slot?.id == saved.id
                val label = remember { HomeWidgets.info(context, saved.id)?.loadLabel(context.packageManager) } ?: stringResource(R.string.widget_gone)
                val glide = if (hold == null) snap<androidx.compose.ui.unit.Dp>() else spring()
                val x by animateDpAsState(at.step * s.x, glide, label = "x")
                val y by animateDpAsState(at.step * s.y, glide, label = "y")
                fun end() { hold?.let { h -> store(Grid.drop(now, target(h))) }; hold = null; by = Offset.Zero }
                fun stop() { hold = null; by = Offset.Zero }
                val from = hold?.slot
                val drag = with(LocalDensity.current) { by.x.toDp() to by.y.toDp() }
                val moving = lifted && hold?.sizing == false
                val sizing = lifted && hold?.sizing == true
                Box(
                    Modifier.zIndex(if (lifted) 1f else 0f)
                        .offset(if (moving) at.step * from!!.x + drag.first else x, if (moving) at.step * from!!.y + drag.second else y)
                        .size(
                            if (sizing) (at.long(from!!.w) + drag.first).coerceIn(at.cell, at.long(PageSlot.COLUMNS - from.x)) else at.long(s.w),
                            if (sizing) (at.long(from!!.h) + drag.second).coerceIn(at.cell, at.long(PageSlot.MAX_ROWS)) else at.long(s.h),
                        ),
                ) {
                    OneWidget(host, saved, at)
                    val moves = changes(saved, label) { store(Grid.drop(now, it)) }
                    // Lies over the widget, so nothing in it can be pressed by accident.
                    Box(
                        Modifier.fillMaxSize().border(if (lifted) 2.dp else 1.dp, if (lifted) Red else Color.White.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                            .semantics { contentDescription = label; customActions = moves }
                            .pointerInput(saved.id, step) {
                                detectDragGestures(
                                    { touch.performHapticFeedback(HapticFeedbackType.LongPress); by = Offset.Zero; hold = now.firstOrNull { it.id == saved.id }?.let { Hold(it, false) } },
                                    { end() }, { stop() },
                                ) { change, d -> change.consume(); by += d }
                            },
                    )
                    Box(Modifier.align(Alignment.TopStart).padding(4.dp).background(Color(0xE6111111), CircleShape)) { Remove(label) { store(Grid.remove(now, saved.id)) } }
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(48.dp).pointerInput(saved.id, step) {
                            detectDragGestures(
                                { touch.performHapticFeedback(HapticFeedbackType.LongPress); by = Offset.Zero; hold = now.firstOrNull { it.id == saved.id }?.let { Hold(it, true) } },
                                { end() }, { stop() },
                            ) { change, d -> change.consume(); by += d }
                        },
                        Alignment.Center,
                    ) { Box(Modifier.size(36.dp).background(Color.White, CircleShape), Alignment.Center) { DotIcon(corner, Color(0xFF111111)) } }
                }
            }
        }
    }
}

/** The same changes without dragging, for screen readers and switches. */
@Composable
private fun changes(s: PageSlot, label: String, set: (PageSlot) -> Unit): List<CustomAccessibilityAction> = listOf(
    R.string.widget_left to s.copy(x = s.x - 1), R.string.widget_right to s.copy(x = s.x + 1),
    R.string.widget_up to s.copy(y = s.y - 1), R.string.widget_down to s.copy(y = s.bottom),
    R.string.widget_wider to s.copy(w = s.w + 1), R.string.widget_narrower to s.copy(w = s.w - 1),
    R.string.widget_higher to s.copy(h = s.h + 1), R.string.widget_lower to s.copy(h = s.h - 1),
).filter { Grid.inside(it.second) != s }.map { (text, to) -> CustomAccessibilityAction(stringResource(text, label)) { set(to); true } }

/** A cross that takes one thing off a list. */
@Composable
fun Remove(name: String, onClick: () -> Unit) {
    val says = stringResource(R.string.remove_named, name)
    IconButton(onClick, Modifier.semantics { contentDescription = says }) { DotIcon(cross, Color.White) }
}

private val cross = listOf("1...1", ".1.1.", "..1..", ".1.1.", "1...1")
private val corner = listOf("....1", "....1", "..1.1", "....1", "11111")
