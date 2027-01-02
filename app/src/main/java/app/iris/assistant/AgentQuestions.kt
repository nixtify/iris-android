package app.iris.assistant

import app.iris.agent.AgentResult.Question
import app.iris.agent.AgentResult
import app.iris.core.CoreBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray

/**
 * What the model asked before an action and the user has not answered. The core keeps these questions, decides what counts as an answer
 * and lets them lapse; the app only remembers where each one was asked, and shows it there as the core last described it. A question
 * belongs to its window: it goes with that one, and stays open while the user talks about something else, there or in the other window.
 */
internal class AgentQuestions(private val core: () -> String? = CoreBridge::openConfirmations, private val close: (String) -> Unit = CoreBridge::cancelConfirmation) {
    /**
     * An open [question], the language it was asked in, and the [window] that shows it. [expired]: the user ticked it too late. The core
     * has forgotten it then, and it only stands there to say so.
     */
    data class Asked(val question: Question, val lang: String, val window: Any? = null, val expired: Boolean = false) {
        val id: String get() = question.id
        /** The words that count as a yes, when not every yes does. */
        val yes: String? get() = question.yesText
    }

    private val places = MutableStateFlow<List<Asked>>(emptyList())
    /** What the windows show, oldest first. */
    val shown: StateFlow<List<Asked>> = places

    /** What the last answer ended with, as the app sees it: it also reminds of a question without the core, which calls it an old one then. */
    @Volatile private var saidLast: String? = null

    /**
     * The turn ended with the question [asked], and its window shows it from now on. False: the core has closed it meanwhile, because
     * something new was said before anybody could see it ([begin]). Then it is not shown either.
     */
    fun ask(asked: Asked): Boolean {
        val open = listed()
        update(open)
        if (open.none { it.id == asked.id }) return false
        places.update { all -> all.filterNot { it.id == asked.id } + asked }
        return true
    }

    /** Iris answered, and her answer ended with the question [id], or with none. */
    fun said(id: String?) { saidLast = id }

    /**
     * What the core has [open] now; null: ask it. What is not among it any more was carried out, closed or lapsed, and goes without a
     * word. What nobody was shown yet does not come in here: only [ask] shows a question.
     */
    fun update(open: List<Question>?) {
        val now = (open ?: listed()).associateBy { it.id }
        places.update { all -> all.mapNotNull { asked ->
            // a tick of the user's is known here before a turn that ran meanwhile can report it
            now[asked.id]?.let { asked.copy(question = it.copy(confirmed = it.confirmed || asked.question.confirmed)) } ?: asked.takeIf { it.expired }
        } }
    }

    /**
     * Something new is said. The core closes whatever it has open and the app never showed: only a question that somebody saw or heard may
     * be agreed to. And what was too late has been said long enough.
     */
    fun begin() {
        places.update { all -> all.filterNot { it.expired } }
        listed().map { it.id }.filterNot(::isPlaced).forEach(close)
    }

    /** The user ticked the question [id]. Null when it is not open here, or was ticked before: then there is nothing to do. */
    fun tick(id: String): Asked? {
        var ticked: Asked? = null
        places.update { all ->
            ticked = all.firstOrNull { it.id == id && !it.expired && !it.question.confirmed }?.let { it.copy(question = it.question.copy(confirmed = true, asked = false, needsNamed = false)) }
            all.map { ticked?.takeIf { now -> now.id == it.id } ?: it }
        }
        return ticked
    }

    /** The tick on [id] came too late: nothing was done, and nothing will be. */
    fun expire(id: String) = places.update { all -> all.map { if (it.id == id) it.copy(question = it.question.copy(confirmed = false, asked = false), expired = true) else it } }

    /** The user stopped the work before the ticked question [id] had its turn: it waits again, and needs a new tick. */
    fun untick(id: String) = places.update { all -> all.map { if (it.id == id) it.copy(question = it.question.copy(confirmed = false)) else it } }

    /**
     * The model writes, so what it did before is done: what the core closed goes now, not only with the end of the answer that says so.
     * The rest stays as it is, because whether it is still asked is known only then.
     */
    fun dropClosed() {
        if (places.value.isEmpty()) return
        val open = listed().map { it.id }
        places.update { all -> all.filter { it.expired || it.id in open } }
    }

    /** The question [id] is over, and what became of it is said elsewhere. */
    fun over(id: String) = places.update { all -> all.filterNot { it.id == id } }

    /** Whether anything waits for the user. */
    val waiting: Boolean get() = open().isNotEmpty()

    /** The question that was the last thing Iris said, so that a bare yes means it. */
    fun last(): Asked? = open().let { open -> all(open).firstOrNull { open[it.id] == true || it.id == saidLast } }

    /** Everything that waits for an answer. */
    fun all(): List<Asked> = all(open())

    private fun all(open: Map<String, Boolean>) = places.value.filter { it.id in open && !it.question.confirmed }

    fun isOpen(id: String): Boolean = id in open()

    /** The user does not want it any more. Counts at once, also while a turn runs. */
    fun cancel(id: String) { over(id); close(id) }

    /** Everything asked in [window] is dismissed; what the other window asked can still be read and answered there. */
    fun cancelIn(window: Any?) = places.value.filter { it.window === window }.forEach { cancel(it.id) }

    private fun isPlaced(id: String) = places.value.any { it.id == id }

    /** The ids of what is open, each with whether it was the last thing Iris said. The core is not even loaded to find out that nothing is. */
    private fun open(): Map<String, Boolean> = if (places.value.isEmpty()) emptyMap() else listed().filter { isPlaced(it.id) }.associate { it.id to it.asked }

    private fun listed(): List<Question> = core()?.let { AgentResult.questions(JSONArray(it)) }.orEmpty()
}
