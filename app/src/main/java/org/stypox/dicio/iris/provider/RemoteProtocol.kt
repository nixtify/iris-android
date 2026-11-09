package org.stypox.dicio.iris.provider

import org.json.JSONArray
import org.json.JSONObject

/** Text-only adapters for Kai's remote APIs. No Kai agent, tools, UI, local engine or credential handling. */
object RemoteProtocol {
    data class Model(val id: String, val name: String)
    fun headers(service: CloudService, key: String?): Map<String,String> = when (service.wire) {
        Wire.ANTHROPIC -> mapOf("x-api-key" to key.orEmpty(), "anthropic-version" to "2023-06-01")
        Wire.GEMINI -> mapOf("x-goog-api-key" to key.orEmpty())
        Wire.OPENAI -> if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
    }
    fun responses(model: String): Boolean {
        val match=Regex("^gpt-(\\d+)(?:\\.(\\d+))?").find(model.substringAfterLast('/').lowercase()) ?: return false
        val major=match.groupValues[1].toIntOrNull() ?: return false
        return major>5 || major==5 && (match.groupValues[2].toIntOrNull() ?: 0)>=6
    }
    fun endpoint(service: CloudService, model: String): String {
        require(model.isNotBlank() && model.length<=200 && model.none { it.isISOControl() })
        return when {
            service.wire==Wire.GEMINI -> {
                require(Regex("[A-Za-z0-9_.-]+").matches(model.removePrefix("models/")))
                service.chat+model.removePrefix("models/")+":generateContent"
            }
            service.id==CloudProviderId.OPEN_AI && responses(model) -> "https://api.openai.com/v1/responses"
            else -> service.chat
        }
    }
    fun body(service: CloudService, model: String, system: String, history: List<OpenRouterProtocol.Message>, user: String): String {
        val turns=history.takeLast(8).dropWhile { it.role!="user" }.map { OpenRouterProtocol.Message(it.role,it.content.take(1500)) }+OpenRouterProtocol.Message("user",user)
        return when {
            service.wire==Wire.ANTHROPIC -> JSONObject().put("model",model).put("system",system).put("max_tokens",4096)
                .put("messages",JSONArray(turns.map { JSONObject().put("role",it.role).put("content",it.content) })).toString()
            service.wire==Wire.GEMINI -> JSONObject().put("systemInstruction",JSONObject().put("parts",JSONArray().put(JSONObject().put("text",system))))
                .put("contents",JSONArray(turns.map { JSONObject().put("role",if(it.role=="assistant") "model" else "user").put("parts",JSONArray().put(JSONObject().put("text",it.content))) }))
                .put("generationConfig",JSONObject().put("maxOutputTokens",4096)).toString()
            service.id==CloudProviderId.OPEN_AI && responses(model) -> JSONObject().put("model",model).put("instructions",system)
                .put("input",JSONArray(turns.map { JSONObject().put("role",it.role).put("content",it.content) })).put("max_output_tokens",4096).toString()
            else -> JSONObject().put("model",model).put("messages",JSONArray().put(JSONObject().put("role","system").put("content",system)).apply {
                turns.forEach { put(JSONObject().put("role",it.role).put("content",it.content)) }
            }).put(if(service.id==CloudProviderId.OPEN_AI && Regex("^(?:gpt-5|o[134])").containsMatchIn(model)) "max_completion_tokens" else "max_tokens",4096).toString()
        }
    }
    fun parse(service: CloudService, code: Int, body: String, retryAfter: String?=null): OpenRouterResult {
        if(code !in 200..299) throw CloudException(OpenRouterProtocol.failureFor(code),retryAfter?.toIntOrNull()?.coerceIn(1,3600))
        val json=try { JSONObject(body) } catch (_:Exception) { throw CloudException(CloudFailure.FAILED) }
        if(json.optJSONObject("error")!=null || json.optString("type")=="error") throw CloudException(CloudFailure.FAILED)
        val text=when(service.wire) {
            Wire.ANTHROPIC -> json.optJSONArray("content")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.takeIf { b -> b.optString("type")=="text" }?.optString("text") }.joinToString("\n") }
            Wire.GEMINI -> json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.let { a ->
                (0 until a.length()).mapNotNull { a.optJSONObject(it)?.takeUnless { b -> b.optBoolean("thought") }?.optString("text")?.takeIf(String::isNotBlank) }.joinToString("\n") }
            Wire.OPENAI -> if(json.has("output")) json.optJSONArray("output")?.let { a -> (0 until a.length()).flatMap { i ->
                val blocks=a.optJSONObject(i)?.takeIf { it.optString("type")=="message" }?.optJSONArray("content")
                if(blocks==null) emptyList() else (0 until blocks.length()).mapNotNull { j -> blocks.optJSONObject(j)?.takeIf { it.optString("type")=="output_text" }?.optString("text") }
            }.joinToString("\n") } else return OpenRouterProtocol.parseResponse(code,body,retryAfter)
        }
        if(text.isNullOrBlank() || text.length>100_000) throw CloudException(CloudFailure.FAILED)
        return OpenRouterResult.Content(text)
    }
    fun models(service: CloudService, raw: String): List<Model> {
        val root=try { org.json.JSONTokener(raw).nextValue() } catch (_:Exception) { throw CloudException(CloudFailure.FAILED) }
        val data=when(root) { is JSONArray -> root; is JSONObject -> root.optJSONArray(if(service.wire==Wire.GEMINI) "models" else "data"); else -> null } ?: throw CloudException(CloudFailure.FAILED)
        return (0 until data.length()).mapNotNull { i ->
            val o=data.optJSONObject(i) ?: return@mapNotNull null
            val id=o.optString(if(service.wire==Wire.GEMINI) "name" else "id").removePrefix("models/")
            if(id.isBlank() || id.length>200 || id.any { it.isISOControl() }) return@mapNotNull null
            if(service.id==CloudProviderId.OPEN_AI && Regex("^(?:dall-e|whisper|tts-|text-embedding|omni-moderation|gpt-image|sora)").containsMatchIn(id)) return@mapNotNull null
            if(service.id==CloudProviderId.GROQ && o.has("active") && !o.optBoolean("active")) return@mapNotNull null
            if(service.id==CloudProviderId.TOGETHER && o.optString("type") !in setOf("chat","")) return@mapNotNull null
            if(service.wire==Wire.GEMINI && o.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).none { a.optString(it)=="generateContent" } }==true) return@mapNotNull null
            Model(id,o.optString("display_name",o.optString("displayName",o.optString("name",id))).take(150))
        }.distinctBy { it.id }.sortedBy { it.name.lowercase() }.take(1000)
    }
}
