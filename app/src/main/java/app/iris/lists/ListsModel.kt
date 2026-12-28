package app.iris.lists

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.core.CoreWorkspace.Access
import app.iris.notes.Answer
import app.iris.notes.Refusal
import app.iris.notes.Undone
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the page of the lists shows and what can be done to it. Read once, and again whenever the workspace changes. */
@Stable
internal class ListsModel(
    private val book: ListBook, private val scope: CoroutineScope, private val snackbar: SnackbarHostState, private val words: Words,
    private val background: CoroutineContext = Dispatchers.IO,
) {
    class Words(val deleted: String, val listDeleted: String, val undo: String, val tooLate: String, val gone: String, val storageError: String)

    var lists by mutableStateOf<List<ItemList>>(emptyList())
        private set
    var access by mutableStateOf(Access.Full)
        private set
    var loaded by mutableStateOf(false)
        private set
    /** Raised when a delete failed or was taken back, so a row that already slid away is composed afresh and comes back. */
    var generation by mutableIntStateOf(0)
        private set

    val open: Int get() = lists.sumOf { it.open }
    /** The names, the fullest list first. */
    val names: List<String> get() = lists.sortedByDescending { it.items.size }.map { it.name }

    /** One change after the other, in the order they were asked for. */
    private val queue = Mutex()
    private var isSaving = false

    suspend fun reload() {
        val read = withContext(background) { tried(book::all) }
        // on the main thread, on which the page measures its rows (as in LibraryModel)
        withContext(Dispatchers.Main.immediate) {
            if (read != null) { lists = read.lists; access = read.access }
            loaded = true
        }
    }

    fun check(item: ListItem) { scope.launch { stored { book.check(item.id, !item.done) }?.let { reload(); if (it is Answer.Refused) snackbar.showSnackbar(words.gone) } } }

    /** Stores what was written into [before], or new items when that is null. [refused] says why it was not; when the store could not do it, the bar does. */
    fun save(before: OpenedItem?, titles: List<String>, list: String, refused: (Refusal) -> Unit, done: () -> Unit) {
        // a double tap means one
        if (isSaving) return
        isSaving = true
        scope.launch {
            val answer = try { stored { if (before == null) book.add(list, titles) else book.save(before, titles.single(), list) } } finally { isSaving = false }
            when (answer) {
                is Answer.Done -> { done(); reload() }
                is Answer.Refused -> refused(answer.why)
                // only a note is compared before it is written
                is Answer.Changed -> snackbar.showSnackbar(words.storageError)
                null -> Unit
            }
        }
    }

    fun delete(item: String) = remove(words.deleted) { book.delete(listOf(item)) }
    fun clearDone(list: ItemList) = remove(words.deleted) { book.delete(list.doneOnTop.map { it.id }) }
    fun delete(list: ItemList) = remove(words.listDeleted) { book.deleteList(list.id) }

    /** The bar at the bottom takes it back. */
    private fun remove(said: String, what: () -> Answer) {
        scope.launch {
            val answer = stored(what) ?: return@launch
            reload()
            if (answer is Answer.Refused) { generation++; snackbar.showSnackbar(words.gone) }
            val step = (answer as? Answer.Done)?.step ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(said, words.undo, duration = SnackbarDuration.Short) != SnackbarResult.ActionPerformed) return@launch
            val undone = stored { book.undo(step) } ?: return@launch
            reload()
            // when the page had not read the delete yet, nothing on it changed, and only the row knows that it slid away
            generation++
            if (undone == Undone.Late) snackbar.showSnackbar(words.tooLate)
        }
    }

    /** Null when the store cannot do it, which the bar at the bottom says. */
    private suspend fun <T : Any> stored(work: () -> T): T? {
        queue.withLock { withContext(background) { tried(work) } }?.let { return it }
        generation++
        reload()
        snackbar.showSnackbar(words.storageError)
        return null
    }

    private fun <T> tried(work: () -> T): T? = try { work() } catch (_: RuntimeException) { null }
}
