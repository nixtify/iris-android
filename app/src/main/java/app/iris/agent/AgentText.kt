package app.iris.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * What the model says to one line of the user's while the turn runs: sentences that stand while the work goes on, and the text it is
 * writing. Every line has its own, so what a cancelled turn still delivers cannot reach the next answer. Only the newest state is kept:
 * writing never waits for the screen, which takes what is there when it draws. None of it goes into the conversation the model gets, and
 * only what stands goes into the log, under the rules for the answer. [clock] is in milliseconds.
 */
class AgentText(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    /** A sentence before the answer ("I'll have a look."). It stays. [joins]: it came right after the one before and stands in the same bubble. */
    data class Interim(val id: Int, val text: String, val joins: Boolean = false)

    /** [text] is all of what the model is writing, the text [id], as it wrote it. Empty while something is being done. */
    data class State(val interims: List<Interim> = emptyList(), val id: Int = 0, val text: String = "") {
        /** The model said something for this line, whether or not it is still shown. */
        val begun: Boolean get() = id > 0
    }

    private val now = MutableStateFlow(State())
    val state: StateFlow<State> = now
    val begun: Boolean get() = now.value.begun

    private var lastStood: Long? = null
    /** The text the user spoke into, or the last before that. */
    @Volatile private var spokenInto = NONE

    /** The user says something: what comes from now on stands below that, in a bubble of its own. Returns the last text above it, 0 for none. */
    fun interrupted(): Int = now.value.id.also { spokenInto = it }

    /** The whole text [id] so far. */
    fun write(id: Int, text: String) = now.update { it.copy(id = id, text = text) }

    /** The text [id] stands as [text], and the work goes on. */
    fun stands(id: Int, text: String) {
        val at = clock()
        val before = now.value.interims.lastOrNull()?.id ?: NONE
        val joins = lastStood?.let { at - it < SAME_BUBBLE_MS } == true && !(before <= spokenInto && id > spokenInto)
        lastStood = at
        now.update { State(it.interims + Interim(id, text, joins), id) }
    }

    /** What was being written broke off. */
    fun drop() = now.update { it.copy(text = "") }

    private companion object {
        /** A sentence that comes sooner after the last one goes on in its bubble (docs/DESIGN.md, section 4). */
        const val SAME_BUBBLE_MS = 2_000L
        const val NONE = -1
    }
}
