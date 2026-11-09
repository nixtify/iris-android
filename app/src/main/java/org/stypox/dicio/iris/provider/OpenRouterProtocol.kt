package org.stypox.dicio.iris.provider

import org.json.JSONArray
import org.json.JSONObject

/** Failure kinds the user can act on; mapped to spoken texts in the evaluator. */
enum class CloudFailure(val code: String) {
    KEY("or_key"), CREDITS("or_credits"), FORBIDDEN("or_forbidden"), TIMEOUT("timeout"), RATE("or_rate"),
    MODEL_DOWN("or_model_down"), NO_PROVIDER("or_no_provider"), NO_MODEL("or_no_model"), SETUP("or_setup"), FAILED("failed"),
}

class CloudException(val failure: CloudFailure, val retryAfterSeconds: Int? = null) : Exception(failure.code)

sealed interface OpenRouterResult {
    data class Content(val text: String) : OpenRouterResult
    data class ToolCall(val name: String, val arguments: String) : OpenRouterResult
}

/** Pure request/response handling for OpenRouter chat completions (OpenAI-compatible). No networking, no secrets. */
object OpenRouterProtocol {
    const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    const val MODELS_ENDPOINT = "https://openrouter.ai/api/v1/models"
    const val MAX_HISTORY_CHARS = 6_000

    data class Message(val role: String, val content: String)

    /**
     * @param useTools offer the one controlled function `iris_skill`; only for models that list "tools"
     * @param denyDataCollection ask OpenRouter to route only to providers that do not collect/train on prompts
     */
    fun requestBody(model: String, system: String, history: List<Message>, user: String, skillIds: List<String>, useTools: Boolean, denyDataCollection: Boolean, freeOnly: Boolean = false): String {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.takeLast(8).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content.take(1500))) }
        messages.put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.4).put("max_tokens", 700)
        if (useTools && skillIds.isNotEmpty()) {
            val props = JSONObject()
                .put("request", JSONObject().put("type", "string").put("description", "Copy the active IRIS_REQUEST_ID."))
                .put("skill", JSONObject().put("type", "string").put("enum", JSONArray(skillIds)))
                .put("command", JSONObject().put("type", "string").put("description", "The user's command in canonical wording, with all slots."))
            val function = JSONObject().put("name", "iris_skill").put("description", "Request exactly ONE enabled Iris phone function. Iris validates and performs it locally.")
                .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(listOf("request", "skill", "command"))))
            body.put("tools", JSONArray().put(JSONObject().put("type", "function").put("function", function))).put("tool_choice", "auto")
        }
        // Documented provider routing preference; "allow" is OpenRouter's default and is simply not sent.
        val routing=JSONObject()
        if (denyDataCollection) routing.put("data_collection", "deny")
        // OpenRouter SDK ProviderPreferences.max_price: USD/million tokens and per-request ceiling.
        if (freeOnly) routing.put("max_price",JSONObject().put("prompt","0").put("completion","0").put("request","0"))
        if (routing.length()>0) body.put("provider",routing)
        return body.toString()
    }

    /** @throws CloudException for provider errors, with a failure kind the user can act on */
    fun parseResponse(httpCode: Int, body: String, retryAfter: String? = null): OpenRouterResult {
        val json = try { JSONObject(body) } catch (_: Exception) { null }
        val error = json?.optJSONObject("error")
        if (httpCode !in 200..299 || (error != null && json.optJSONArray("choices") == null)) {
            val code = error?.optInt("code", httpCode) ?: httpCode
            throw CloudException(failureFor(code), retryAfter?.toIntOrNull()?.coerceIn(1, 3600))
        }
        val message = json?.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: throw CloudException(CloudFailure.FAILED)
        val call = message.optJSONArray("tool_calls")?.optJSONObject(0)?.optJSONObject("function")
        if (call != null) return OpenRouterResult.ToolCall(call.optString("name"), call.optString("arguments"))
        val text = message.optString("content").trim()
        if (text.isEmpty()) throw CloudException(CloudFailure.FAILED)
        return OpenRouterResult.Content(text)
    }

    fun failureFor(code: Int): CloudFailure = when (code) {
        401 -> CloudFailure.KEY
        402 -> CloudFailure.CREDITS
        403 -> CloudFailure.FORBIDDEN
        404 -> CloudFailure.NO_PROVIDER   // with data_collection=deny a model without a matching endpoint is not found
        408 -> CloudFailure.TIMEOUT
        429 -> CloudFailure.RATE
        502 -> CloudFailure.MODEL_DOWN
        503 -> CloudFailure.NO_PROVIDER
        else -> CloudFailure.FAILED
    }

    /**
     * Converts the model's answer into the strict Iris protocol string that LumoProtocol.parse validates.
     * The request id is ours (one stateless call, nothing to replay); only skill and command come from the model.
     * Plain text from a chat model is a normal conversational reply; the local claim guard still applies afterwards.
     */
    fun toProtocol(result: OpenRouterResult, request: String): String = when (result) {
        is OpenRouterResult.ToolCall -> {
            val args = try { JSONObject(result.arguments) } catch (_: Exception) { throw CloudException(CloudFailure.FAILED) }
            if (result.name != "iris_skill") throw CloudException(CloudFailure.FAILED)
            val skill = args.opt("skill") as? String; val command = args.opt("command") as? String
            if (skill == null || command == null) throw CloudException(CloudFailure.FAILED)
            JSONObject().put("request", request).put("type", "tool").put("skill", skill).put("command", command).toString()
        }
        is OpenRouterResult.Content -> {
            val t = result.text
            val fenced = t.startsWith("```")
            if (t.startsWith("{") || fenced) t else JSONObject().put("request", request).put("type", "reply").put("text", t.take(3900)).toString()
        }
    }

    /** Splits a planner prompt into stable rules (system message) and the per-request input (user message). */
    fun split(prompt: String): Pair<String, String> {
        val marker = "CURRENT_INPUT:\n"
        val at = prompt.lastIndexOf(marker)
        return if (at < 0) "" to prompt else prompt.substring(0, at).trim() to prompt.substring(at)
    }
}
