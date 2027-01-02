package app.iris.assistant

import org.json.JSONArray
import org.json.JSONObject

/**
 * The conversation as the model is told it (`history` of `agent_turn`): the last turns, in this process only, forgotten after half an
 * hour of quiet and as soon as another model answers. What the phone answered itself is in here only as far as [Privacy] lets it.
 *
 * Each answer keeps whether it may repeat words of others (`informed`), exactly as the core said it: after such an answer the core
 * asks before Iris remembers something. The core takes a missing one for a yes, so an answer nobody vouched for has none.
 */
internal class AgentHistory(private val now: () -> Long = System::currentTimeMillis) {
    private class Turn(val user: List<String>, val assistant: String, val holds: Set<String>, val informed: Boolean?)
    private val turns = ArrayDeque<Turn>()
    private var model = ""
    private var last = 0L
    private var heard = 0L

    /** When this conversation began, whoever answers in it: with the first line after half an hour of quiet. What was done before is not meant by "undo". */
    @get:Synchronized var beganAt = 0L
        private set

    /** The user said something. */
    @Synchronized fun line() {
        val at = now()
        if (at - maxOf(heard, last) > QUIET_MS) beganAt = at
        heard = at
    }

    /** [user]: the request, and what the user said into it while Iris worked. */
    @Synchronized fun add(user: List<String>, assistant: String, holds: Set<String>, informed: Boolean? = null) {
        val said = user.map { it.trim().take(MAX_USER) }.filter { it.isNotEmpty() }
        if (said.isEmpty() || assistant.isBlank()) return
        forgetOld()
        turns += Turn(said.takeLast(MAX_MESSAGES - 1), assistant.trim().take(MAX_ASSISTANT), holds, informed)
        while (turns.sumOf { it.user.size + 1 } > MAX_MESSAGES) turns.removeFirst()
        last = now()
    }

    /** The turns for [model], oldest first; another model than before starts with none. */
    @Synchronized fun forModel(model: String): JSONArray {
        if (model != this.model) { turns.clear(); this.model = model }
        forgetOld()
        return JSONArray().apply {
            for (t in turns) {
                t.user.forEach { put(JSONObject().put("role", "user").put("content", it)) }
                // putOpt leaves a null out
                put(JSONObject().put("role", "assistant").put("content", t.assistant).putOpt("informed", t.informed))
            }
        }
    }

    /** The skills whose data the model can read in the turns, and so repeat without looking anything up. */
    @Synchronized fun holds(): Set<String> { forgetOld(); return turns.flatMapTo(mutableSetOf()) { it.holds } }

    private fun forgetOld() { if (now() - last > QUIET_MS) turns.clear() }

    companion object {
        /** Six turns, fewer when the user spoke into them. The core sends no more. */
        const val MAX_MESSAGES = 12
        const val QUIET_MS = 30 * 60_000L
        private const val MAX_USER = 1000
        private const val MAX_ASSISTANT = 2000
    }
}
