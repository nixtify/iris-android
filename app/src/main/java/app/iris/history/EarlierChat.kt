package app.iris.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.iris.log.IrisLog
import com.anisync.android.presentation.home.Line
import com.anisync.android.presentation.home.Speaker
import com.anisync.android.presentation.home.TalkStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * What the chat has brought back from the [history], above the lines of now. The user asks for one talk at a time ([load]); a long one
 * comes in pages of [size] messages, and the chat asks for the next while the user reads on. Belongs to the main thread.
 */
class EarlierChat(private val history: ChatHistory, private val scope: CoroutineScope, private val size: Int = PAGE) {
    enum class State {
        /** Nothing was ever said before, or nothing is kept. */
        NOTHING,
        /** There is an earlier talk, for the user to ask for. */
        WAITING,
        /** The first of [lines] is in the middle of its talk; the rest comes by itself. */
        GOES_ON,
        LOADING,
        /** It could not be read; [load] tries again. */
        FAILED,
        /** Everything there is stands in the chat. */
        ALL,
    }

    private val loaded = mutableStateListOf<Line>()
    /** The oldest first. */
    val lines: List<Line> get() = loaded
    var state by mutableStateOf(State.NOTHING)
        private set
    /** How often the user asked for a talk and got it. */
    var brought by mutableStateOf(0)
        private set
    /** Told right before [lines] get more, while everything on screen still stands where it was. */
    var beforeLines: () -> Unit = {}
    val keeps: Boolean get() = history.keeps

    /** The talk to read next, or the one [loaded] begins in the middle of. */
    private var talk: PastTalk? = null
    /** What is on screen begins here. */
    private var from: Long? = null
    /** The talk of the newest message there is, on screen or not. */
    private var newest: String? = null
    private var job: Job? = null

    /** Whether the user can ask for more now. */
    val canAsk: Boolean get() = state == State.WAITING || state == State.FAILED

    /** Finds out whether there is anything, once. */
    fun look() {
        if (!keeps || state != State.NOTHING || job?.isActive == true) return
        job = scope.launch {
            attempt {
                talk = history.talkBefore(from)
                if (newest == null) newest = talk?.id
                if (talk != null) state = State.WAITING
            }
        }
    }

    /** Brings the next talk, or the next page of the one that goes on. Null when there is nothing to do now. */
    fun load(): Job? {
        if (!canAsk && state != State.GOES_ON) return null
        val asked = state != State.GOES_ON
        state = State.LOADING
        return scope.launch { attempt { readOn(asked) } }.also { job = it }
    }

    /** The chat shows nothing any more and starts again. */
    fun clear() {
        job?.cancel()
        job = null
        loaded.clear()
        talk = null; from = null; newest = null
        state = State.NOTHING
        look()
    }

    /**
     * The user's [line] was kept as part of [now], at [place]. When that is another talk than before, [line] opens it, and what the
     * cards in [above] show is how things were then.
     */
    fun said(line: Line, now: PastTalk, place: Long, above: List<Line>) {
        if (from == null) from = place
        if (now.id != newest) {
            line.opens = TalkStart(now.startedAt, now.title ?: line.text)
            above.forEach { it.past = true }
        }
        newest = now.id
    }

    private suspend fun attempt(what: suspend () -> Unit) {
        try { what() } catch (e: CancellationException) { throw e } catch (e: Exception) {
            IrisLog.w("History", "read failed: ${e.javaClass.simpleName}")
            state = State.FAILED
        }
    }

    private suspend fun readOn(asked: Boolean) {
        val here = talk ?: history.talkBefore(from)
        if (here == null) { state = if (loaded.isEmpty()) State.NOTHING else State.ALL; return }
        talk = here
        val page = history.page(here.id, from, size)
        val lines = page.messages.map(::lineOf)
        val first = lines.firstOrNull()
        if (first != null) {
            if (!page.earlier) first.opens = TalkStart(here.startedAt, here.title ?: first.text)
            beforeLines()
            loaded.addAll(0, lines)
            from = page.messages.first().place
            if (asked) brought++
        }
        if (page.earlier && first != null) { state = State.GOES_ON; return }
        talk = null
        // Without a message to go on from, the same talk would come again.
        if (first != null) talk = history.talkBefore(from)
        state = if (talk == null) State.ALL else State.WAITING
    }

    private fun lineOf(message: PastMessage) =
        // Lines of now count up from 0.
        Line(-message.place, if (message.byUser) Speaker.USER else Speaker.IRIS, message.text, card = message.card, at = message.at, past = true)

    companion object { const val PAGE = 40 }
}
