package app.iris.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import app.iris.core.CoreWorkspace.Access
import app.iris.local.EntryKind
import app.iris.ui.library.EditorFrame
import app.iris.ui.library.LongText
import app.iris.ui.library.SoftField
import com.anisync.android.R

private val written = LongText("note-written")

/** Why the note was not stored. */
private sealed interface Trouble {
    data object Empty : Trouble
    /** The store could not do it. */
    data object Failed : Trouble
    data class Refused(val why: Refusal) : Trouble
}

/** The page for [note], or for a new one in [folder] when that is null. Without a title of its own the note is named by its first line, and the field for it stays empty. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteEditor(note: Note?, folder: String?, browser: NotesBrowser, topInset: Dp, onBack: () -> Unit, onFooter: (heightPx: Int) -> Unit) {
    val changes = browser.changes
    // What was written outlives a turn of the phone, like the page itself.
    var title by rememberSaveable(note) { mutableStateOf(note?.takeUnless { it.untitled }?.title.orEmpty()) }
    var text by rememberSaveable(note, stateSaver = written.saver) { mutableStateOf(note?.text.orEmpty()) }
    var pinned by rememberSaveable(note) { mutableStateOf(note?.pinned == true) }
    var trouble by remember(note) { mutableStateOf<Trouble?>(null) }
    // The note may lose the right to be changed, or get it, while it is open.
    val writable = browser.folder?.access == Access.Full
    EditorFrame(
        EntryKind.NOTE, stringResource(if (note != null) R.string.local_edit else R.string.local_new_note), topInset, onBack,
        onDelete = note?.takeIf { writable }?.let { { onBack(); changes.delete(it) } },
        onSave = {
            if (title.isBlank() && text.isBlank()) trouble = Trouble.Empty
            else changes.save(note, folder, title, text, refused = { why -> trouble = why?.let(Trouble::Refused) ?: Trouble.Failed }, done = onBack)
            Unit
        }.takeIf { writable },
        error = when (val why = trouble) {
            null -> null
            Trouble.Empty -> stringResource(R.string.local_required)
            Trouble.Failed -> stringResource(R.string.local_storage_error)
            is Trouble.Refused -> why.why.sentence()
        },
        onFooter,
        actions = {
            // counts at once, whatever becomes of what is being written
            if (note != null && writable) FilledTonalIconToggleButton(pinned, { changes.pin(note.id, it) { pinned = it } }, IconButtonDefaults.toggleableShapes(), Modifier.testTag("note-pin")) {
                Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, stringResource(R.string.notes_pin))
            }
        },
    ) {
        SoftField(title, { title = it; trouble = null }, stringResource(R.string.note_title), singleLine = true, Modifier.testTag("note-title"))
        SoftField(
            text, { text = it; trouble = null }, stringResource(R.string.local_title_note), singleLine = false, Modifier.testTag("entry-title"),
            minLines = 4, maxLines = 12, textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
}
