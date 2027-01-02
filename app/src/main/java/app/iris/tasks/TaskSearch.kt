package app.iris.tasks

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.iris.ui.list.Found
import app.iris.ui.list.SearchPlace
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * A search in all lists. While the same is asked for, a hit keeps its place, also once it is ticked. [isBusy]: something is being stored,
 * so what the store says now is behind the page. [onFailed]: it could not be asked.
 */
@Stable
internal class TaskSearch(private val shelf: TaskShelf, private val background: CoroutineContext, private val isBusy: () -> Boolean, private val onFailed: () -> Unit) {
    var isOn by mutableStateOf(false)
        private set
    val query = TextFieldState()
    var place by mutableStateOf(SearchPlace())
        private set
    var found by mutableStateOf<Found<TaskHit>?>(null)
        private set
    private var revision by mutableIntStateOf(0)
    /** What was ticked or opened again in this search. It does not leave the page, wherever the core ranks it now. */
    private val touched = mutableSetOf<String>()

    fun start() { place = SearchPlace(); isOn = true }
    fun end() { isOn = false; query.clearText(); found = null; touched.clear() }
    /** Something is different in the store than what is shown. */
    fun changed() { revision++ }

    /** Shows [ids] as ticked before the core has said so. */
    fun ticked(ids: Set<String>, done: Boolean, now: Long) {
        if (!isOn) return
        touched += ids
        found = found?.let { shown -> shown.copy(first = shown.first.map { if (it.item.id in ids) it.copy(item = it.item.copy(doneAt = now.takeIf { done })) else it }) }
    }

    /** Answers what is typed, as long as it is collected. */
    suspend fun follow() = snapshotFlow { query.text.toString() to revision }.collectLatest { (asked, _) ->
        // the hits of before stay until there are new ones, except when nothing is asked any more
        if (asked.isBlank()) { found = null; touched.clear(); return@collectLatest }
        val answer = try {
            withContext(background) { shelf.search(asked) }
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (_: Exception) {
            onFailed()
            return@collectLatest
        }
        val shown = found?.takeIf { it.query == asked }
        if (shown == null) touched.clear()
        // the next answer comes when what was ticked is stored
        if (shown != null && isBusy()) return@collectLatest
        found = if (shown == null) answer else answer.inPlacesOf(shown, touched)
    }
}

/**
 * This answer in the order of [before]: what was there stays where it stood, what is new comes below, what is gone goes. An item of
 * [touched] that only fell out of the first hits stays too.
 */
internal fun Found<TaskHit>.inPlacesOf(before: Found<TaskHit>, touched: Set<String>): Found<TaskHit> {
    val now = first.associateBy { it.item.id }
    val stay = before.first.mapNotNull { old -> now[old.item.id] ?: old.takeIf { total > first.size && old.item.id in touched } }
    val stood = before.first.mapTo(mutableSetOf()) { it.item.id }
    return copy(first = stay + first.filterNot { it.item.id in stood })
}
