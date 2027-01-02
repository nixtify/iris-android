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
 *
 * @param all the user has asked for everything there is, so one talk after the other comes while they read on.
 */
class EarlierChat(private val history: ChatHistory, private val scope: CoroutineScope, private val size: Int = PAGE, private val all: Boolean = false) {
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
    /** Which talk each of [loaded] is from. */
    private val talkOf = mutableMapOf<Long, String>()
    var state by mutableStateOf(State.NOTHING)
        private set
    /** Where it stands when there is another talk. */
    private val more get() = if (all) State.GOES_ON else State.WAITING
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
    /** Whether [newest] is known. Until then nobody can say whether something said begins another talk, and it waits in [unjudged]. */
    private var looked = false
    private val unjudged = mutableListOf<() -> Unit>()
    private var job: Job? = null

    /** Whether the user can ask for more now. */
    val canAsk: Boolean get() = state == State.WAITING || state == State.FAILED

    /** Finds out whether there is anything, once. */
    fun look() {
        if (!keeps || state != State.NOTHING || job?.isActive == true) return
        if (all) state = State.LOADING
        job = scope.launch {
            attempt {
                // something may be said while the history is being opened, and that is not earlier
                do { val asked = from; talk = history.talkBefore(asked) } while (asked != from)
                known(talk)
                state = if (talk == null) State.NOTHING else more
                if (all && talk != null) readOn(asked = false)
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
        loaded.clear(); talkOf.clear()
        talk = null; from = null; newest = null
        looked = false; unjudged.clear()
        state = State.NOTHING
        look()
    }

    /**
     * The user's [line] was kept as part of [now], at [place]. When that is another talk than before, [line] opens it, and what the
     * cards in [above] show is how things were then.
     */
    fun said(line: Line, now: PastTalk, place: Long, above: List<Line>) {
        kept(place)
        if (looked) judge(line, now, above) else above.toList().let { then -> unjudged += { judge(line, now, then) } }
    }

    /** Something was kept at [place] that has no line of its own here: it is of now, and must not come back as earlier. */
    fun kept(place: Long) { if (from == null) from = place }

    /** Something is different in the history: what was deleted leaves the chat too, and a talk has the topic and title it has now. */
    fun refresh() {
        scope.launch {
            // a page that is being read may still have it
            job?.join()
            // what cannot be read now stays as it is
            try { talkOf.values.toSet().forEach { id -> renew(id, history.talk(id)) } } catch (e: CancellationException) { throw e } catch (e: Exception) {
                IrisLog.w("History", "refresh failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun renew(id: String, now: PastTalk?) {
        val said = loaded.filter { talkOf[it.id] == id }
        if (now != null) { said.firstOrNull { it.opens != null }?.let { it.opens = TalkStart(now.startedAt, now.title ?: it.text, now.topic) }; return }
        loaded.removeAll(said)
        said.forEach { talkOf -= it.id }
        // it was read only in part, and the next one comes when the user asks for it
        if (state == State.GOES_ON && talk?.id == id) { talk = null; state = more }
        if (loaded.isEmpty() && state == State.ALL) state = State.NOTHING
    }

    private fun known(last: PastTalk?) {
        if (looked) return
        looked = true
        newest = last?.id
        unjudged.forEach { it() }
        unjudged.clear()
    }

    private fun judge(line: Line, now: PastTalk, above: List<Line>) {
        if (now.id != newest) {
            line.opens = TalkStart(now.startedAt, now.title ?: line.text, now.topic)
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
        var here = talk ?: history.talkBefore(from)
        known(here)
        var page = here?.let { pageOf(it) }
        // deleted since it was found: then the one before it
        while (page != null && page.messages.isEmpty()) {
            val gone = here?.id
            here = history.talkBefore(from)?.takeIf { it.id != gone }
            page = here?.let { pageOf(it) }
        }
        talk = here
        if (here == null || page == null) { state = if (loaded.isEmpty()) State.NOTHING else State.ALL; return }
        val lines = page.messages.map(::lineOf)
        if (!page.earlier) lines.first().let { it.opens = TalkStart(here.startedAt, here.title ?: it.text, here.topic) }
        beforeLines()
        loaded.addAll(0, lines)
        lines.forEach { talkOf[it.id] = here.id }
        from = page.messages.first().place
        if (asked) brought++
        if (page.earlier) { state = State.GOES_ON; return }
        talk = null
        talk = history.talkBefore(from)
        state = if (talk == null) State.ALL else more
    }

    /** What is said while it is read stands among the lines of now, and must not be here too. */
    private suspend fun pageOf(talk: PastTalk): PastPage {
        while (true) {
            val before = from
            val page = history.page(talk.id, before, size)
            if (before == from) return page
        }
    }

    private fun lineOf(message: PastMessage) =
        // Lines of now count up from 0.
        Line(-message.place, if (message.byUser) Speaker.USER else Speaker.IRIS, message.text, card = message.card, at = message.at, past = true)

    companion object { const val PAGE = 40 }
}
