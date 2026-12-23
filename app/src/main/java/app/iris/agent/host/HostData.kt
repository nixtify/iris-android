package app.iris.agent.host

import org.json.JSONArray
import org.json.JSONObject

internal fun success(): JSONObject = JSONObject().put("ok", true)

/** [code] is one of the contract's codes; [message] a short sentence for the user where the phone knows more than the code says. */
internal fun failure(code: String, message: String? = null): JSONObject =
    JSONObject().put("ok", false).put("error", code).apply { if (!message.isNullOrBlank()) put("message", message) }

/** The name fits several things, or only resembles one: the model asks and calls again with exactly one of [choices]. */
internal fun ambiguous(choices: List<String>): JSONObject = failure("ambiguous").put("choices", JSONArray(choices))
