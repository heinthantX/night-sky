package app.nightsky.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nightsky.AppItem
import app.nightsky.R
import app.nightsky.ui.Card
import app.nightsky.ui.LineButton
import app.nightsky.ui.MainButton
import app.nightsky.ui.Note

/** How to make the swipe up come to Night Sky when [old], the phone's own launcher, still goes to itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SwipeTip(old: AppItem, done: (() -> Unit)? = null) {
    val context = LocalContext.current
    Card {
        Text(stringResource(if (done != null) R.string.swipe_last_step else R.string.swipe_title), style = MaterialTheme.typography.titleMedium)
        Note(stringResource(R.string.swipe_note, old.label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton(stringResource(R.string.swipe_open)) { FullTheme.info(context, old.pkg) }
            if (done != null) LineButton(stringResource(R.string.swipe_done), onClick = done)
        }
    }
}
