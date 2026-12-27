package app.nightsky.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.nightsky.AppFilter
import app.nightsky.AppItem
import app.nightsky.R

/** Search and filter chips, shared by the Apps page and the first-run review. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSearch(query: String, onQuery: (String) -> Unit, filter: AppFilter, onFilter: (AppFilter) -> Unit) {
    SearchBox(query, onChange = onQuery)
    FlowRow(
        Modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppFilter.entries.forEach {
            val name = when (it) {
                AppFilter.ALL -> R.string.filter_all
                AppFilter.ASLEEP -> R.string.asleep
                AppFilter.AWAKE -> R.string.awake
                AppFilter.NEW -> R.string.filter_new
            }
            Chip(stringResource(name), it == filter) { onFilter(it) }
        }
    }
}

/**
 * One app. A locked app is always awake and can be neither switched nor selected.
 * [selected] is null outside multi-select; [onHold] starts it with this app.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    app: AppItem,
    locked: Boolean,
    awake: Boolean,
    isNew: Boolean,
    onAwake: (Boolean) -> Unit,
    selected: Boolean? = null,
    onSelect: (Boolean) -> Unit = {},
    onHold: (() -> Unit)? = null,
) {
    val isAwake = locked || awake
    val state = stringResource(
        when {
            locked -> R.string.always_awake
            isAwake -> R.string.awake
            else -> R.string.asleep
        },
    )
    val press = if (selected != null) {
        Modifier.toggleable(selected, enabled = !locked, role = Role.Checkbox, onValueChange = onSelect)
    } else {
        Modifier
            .combinedClickable(
                enabled = !locked, role = Role.Switch,
                onLongClickLabel = onHold?.let { stringResource(R.string.select) }, onLongClick = onHold,
            ) { onAwake(!isAwake) }
            .semantics { toggleableState = ToggleableState(isAwake) }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).then(press), verticalAlignment = Alignment.CenterVertically) {
        Character(app, asleep = !isAwake)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(app.label)
            Note(if (isNew) stringResource(R.string.new_app, state) else state)
        }
        if (selected != null) Checkbox(selected, onCheckedChange = null, enabled = !locked)
        else Switch(isAwake, onCheckedChange = null, enabled = !locked)
    }
}
