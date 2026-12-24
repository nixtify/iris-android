package app.iris.notes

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

/** The page for a note: [note] null for a new one. Without a title of its own the note is named by its first line, and the field for it stays empty. */
@Composable
internal fun NoteEditor(note: Note?, tab: NotesTab, topInset: Dp, onBack: () -> Unit, onFooter: (heightPx: Int) -> Unit) {
    // What was written outlives a turn of the phone, like the page itself.
    var title by rememberSaveable(note) { mutableStateOf(note?.takeUnless { it.untitled }?.title.orEmpty()) }
    var text by rememberSaveable(note, stateSaver = written.saver) { mutableStateOf(note?.text.orEmpty()) }
    var error by remember(note) { mutableStateOf<Int?>(null) }
    // The note may lose the right to be changed, or get it, while it is open.
    val writable = tab.access == Access.Full
    EditorFrame(
        EntryKind.NOTE, stringResource(if (note != null) R.string.local_edit else R.string.local_new_note), topInset, onBack,
        onDelete = note?.takeIf { writable }?.let { { onBack(); tab.delete(it) } },
        onSave = {
            if (title.isBlank() && text.isBlank()) error = R.string.local_required
            else tab.save(note, title, text, refused = { error = it }, done = onBack)
        }.takeIf { writable },
        error = error?.let { stringResource(it) }, onFooter,
    ) {
        SoftField(title, { title = it; error = null }, stringResource(R.string.note_title), singleLine = true, Modifier.testTag("note-title"))
        SoftField(
            text, { text = it; error = null }, stringResource(R.string.local_title_note), singleLine = false, Modifier.testTag("entry-title"),
            minLines = 4, maxLines = 12, textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
}
