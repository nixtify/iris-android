package app.iris.notes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.iris.ui.list.SheetTitle
import com.anisync.android.R
import kotlinx.coroutines.flow.drop

/** One field for the name of a folder. */
@Composable
internal fun NameWindow(changes: NotesChanges, window: NotesWindow.Name) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(window) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("notes-window"), Arrangement.spacedBy(4.dp)) {
        SheetTitle(stringResource(if (window.folder == null) R.string.notes_new_folder else R.string.notes_rename))
        NameField(window.field, stringResource(R.string.notes_folder_name), changes, Modifier.focusRequester(focus)) { changes.name(window) }
        Finish(changes, stringResource(if (window.folder == null) R.string.notes_create else R.string.notes_rename), window.field.text.isNotBlank()) { changes.name(window) }
    }
}

/** A field for a name in one line, with the reason below it when the name was refused; that goes as soon as the name is another one. */
@Composable
internal fun NameField(field: TextFieldState, label: String, changes: NotesChanges, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null, onEnter: () -> Unit) {
    val trouble = changes.trouble()
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.drop(1).collect { changes.corrected(it) } }
    OutlinedTextField(
        field, modifier.fillMaxWidth().testTag("name-field"), label = { Text(label) }, isError = trouble != null, trailingIcon = end,
        supportingText = trouble?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onKeyboardAction = { onEnter() }, lineLimits = TextFieldLineLimits.SingleLine,
    )
}

/** The button that stores what was entered. */
@Composable
internal fun Finish(changes: NotesChanges, label: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp).testTag("finish"), enabled = enabled && !changes.isBusy) { Text(label) }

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
