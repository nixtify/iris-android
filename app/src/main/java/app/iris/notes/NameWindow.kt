package app.iris.notes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iris.ui.list.FinishButton
import app.iris.ui.list.NameField
import app.iris.ui.list.SheetTitle
import com.anisync.android.R

/** One field for the name of a folder. */
@Composable
internal fun NameWindow(changes: NotesChanges, window: NotesWindow.Name) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(window) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("notes-window"), Arrangement.spacedBy(4.dp)) {
        SheetTitle(stringResource(if (window.folder == null) R.string.notes_new_folder else R.string.notes_rename))
        NameField(window.field, stringResource(R.string.notes_folder_name), changes.trouble(), changes::corrected, Modifier.focusRequester(focus)) { changes.name(window) }
        FinishButton(stringResource(if (window.folder == null) R.string.notes_create else R.string.notes_rename), window.field.text.isNotBlank() && !changes.isBusy) { changes.name(window) }
    }
}

/** Why the change of the open window did not work, as a sentence. */
@Composable
internal fun NotesChanges.trouble(): String? {
    if (isUnsaved) return stringResource(R.string.undo_failed)
    return refusal?.sentence(R.string.notes_taken_there.takeIf { window is NotesWindow.Move } ?: R.string.notes_taken_here)
}

/** [taken] says that there is another folder with this name. */
@Composable
internal fun Refusal.sentence(@StringRes taken: Int = R.string.notes_taken_here): String = when (this) {
    is Refusal.NameTaken -> stringResource(taken, name)
    is Refusal.NameTooLong -> stringResource(R.string.notes_too_long, max)
    is Refusal.NameUnusable -> stringResource(R.string.notes_unusable)
    Refusal.TitleTooLong -> stringResource(R.string.note_title_too_long)
    Refusal.TitleUnusable -> stringResource(R.string.note_title_unusable)
    Refusal.InItself -> stringResource(R.string.notes_in_itself)
    Refusal.Gone -> stringResource(R.string.notes_gone)
}
