package app.iris.tasks

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.ui.list.Sorting
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Which list is open and what of it is folded and selected. [shelf] and [kept] are only asked in [background]. What is shown stays until
 * the next answer is there, and an answer to something that was left in the meantime is dropped.
 */
@Stable
internal class TasksBrowser(private val shelf: TaskShelf, private val kept: TaskKept, private val scope: CoroutineScope, private val background: CoroutineContext = Dispatchers.IO) {
    /** Null only until the first answer. */
    var overview by mutableStateOf<Overview?>(null)
        private set
    /** The list that is open; null at the overview. */
    var open by mutableStateOf<OpenList?>(null)
        private set
    var folds by mutableStateOf(TaskFolds())
        private set
    /** An answer has been taking so long that the page says so. */
    var isSlow by mutableStateOf(false)
        private set
    /** The ids of what is selected in the open list; null while nothing is being selected. */
    var selected by mutableStateOf<Set<String>?>(null)
        private set
    /** Where the next new item of the open list goes: the id of a section, or null for above all of them. */
    var target by mutableStateOf<String?>(null)
        private set
    /** Grows with each change that could not be stored: the page says so once and shows again what is really there. */
    var failures by mutableIntStateOf(0)
        private set
    /** Grows whenever a row may have slid away whose item is still, or again, in the list: it is composed afresh then. */
    var generation by mutableIntStateOf(0)
        private set
    /** A new item that is to be brought into sight. */
    var arrived by mutableStateOf<String?>(null)
        private set

    val changes = TaskChanges(shelf, this, scope, background)
    val search = TaskSearch(shelf, background, { changes.isTicking }, ::failed)
    /** What is being written into the field for new items. Each list keeps its own. */
    val adding: TextFieldState get() = drafts.getOrPut(open?.list?.id) { TextFieldState() }
    private val drafts = mutableMapOf<String?, TextFieldState>()
    var isSorting by mutableStateOf(false)
    var isMenuOpen by mutableStateOf(false)
    /** What is only deleted after a yes. */
    var asked by mutableStateOf<TaskQuestion?>(null)

    private var opening: Job? = null
    private var holding: Job? = null
    /** What was tapped and is not shown yet: reading anew must not lose the tap. */
    private var tapped: Tap? = null
    private class Tap(val id: String?)
    /** Counts what the person ticked: an answer from before that is out of date. */
    private var ticks = 0
    /** What the page shows of the lists that were open: folds other than of the sections last as long as this. */
    private val known = mutableMapOf<String, TaskFolds>()
    private val lists = mutableMapOf<String?, LazyListState>()
    fun list(id: String?) = lists.getOrPut(id) { LazyListState() }

    /** [id] null: the overview, which also opens when there is no such list. */
    fun open(id: String?) { tapped = Tap(id); show(id) }

    /** Back to the overview. False when that is what is open. */
    fun up(): Boolean = (open != null).also { if (it) open(null) }

    /** Reads again what is open, for example after a change somewhere else. */
    fun reload() {
        search.changed()
        val tap = tapped
        show(if (tap != null) tap.id else open?.list?.id)
    }

    private fun show(id: String?) {
        opening?.cancel()
        val from = ticks
        opening = scope.launch {
            val patience = launch { delay(SLOW); isSlow = true }
            try {
                val (all, next, folded, last) = withContext(background) {
                    val next = id?.let(shelf::list)
                    Answered(shelf.lists(), next, if (next == null) emptySet() else kept.folded(next.list.id), next?.let { kept.target(it.list.id) })
                }
                // what the page shows is ahead of this answer; the next one comes when the ticks are stored
                if (next != null && next.list.id == open?.list?.id && (from != ticks || changes.isTicking)) return@launch
                take(all, next, folded, last)
            } catch (failed: CancellationException) {
                throw failed
            } catch (_: Exception) {
                // or the next change anywhere would jump into the list that did not open
                tapped = null
                failed()
            } finally {
                patience.cancel()
                isSlow = false
            }
        }
    }

    private data class Answered(val all: Overview, val next: OpenList?, val folded: Set<String>, val target: String?)

    private fun take(all: Overview, next: OpenList?, folded: Set<String>, last: String?) {
        val id = next?.list?.id
        overview = all
        tapped = null
        if (id != open?.list?.id) {
            open?.let { known[it.list.id] = folds.copy(held = emptyMap()) }
            endHold()
            selected = null
            arrived = null
            changes.addRefusal = null
            folds = next?.let { (known[it.list.id] ?: TaskFolds()).copy(sections = folded) } ?: TaskFolds()
            target = last
        } else list(id).let {
            // A list follows its first line. At its beginning it stays there, or what comes back above that line would be out of sight.
            if (!it.canScrollBackward) it.requestScrollToItem(0)
        }
        selected = selected?.let { ids -> next?.contents?.all?.filter { it.id in ids }?.map { it.id }?.toSet() }
        if (next?.contents?.sections?.none { it.id == target } != false) target = null
        open = next
    }

    internal fun failed() { failures++; generation++ }
    internal fun renew() { generation++ }

    fun sort(sorting: Sorting<TaskSort>) { open?.list?.id?.let { id -> changes.quietly { sort(id, sorting) } } }

    fun foldSection(id: String) = fold(folds.toggleSection(id))
    fun foldSubtasks(id: String) { folds = folds.toggleSubtasks(id) }
    fun foldDone() { folds = folds.toggleDone() }
    private fun fold(next: TaskFolds) {
        folds = next
        open?.let { kept.fold(it.list.id, next.sections.intersect(it.contents.sections.map { section -> section.id }.toSet())) }
    }

    /** Where new items go from now on. */
    fun aim(section: String?) { target = section; open?.let { kept.aim(it.list.id, section) } }

    /** New items are there: the first one comes into sight. */
    internal fun arrived(id: String, section: String?) {
        if (section in folds.sections) fold(folds.toggleSection(section!!))
        arrived = id
    }
    fun seen(id: String) { if (arrived == id) arrived = null }

    fun select(id: String? = null) { selected = selected.orEmpty() + listOfNotNull(id) }
    fun toggle(id: String) { selected = selected.orEmpty().toggled(id) }
    fun endSelection() { selected = null }

    /** Shows [ids] as ticked before the core has said so. The lines stay where they are until the person has not ticked anything for a moment. */
    internal fun ticked(ids: Set<String>, done: Boolean, now: Long) {
        ticks++
        search.ticked(ids, done, now)
        val list = open ?: return
        if (folds.held.isEmpty()) folds = folds.copy(held = list.contents.doneAt())
        open = list.copy(contents = list.contents.ticked(ids, done, now))
        holding?.cancel()
        holding = scope.launch { delay(HOLD); endHold() }
    }
    internal fun endHold() { holding?.cancel(); holding = null; if (folds.held.isNotEmpty()) folds = folds.copy(held = emptyMap()) }

    private companion object {
        const val SLOW = 200L
        const val HOLD = 2_000L
    }
}
