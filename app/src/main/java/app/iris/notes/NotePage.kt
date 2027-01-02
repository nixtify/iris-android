package app.iris.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.ui.list.DayWords
import app.iris.ui.markdown.NoteTextView
import app.iris.ui.markdown.rememberNoteTextState
import com.anisync.android.R
import com.anisync.android.presentation.home.Editing
import kotlinx.coroutines.launch

/**
 * The page of a note: it is read as it looks, and a tap or the pencil begins to write in the same place. There is no button to save,
 * [OpenNote] does that. Back ends the writing first and then closes the page.
 *
 * @param isOpen false while the page leaves: a tap then does nothing any more.
 * @param onClose closes this page, and no other one that was opened since.
 */
@Composable
internal fun NotePage(page: Editing, isOpen: Boolean, browser: NotesBrowser, notes: OpenNotes, days: DayWords, topInset: Dp, onClose: () -> Unit) {
    val note = rememberSaveable(page.key, saver = notes.saver) { notes.of(page) }
    val text = rememberNoteTextState(note.text)
    val scope = rememberCoroutineScope()
    val changes = browser.changes
    val isWriting = note.text.isWriting
    // The note may lose the right to be changed, or get it, while it is open.
    val changeable = browser.folder?.access == Access.Full && isOpen && (note.exit == null || note.exit == Exit.Asked)

    val changed by CoreWorkspace.changes.collectAsStateWithLifecycle()
    LaunchedEffect(note, changed) { note.look() }
    LaunchedEffect(note) { note.follow() }
    LaunchedEffect(note) { if (note.isBlank && !note.text.isWriting) text.write() }
    // what was typed while the page already went
    DisposableEffect(note) { onDispose { if (note.exit == Exit.Left) note.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { note.save() }
    LaunchedEffect(note.exit) {
        if (note.exit != Exit.Left && note.exit != Exit.Deleted) return@LaunchedEffect
        onClose()
        if (note.exit == Exit.Deleted) note.stored?.let(changes::delete)
    }

    fun back() {
        if (isWriting && !note.isBlank) scope.launch { text.finish() } else if (isOpen) note.leave()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().testTag("note-page")) {
        Column(Modifier.padding(top = topInset)) {
            NoteBar(note, changes, changeable, ::back)
            NoteNotice(note)
            NoteTextView(text, Modifier.weight(1f), changeable) { NoteHeader(note, text, changeable, days) }
        }
        if (changeable && !isWriting) FloatingActionButton({ scope.launch { text.write() } }, Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("note-edit")) {
            Icon(Icons.Outlined.Edit, stringResource(R.string.note_edit))
        }
        if (isOpen) {
            SaidBar(browser, Modifier.align(Alignment.BottomCenter))
            SwapBar(note, Modifier.align(Alignment.BottomCenter))
            NotesWindows(changes)
        }
    }
    // after the one of the text: a new page with nothing on it closes at once
    BackHandler(isOpen, ::back)
    if (isOpen && note.exit == Exit.Asked) LeaveQuestion(note.elsewhere is Elsewhere.Changed, note::stay, note::leaveWithout, note::leaveWithMine)
}
