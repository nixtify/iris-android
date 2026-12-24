package app.iris.assistant

import app.iris.core.CoreBridge
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray

/**
 * What the model asked before an action and the user has not answered. The core keeps these questions, decides what counts as an answer
 * and lets them lapse; the app only remembers where each one was asked. A question belongs to its window: it goes with that one, and
 * stays open while the user talks about something else, there or in the other window.
 */
internal class AgentQuestions(private val core: () -> String? = CoreBridge::openConfirmations, private val close: (String) -> Unit = CoreBridge::cancelConfirmation) {
    /** An open question, the language it was asked in, and the words that count as a yes to it, when not every yes does. */
    class Asked(val id: String, val lang: String, val yes: String? = null)
    private class Place(val window: Any?, val asked: Asked)
    private val places = ConcurrentHashMap<String, Place>()
    /** What the last answer ended with, as the app sees it: it also reminds of a question without the core, which calls it an old one then. */
    @Volatile private var saidLast: String? = null

    /** The turn ended with the question [asked], shown in [window]. */
    fun ask(asked: Asked, window: Any?) {
        places.keys.retainAll(open().keys)
        places[asked.id] = Place(window, asked)
    }

    /** Iris answered, and her answer ended with the question [id], or with none. */
    fun said(id: String?) { saidLast = id }

    /**
     * Closes whatever the core has open and the app never showed. Belongs before every turn: only a question that somebody saw or heard
     * may be agreed to.
     */
    fun closeUnseen() = listed().keys.filterNot(places::containsKey).forEach(close)

    /** Whether anything waits for the user. */
    val waiting: Boolean get() = open().isNotEmpty()

    /** The question that was the last thing Iris said, so that a bare yes means it. */
    fun last(): Asked? = open().entries.firstOrNull { it.value || it.key == saidLast }?.let { places[it.key]?.asked }

    /** Everything that is open. */
    fun all(): List<Asked> = open().keys.mapNotNull { places[it]?.asked }

    fun isOpen(id: String): Boolean = id in open()

    /** The user does not want it any more. Counts at once, also while a turn runs. */
    fun cancel(id: String) { places.remove(id); close(id) }

    /** Everything asked in [window] is dismissed; what the other window asked can still be read and answered there. */
    fun cancelIn(window: Any?) = places.filterValues { it.window === window }.keys.forEach(::cancel)

    /** The ids of what is open, each with whether it was the last thing Iris said. The core is not even loaded to find out that nothing is. */
    private fun open(): Map<String, Boolean> = if (places.isEmpty()) emptyMap() else listed().filterKeys(places::containsKey)

    private fun listed(): Map<String, Boolean> {
        val all = JSONArray(core() ?: return emptyMap())
        return List(all.length()) { all.getJSONObject(it) }.associate { it.getString("id") to it.optBoolean("asked") }
    }
}
