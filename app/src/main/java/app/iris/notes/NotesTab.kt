@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.notes

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.iris.core.CoreWorkspace.Access
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionSwipeAction
import com.anisync.android.presentation.components.orion.OrionSwipeRow
import com.anisync.android.presentation.components.orion.orionReveal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The notes as the tab shows them, and what can be done to them there. Read once and again whenever the store says that it changed. */
@Stable
internal class NotesTab(private val book: NoteBook, private val scope: CoroutineScope, private val snackbar: SnackbarHostState, private val text: (id: Int, args: Array<Any>) -> String) {
    var notes by mutableStateOf<List<Note>>(emptyList())
        private set
    /** Null until they were read for the first time. */
    var access by mutableStateOf<Access?>(null)
        private set
    /** Null while nobody knows: a store that does not open is not an empty one. */
    val count get() = notes.size.takeIf { access == Access.Full || access == Access.ReadOnly }
    /** Raised when a note is there again although its row slid away, so that the row is composed afresh. */
    var generation by mutableIntStateOf(0)
        private set

    suspend fun reload() {
        val shown = try { withContext(Dispatchers.IO) { book.all() } } catch (_: NotesFailed) { null }
        // measured on the main thread, so changed there; see LibraryModel.reload
        withContext(Dispatchers.Main.immediate) {
            if (shown != null) notes = shown.notes
            access = shown?.access ?: Access.Closed
        }
    }

    /** [done] when it is stored, [refused] with the reason when it cannot be. */
    fun save(before: Note?, title: String, body: String, refused: (Int) -> Unit, done: () -> Unit) {
        scope.launch {
            when (val answer = change { book.save(before, title, body) } ?: return@launch) {
                is Answer.Done -> done()
                is Answer.Refused -> refused(when (answer.why) {
                    Refusal.TitleTooLong -> R.string.note_title_too_long
                    Refusal.TitleUnusable -> R.string.note_title_unusable
                    Refusal.Gone -> R.string.local_storage_error
                })
            }
        }
    }

    /** The bar at the bottom takes it back, and that too. */
    fun delete(note: Note) {
        scope.launch {
            val answer = change { book.delete(note.id) }
            // it stays, or is gone already; either way the list says so
            var step: String = (answer as? Answer.Done)?.step ?: run { generation++; return@launch }
            var said = say(R.string.local_deleted); var isBack = false
            while (offer(said, if (isBack) R.string.note_redo else R.string.local_undo)) {
                val undone = change { book.undo(step) } ?: return@launch
                generation++
                if (undone !is Undone.Back) { snackbar.showSnackbar(say(R.string.note_undo_late)); return@launch }
                step = undone.step; isBack = !isBack
                said = when {
                    undone.lost.isNotEmpty() -> say(R.string.note_undone_without, undone.lost.joinToString { "„$it“" })
                    isBack -> say(R.string.note_undone)
                    else -> say(R.string.local_deleted)
                }
            }
        }
    }

    private suspend fun offer(said: String, action: Int): Boolean {
        snackbar.currentSnackbarData?.dismiss()
        return snackbar.showSnackbar(said, say(action), duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
    }

    /** Null when the store could not do it, which is then said. */
    private suspend fun <T : Any> change(what: () -> T): T? = try { withContext(Dispatchers.IO) { what() } } catch (_: NotesFailed) {
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(say(R.string.local_storage_error)) }
        null
    }

    private fun say(id: Int, vararg args: Any) = text(id, arrayOf(*args))
}

/** The rows of the tab, below a word about why the notes cannot be changed, if they cannot. */
internal fun LazyListScope.noteRows(tab: NotesTab, entrance: Boolean, onOpen: (Note) -> Unit) {
    val why = when (tab.access) {
        null, Access.Full -> null
        Access.ReadOnly -> R.string.notes_read_only to R.string.notes_read_only_why
        Access.Closed -> R.string.notes_closed to R.string.notes_closed_why
        Access.Newer -> R.string.notes_closed to R.string.notes_newer_why
    }
    if (why != null) item(key = "access") { AccessNotice(why.first, why.second, Modifier.animateItem().padding(bottom = 8.dp)) }
    itemsIndexed(tab.notes, key = { _, note -> "${note.id}:${tab.generation}" }) { index, note ->
        NoteRow(note, ListItemDefaults.segmentedShapes(index, tab.notes.size), { tab.delete(note) }.takeIf { tab.access == Access.Full }, { onOpen(note) }, Modifier.animateItem().orionReveal(index, entrance))
    }
}

/** A tap opens the note, a swipe to the left deletes it when [onDelete] is there. */
@Composable
private fun NoteRow(note: Note, shapes: ListItemShapes, onDelete: (() -> Unit)?, onOpen: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val delete = onDelete?.let { OrionSwipeAction(Icons.Outlined.DeleteOutline, stringResource(R.string.local_delete), colors.errorContainer, colors.onErrorContainer, removes = true, run = it) }
    OrionSwipeRow(shapes.shape, modifier, left = delete) {
        SegmentedListItem(
            onClick = onOpen, shapes = shapes, modifier = Modifier.testTag("entry-${note.id}"),
            colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainer), verticalAlignment = Alignment.CenterVertically,
            supportingContent = note.rest.takeIf { it.isNotEmpty() }?.let { rest -> { Text(rest, maxLines = 4, overflow = TextOverflow.Ellipsis) } },
        ) { Text(note.heading, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun AccessNotice(title: Int, text: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.testTag("notes-access"), ListItemDefaults.segmentedShapes(0, 1).shape, colors.errorContainer) {
        ListItem(
            headlineContent = { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(stringResource(text)) }, leadingContent = { Icon(Icons.Outlined.EditOff, null) },
            colors = ListItemDefaults.colors(containerColor = colors.errorContainer, headlineColor = colors.onErrorContainer, supportingColor = colors.onErrorContainer, leadingIconColor = colors.onErrorContainer),
        )
    }
}
