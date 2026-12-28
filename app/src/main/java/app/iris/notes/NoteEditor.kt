package app.iris.notes

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.anisync.android.presentation.home.Editing
import kotlinx.coroutines.delay

private val written = LongText("note-written")

/**
 * The page for a note, a new one when [page] has none. Without a title of its own the note is named by its first line, and the field for it stays empty.
 *
 * @param isOpen false while the page leaves: a tap then does nothing any more.
 * @param onClose closes this page, and no other one that was opened since.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteEditor(page: Editing, isOpen: Boolean, browser: NotesBrowser, saves: NoteSaves, topInset: Dp, onClose: () -> Unit, onFooter: (heightPx: Int) -> Unit) {
    val note = page.note
    val changes = browser.changes
    val firstTitle = note?.takeUnless { it.untitled }?.title.orEmpty()
    // What was written outlives a turn of the phone, like the page itself.
    var title by rememberSaveable(note) { mutableStateOf(firstTitle) }
    var text by rememberSaveable(note, stateSaver = written.saver) { mutableStateOf(note?.text.orEmpty()) }
    var pinned by rememberSaveable(note) { mutableStateOf(note?.pinned == true) }
    LaunchedEffect(changes.pinned) { changes.pinned?.let { (id, now) -> if (id == note?.id) { pinned = now; changes.pinIsShown() } } }
    var isEmpty by remember(note) { mutableStateOf(false) }
    var isLeaving by rememberSaveable { mutableStateOf(false) }
    // The note may lose the right to be changed, or get it, while it is open.
    val writable = browser.folder?.access == Access.Full
    val saving = saves.of(page.key)
    // What is on the page is stored as it stood when "Save" was tapped, and until the answer is there the page stays: it could be a no.
    val isLocked = !isOpen || saves.isOver(page.key)
    val isSlow by produceState(false, saving) { value = false; if (saving == Saving.Running) { delay(SLOW); value = true } }
    LaunchedEffect(saving) { if (saving == Saving.Done) onClose() }

    fun changed() { isEmpty = false; saves.forget(page.key) }
    fun save(clash: Clash = Clash.Ask) {
        if (isLocked) return
        if (title.isBlank() && text.isBlank()) { isEmpty = true; return }
        val (named, body) = title to text
        saves.start(page.key) { browser.store(note, page.folder, named, body, clash) }
    }
    fun back() {
        if (isLocked) return
        val isWritten = if (note == null) title.isNotBlank() || text.isNotBlank() else title != firstTitle || text != note.text
        if (isWritten) isLeaving = true else onClose()
    }
    BackHandler(isOpen, ::back)

    EditorFrame(
        EntryKind.NOTE, stringResource(if (note != null) R.string.local_edit else R.string.local_new_note), topInset, ::back,
        onDelete = note?.takeIf { writable }?.let { { if (!isLocked) { onClose(); changes.delete(it) } } },
        onSave = { save() }.takeIf { writable },
        error = when {
            isEmpty -> stringResource(R.string.local_required)
            saving is Saving.Refused -> saving.why.sentence()
            saving == Saving.Failed -> stringResource(R.string.local_storage_error)
            else -> null
        },
        onFooter, isSaving = isSlow,
        actions = {
            // counts at once, whatever becomes of what is being written
            if (note != null && writable) FilledTonalIconToggleButton(pinned, { if (!isLocked) changes.pin(note.id, it) }, IconButtonDefaults.toggleableShapes(), Modifier.testTag("note-pin")) {
                Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, stringResource(R.string.notes_pin))
            }
        },
    ) {
        SoftField(title, { if (!isLocked) { title = it; changed() } }, stringResource(R.string.note_title), singleLine = true, Modifier.testTag("note-title"))
        SoftField(
            text, { if (!isLocked) { text = it; changed() } }, stringResource(R.string.local_title_note), singleLine = false, Modifier.testTag("entry-title"),
            minLines = 4, maxLines = 12, textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
    if (isOpen && isLeaving) LeaveQuestion(onStay = { isLeaving = false }, onDrop = { isLeaving = false; onClose() }, onSave = { isLeaving = false; save() }.takeIf { writable })
    if (isOpen && saving is Saving.Changed) ChangedQuestion(saving.now, onStay = { saves.forget(page.key) }) { save(it) }
}

/** In milliseconds: only what takes longer than this is worth a sign that it runs. */
private const val SLOW = 300L
