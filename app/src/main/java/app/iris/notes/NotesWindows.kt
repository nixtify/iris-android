package app.iris.notes

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.AppModalBottomSheet

/** The window of [changes] that is open, at the bottom of the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotesWindows(changes: NotesChanges) {
    val window = changes.window ?: return
    // whole at once: the button at its end must not lie below the edge
    AppModalBottomSheet(changes::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        when (window) {
            is NotesWindow.Name -> NameWindow(changes, window)
            is NotesWindow.Move -> MoveWindow(changes, window)
            is NotesWindow.Tags -> TagWindow(changes, window)
        }
    }
}

/** Says what was done, with "Undo", and what did not work. The next thing takes the place of the one before. */
@Composable
internal fun SaidBar(browser: NotesBrowser, modifier: Modifier = Modifier) {
    val changes = browser.changes
    val resources = LocalResources.current
    val bar = remember { SnackbarHostState() }
    LaunchedEffect(changes.said) {
        when (val said = changes.said) {
            null -> Unit
            is Said.Done, is Said.Undone -> {
                val sentence = when (said) {
                    is Said.Done -> resources.sentence(said)
                    is Said.Undone -> if (said.lost.isEmpty()) resources.getString(R.string.note_undone) else resources.getString(R.string.note_undone_without, said.lost.joinToString { "„$it“" })
                }
                val result = bar.showSnackbar(sentence, resources.getString(if (said is Said.Undone) R.string.note_redo else R.string.local_undo), duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) changes.undo(said) else changes.heard(said)
            }
            Said.TooLate, Said.Gone -> { bar.showSnackbar(resources.getString(if (said == Said.Gone) R.string.notes_gone else R.string.notes_undo_late), duration = SnackbarDuration.Long); changes.heard(said) }
        }
    }
    // counted by the browser, which outlives the page: what was said before a rotation is not said again
    var heard by rememberSaveable { mutableIntStateOf(browser.failures) }
    LaunchedEffect(browser.failures) {
        if (browser.failures == heard) return@LaunchedEffect
        heard = browser.failures
        bar.showSnackbar(resources.getString(R.string.undo_failed), duration = SnackbarDuration.Long)
    }
    // above the button for a new note
    SnackbarHost(bar, modifier.navigationBarsPadding().padding(bottom = 80.dp))
}

private fun android.content.res.Resources.sentence(said: Said.Done): String {
    val what = when {
        said.folders == 0 -> getQuantityString(R.plurals.notes_count, said.notes, said.notes)
        said.notes == 0 -> getQuantityString(R.plurals.notes_folders, said.folders, said.folders)
        else -> (said.folders + said.notes).let { getQuantityString(R.plurals.notes_entries, it, it) }
    }
    return when (said.deed) {
        Deed.Create -> getString(R.string.notes_did_create, said.name)
        Deed.Rename -> getString(R.string.notes_did_rename, said.name)
        Deed.Move -> getString(R.string.notes_did_move, what, said.name.ifEmpty { getString(R.string.local_notes) })
        Deed.Tag -> getString(R.string.notes_did_tag, what)
        Deed.Delete -> getString(R.string.notes_did_delete, what)
    }
}
