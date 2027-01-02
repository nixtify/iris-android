package app.iris.agent

import org.json.JSONObject

/**
 * What the core reports while a turn runs (`Phone::agent_event`; the events are described in the core's docs/AI_INTEGRATION.md). [turn] is
 * the app's own name for the turn, [seq] counts within it. What the turn comes to is its result ([AgentResult]) and no event.
 */
internal sealed interface AgentEvent {
    val turn: String
    val seq: Int

    /** Text of the model's for the user: all of it so far, each time. */
    data class Say(override val turn: String, override val seq: Int, val id: Int, val text: String, val state: State) : AgentEvent
    /** An action begins ([running]) or is over. [word]: what Iris works on, in the language of the turn ("Homework"). */
    data class Step(override val turn: String, override val seq: Int, val id: Int, val word: String?, val running: Boolean) : AgentEvent

    enum class State {
        /** It is still being written. */
        OPEN,
        /** It stands, and the work goes on. */
        INTERIM,
        /** It is the answer of the turn. */
        ANSWER,
        /** It broke off and is no part of the conversation. */
        DROPPED,
    }

    companion object {
        /** Null for what this version of the app does not know. */
        fun parse(json: JSONObject): AgentEvent? {
            val turn = json.optString("turn"); val seq = json.optInt("seq"); val id = json.optInt("id"); val state = json.optString("state")
            return when (json.optString("kind")) {
                "say" -> State.entries.firstOrNull { it.name.equals(state, ignoreCase = true) }?.let { Say(turn, seq, id, json.optString("text"), it) }
                "step" -> Step(turn, seq, id, json.optString("word").ifBlank { null }, running = state == "started")
                else -> null
            }
        }
    }
}
