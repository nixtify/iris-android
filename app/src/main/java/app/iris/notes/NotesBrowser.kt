package app.iris.notes

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.iris.ui.list.Found
import app.iris.ui.list.Sorting
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Which folder is open, what is searched and what is selected. [shelf] is only asked in [background]. What is shown stays until the next
 * answer is there, and an answer to something that was left in the meantime is dropped.
 */
@Stable
internal class NotesBrowser(private val shelf: NoteShelf, private val scope: CoroutineScope, private val background: CoroutineContext = Dispatchers.IO) {
    /** Null only until the first answer. */
    var folder by mutableStateOf<Folder?>(null)
        private set
    /** An answer has been taking so long that the page says so. */
    var isSlow by mutableStateOf(false)
        private set
    /** The ids of what is selected; null while nothing is being selected. */
    var selected by mutableStateOf<Set<String>?>(null)
        private set

    var isSearching by mutableStateOf(false)
        private set
    val query = TextFieldState()
    var found by mutableStateOf<Found<NoteHit>?>(null)
        private set

    /** Grows with each change that could not be stored: the page says so once and shows again what is really there. */
    var failures by mutableIntStateOf(0)
        private set

    /** What is done to the folders and notes, and the windows for it. */
    val changes = NotesChanges(shelf, this, scope, background)

    private var opening: Job? = null
    /** Where the lists of the open folder and of those above it stand. */
    private val lists = mutableMapOf<String?, LazyListState>()
    fun list(folder: String?) = lists.getOrPut(folder) { LazyListState() }

    /** Stays where it is when the folder [id] is not there; the first time the top level opens then. */
    fun open(id: String?) = show { shelf.folder(id) ?: if (folder == null) shelf.folder(null) else null }

    /** One level up. False at the top. */
    fun up(): Boolean {
        val above = folder?.above?.lastOrNull() ?: return false
        open(above.id)
        return true
    }

    /** Reads the open folder again, for example after a change somewhere else. Where it is gone, the nearest one above it opens. */
    fun reload() {
        val now = folder ?: return open(null)
        show { (listOf(now.at) + now.above.reversed()).firstNotNullOfOrNull { shelf.folder(it.id) } ?: shelf.folder(null) }
    }

    fun sort(sorting: Sorting<NoteSort>) = change { sort(it, sorting) }

    /** The person moved [line] to stand between [before] and [after], as the page shows them. */
    fun place(line: Line, before: String?, after: String?) {
        // An order that runs the other way around is shown from its end.
        val behind = if (folder?.sorting?.desc == true) after else before
        change { place(line, it, behind) }
    }

    internal fun failed() { failures++ }

    private fun change(what: NoteShelf.(String?) -> Unit) {
        val now = folder ?: return
        show { shelf.what(now.at.id); shelf.folder(now.at.id) }
    }

    private fun show(answer: () -> Folder?) {
        opening?.cancel()
        opening = scope.launch {
            val patience = launch { delay(SLOW); isSlow = true }
            try {
                val next = withContext(background) { answer() } ?: return@launch
                if (next.at.id != folder?.at?.id) selected = null
                selected = selected?.filter { next.line(it) != null }?.toSet()
                // A list follows its first line. At its beginning it stays there, or what comes back above that line would be out of sight.
                if (next.at.id == folder?.at?.id) lists[next.at.id]?.let { if (!it.canScrollBackward) it.requestScrollToItem(0) }
                folder = next
                val way = next.above.map { it.id } + next.at.id
                lists.keys.retainAll { it in way }
            } catch (failed: CancellationException) {
                throw failed
            } catch (_: Exception) {
                failures++
            } finally {
                patience.cancel()
                isSlow = false
            }
        }
    }

    fun select(id: String? = null) { selected = selected.orEmpty() + listOfNotNull(id) }
    fun toggle(id: String) { selected = selected.orEmpty().let { if (id in it) it - id else it + id } }
    fun endSelection() { selected = null }

    fun startSearch() { selected = null; isSearching = true }
    fun endSearch() { isSearching = false; query.clearText(); found = null }

    /** Answers what is typed, as long as it is collected. */
    suspend fun search() = snapshotFlow { query.text.toString() }.collectLatest { asked ->
        // the hits of before stay until there are new ones, except when nothing is asked any more
        found = if (asked.isBlank()) null else withContext(background) { shelf.search(asked) }
    }

    private companion object { const val SLOW = 200L }
}
