package app.iris.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What became of storing what is written on the page of a note. */
internal sealed interface Saving {
    data object Running : Saving
    data object Done : Saving
    data class Refused(val why: Refusal) : Saving
    /** The note was changed elsewhere and is [now] this. */
    data class Changed(val now: Note) : Saving
    /** The store could not do it. */
    data object Failed : Saving
}

/**
 * Stores what is written on the pages of notes, each page once. It outlives a turn of the phone: the page that is built anew finds out
 * here what became of it. Otherwise that page would take the note for a new one still, and the next tap would make a second one.
 */
@Stable
internal class NoteSaves(private val background: CoroutineContext = Dispatchers.IO) : ViewModel() {
    private var latest by mutableStateOf<Pair<String, Saving>?>(null)

    /** Null when nothing on [page] waits for an answer. A page is named by the key of its `Editing`. */
    fun of(page: String): Saving? = latest?.takeIf { it.first == page }?.second

    /** Does nothing while [page] is being stored, or when it has been. */
    fun start(page: String, store: () -> Answer) {
        if (isOver(page)) return
        latest = page to Saving.Running
        viewModelScope.launch {
            val answer = try {
                when (val answer = withContext(background) { store() }) {
                    is Answer.Done -> Saving.Done
                    is Answer.Refused -> Saving.Refused(answer.why)
                    is Answer.Changed -> Saving.Changed(answer.now)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Saving.Failed
            }
            latest = page to answer
        }
    }

    /** Something else is written on [page] now, so what was said about it no longer holds. */
    fun forget(page: String) { if (of(page) != null && !isOver(page)) latest = null }

    /** From the tap on, whatever is written on [page] would not be stored any more. */
    fun isOver(page: String) = of(page).let { it == Saving.Running || it == Saving.Done }
}
