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
    /** An open question, and the language it was asked in. */
    class Asked(val id: String, val lang: String)
    private class Place(val window: Any?, val lang: String)
    private val places = ConcurrentHashMap<String, Place>()

    /** The turn ended with the question [id], asked in [window]. */
    fun ask(id: String, window: Any?, lang: String) {
        places.keys.retainAll(open().keys)
        places[id] = Place(window, lang)
    }

    /** Whether anything waits for the user. */
    val waiting: Boolean get() = open().isNotEmpty()

    /** The question that was the last thing Iris said, so that a bare yes means it. */
    fun last(): Asked? = open().entries.firstOrNull { it.value }?.let { (id, _) -> places[id]?.let { Asked(id, it.lang) } }

    fun isOpen(id: String): Boolean = id in open()

    /** The user does not want it any more. Counts at once, also while a turn runs. */
    fun cancel(id: String) { places.remove(id); close(id) }

    /** Everything asked in [window] is dismissed; what the other window asked can still be read and answered there. */
    fun cancelIn(window: Any?) = places.filterValues { it.window === window }.keys.forEach(::cancel)

    /** The ids of what is open, each with whether it was the last thing Iris said. The core is not even loaded to find out that nothing is. */
    private fun open(): Map<String, Boolean> {
        if (places.isEmpty()) return emptyMap()
        val all = JSONArray(core() ?: return emptyMap())
        return List(all.length()) { all.getJSONObject(it) }.associate { it.getString("id") to it.optBoolean("asked") }.filterKeys(places::containsKey)
    }
}
