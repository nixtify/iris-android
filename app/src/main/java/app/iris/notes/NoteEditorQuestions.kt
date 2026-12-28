package app.iris.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog

/** Asked on the way out of a page with something on it that is not stored. [onSave] null: it cannot be stored now. */
@Composable
internal fun LeaveQuestion(onStay: () -> Unit, onDrop: () -> Unit, onSave: (() -> Unit)?) = AppAlertDialog(
    onDismissRequest = onStay,
    title = { Text(stringResource(R.string.note_leave)) },
    text = { Text(stringResource(R.string.note_leave_why)) },
    confirmButton = {
        if (onSave != null) TextButton(onSave, Modifier.testTag("leave-save")) { Text(stringResource(R.string.local_save)) }
        else TextButton(onStay) { Text(stringResource(R.string.cancel)) }
    },
    dismissButton = { TextButton(onDrop, Modifier.testTag("leave-drop")) { Text(stringResource(R.string.note_drop)) } },
)

/** Asked instead of storing over a note that is [now] another one than when its page was opened. */
@Composable
internal fun ChangedQuestion(now: Note, onStay: () -> Unit, onSave: (Clash) -> Unit) = AppAlertDialog(
    onDismissRequest = onStay,
    title = { Text(stringResource(R.string.note_changed)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.note_changed_why))
            Text(now.heading, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (now.rest.isNotEmpty()) Text(if (now.rest.length > SHOWN) now.rest.take(SHOWN) + "…" else now.rest, style = MaterialTheme.typography.bodySmall)
        }
    },
    confirmButton = { TextButton({ onSave(Clash.KeepBoth) }, Modifier.testTag("changed-both")) { Text(stringResource(R.string.note_keep_both)) } },
    dismissButton = { TextButton({ onSave(Clash.Replace) }, Modifier.testTag("changed-replace")) { Text(stringResource(R.string.note_replace)) } },
)

/** Characters of a text that are shown: enough to see what changed, not enough to hold up the question. */
private const val SHOWN = 2000
