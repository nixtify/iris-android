package app.iris.notes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import com.anisync.android.presentation.components.AppAlertDialog

/** Behind "⋮": a new folder and selecting everywhere, and in a folder what can be done with it. */
@Composable
internal fun FolderMenu(open: Boolean, onClose: () -> Unit, folder: Folder, browser: NotesBrowser, onDelete: (Set<String>) -> Unit) {
    @Composable fun Item(@StringRes label: Int, enabled: Boolean = true, run: () -> Unit) = DropdownMenuItem({ Text(stringResource(label)) }, { onClose(); run() }, enabled = enabled)
    DropdownMenu(open, onClose) {
        Item(R.string.notes_new_folder) { browser.changes.askNewFolder() }
        Item(R.string.select_start, folder.folders.isNotEmpty() || folder.notes.isNotEmpty()) { browser.select() }
        folder.at.id?.let { id ->
            Item(R.string.notes_rename) { browser.changes.askName() }
            Item(R.string.notes_move) { browser.changes.askTarget(setOf(id)) }
            Item(R.string.notes_delete) { onDelete(setOf(id)) }
        }
    }
}

/** Asked before folders with notes in them are deleted: how many notes go with them. */
@Composable
internal fun DeleteQuestion(lines: List<Line>, onNo: () -> Unit, onYes: () -> Unit) {
    val notes = lines.sumOf { if (it is FolderLine) it.notes else 0 }
    val stays = lines.firstOrNull { it is FolderLine && it.stays }
    val onlyEmpties = stays != null && lines.size == 1
    AppAlertDialog(
        onDismissRequest = onNo,
        title = { Text(lines.singleOrNull()?.let { stringResource(if (onlyEmpties) R.string.notes_empty_one else R.string.notes_delete_one, it.name) } ?: pluralStringResource(R.plurals.notes_delete_many, lines.size, lines.size)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { 
            Text(pluralStringResource(if (onlyEmpties) R.plurals.notes_empty_holds else if (lines.size == 1) R.plurals.notes_delete_holds else R.plurals.notes_delete_hold, notes, notes))
            if (stays != null) Text(stringResource(R.string.notes_delete_stays, stays.name))
        } },
        confirmButton = { TextButton(onYes) { Text(stringResource(R.string.notes_delete)) } },
        dismissButton = { TextButton(onNo) { Text(stringResource(R.string.cancel)) } },
    )
}
