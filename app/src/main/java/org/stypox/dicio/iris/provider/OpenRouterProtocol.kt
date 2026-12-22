package org.stypox.dicio.iris.provider

import org.json.JSONArray
import org.json.JSONObject

/** Failure kinds the user can act on; mapped to spoken texts in the evaluator. */
enum class CloudFailure(val code: String) {
    KEY("or_key"), CREDITS("or_credits"), FORBIDDEN("or_forbidden"), TIMEOUT("timeout"), RATE("or_rate"),
    MODEL_DOWN("or_model_down"), NO_PROVIDER("or_no_provider"), NO_MODEL("or_no_model"), SETUP("or_setup"), SECURITY("ai_security"),
    /** There is an answer, but nothing in it can be shown or read out. */
    UNREADABLE("unreadable"),
    FAILED("failed"),
}

class CloudException(val failure: CloudFailure, val retryAfterSeconds: Int? = null) : Exception(failure.code)

/** Pure request/response handling for OpenRouter chat completions (OpenAI-compatible). No networking, no secrets. */
object OpenRouterProtocol {
    const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    const val MODELS_ENDPOINT = "https://openrouter.ai/api/v1/models"
    const val MAX_HISTORY_CHARS = 6_000

    data class Message(val role: String, val content: String)

    /** @param denyDataCollection ask OpenRouter to route only to providers that do not collect/train on prompts */
    fun requestBody(model: String, system: String, history: List<Message>, user: String, denyDataCollection: Boolean): String {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.takeLast(8).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content.take(1500))) }
        messages.put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.4).put("max_tokens", 700)
        // Documented provider routing preference; "allow" is OpenRouter's default and is simply not sent.
        if (denyDataCollection) body.put("provider", JSONObject().put("data_collection", "deny"))
        return body.toString()
    }

    /** The text of the answer. @throws CloudException for provider errors, with a failure kind the user can act on */
    fun parseResponse(httpCode: Int, body: String, retryAfter: String? = null): String {
        val json = try { JSONObject(body) } catch (_: Exception) { null }
        val error = json?.optJSONObject("error")
        if (httpCode !in 200..299 || (error != null && json.optJSONArray("choices") == null)) {
            val code = error?.optInt("code", httpCode) ?: httpCode
            throw CloudException(failureFor(code), retryAfter?.toIntOrNull()?.coerceIn(1, 3600))
        }
        val message = json?.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: throw CloudException(CloudFailure.FAILED)
        val text = message.optString("content").trim()
        if (text.isEmpty()) throw CloudException(CloudFailure.FAILED)
        return text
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
}
