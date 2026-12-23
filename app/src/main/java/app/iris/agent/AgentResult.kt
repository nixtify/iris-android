package app.iris.agent

import app.iris.core.CoreBridge
import app.iris.core.CoreReply
import org.json.JSONArray
import org.json.JSONObject

/** The answer of the core's `agent_turn` and `agent_confirm`, in the app's types. */
sealed interface AgentResult {
    /** Why the core decided as it did, for the log: codes, no text of the user's. */
    val reason: String

    /** The modules whose guidance had no room in the request, for the log. */
    val leftOut: List<String>

    /** The phone's own assistant answers. [offline]: only because there is no connection, in a mode that relies on the model. */
    data class Local(val offline: Boolean, override val reason: String, override val leftOut: List<String> = emptyList()) : AgentResult

    /** What the model's turn did, whichever way it ended. */
    sealed interface Turn : AgentResult { val done: Done }
    data class Answer(val text: String, val truncated: Boolean, override val done: Done, override val reason: String, override val leftOut: List<String> = emptyList()) : Turn
    /** The model wants to run [id] with [args], and the user must say yes first. */
    data class Confirm(val id: String, val args: JSONObject, override val done: Done, override val reason: String, override val leftOut: List<String> = emptyList()) : Turn
    data class Failed(val error: String, val fallback: Fallback, override val done: Done, override val reason: String, override val leftOut: List<String> = emptyList()) : Turn

    enum class Fallback { LOCAL, LOCAL_WITH_NOTICE, ERROR }

    /** An action that was tried, and the [result] the model read: data, never a sentence. [ok]: it worked. */
    data class Action(val id: String, val args: JSONObject, val result: JSONObject = JSONObject()) {
        val ok: Boolean get() = result.optBoolean("ok")
    }

    /** The [actions] tried so far, and what the core's own skills said to them (with their entries). */
    data class Done(val actions: List<Action> = emptyList(), val replies: List<CoreReply> = emptyList())

    companion object {
        fun parse(json: JSONObject): AgentResult {
            val reason = json.optString("reason")
            val leftOut = json.optJSONArray("guidance_left_out")?.let { ids -> List(ids.length(), ids::getString) }.orEmpty()
            val done = Done(
                json.optJSONArray("done").rows { Action(it.optString("id"), it.optJSONObject("args") ?: JSONObject(), it.optJSONObject("result") ?: JSONObject()) },
                json.optJSONArray("replies").rows { CoreBridge.reply(it) },
            )
            return when (json.optString("kind")) {
                "local" -> Local(json.optBoolean("offline"), reason, leftOut)
                "answer" -> Answer(json.optString("text"), json.optBoolean("truncated"), done, reason, leftOut)
                "confirm" -> Confirm(json.getString("id"), json.optJSONObject("args") ?: JSONObject(), done, reason, leftOut)
                else -> Failed(json.optString("error").ifBlank { "protocol" }, when (json.optString("fallback")) {
                    "local" -> Fallback.LOCAL; "local_with_notice" -> Fallback.LOCAL_WITH_NOTICE; else -> Fallback.ERROR
                }, done, reason, leftOut)
            }
        }

        private fun <T> JSONArray?.rows(row: (JSONObject) -> T): List<T> = if (this == null) emptyList() else List(length()) { row(getJSONObject(it)) }
    }
}
