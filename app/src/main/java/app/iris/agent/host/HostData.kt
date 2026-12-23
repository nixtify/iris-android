package app.iris.agent.host

import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

internal fun success(): JSONObject = JSONObject().put("ok", true)

/** [code] is one of the contract's codes; [message] a short sentence for the user where the phone knows more than the code says. */
internal fun failure(code: String, message: String? = null): JSONObject =
    JSONObject().put("ok", false).put("error", code).apply { if (!message.isNullOrBlank()) put("message", message) }

/**
 * The choices offered when a name fitted several things (`ambiguous`). The model asks the user and calls again, usually in the
 * next turn, with exactly one of them: that call means this one and is not matched again.
 */
internal class OfferedChoices {
    private val last = ConcurrentHashMap<String, List<String>>()

    fun ambiguous(kind: String, choices: List<String>): JSONObject {
        last[kind] = choices
        return failure("ambiguous").put("choices", JSONArray(choices))
    }

    /** The offered choice that [said] names, or null when it names none. */
    fun picked(kind: String, said: String): String? = last[kind]?.firstOrNull { it.equals(said.trim(), ignoreCase = true) }
}
