package org.stypox.dicio.iris.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.agent.ChatMessage
import org.stypox.dicio.iris.agent.ChatTemplate
import org.stypox.dicio.iris.agent.TextProtocolBackend
import org.stypox.dicio.iris.agent.Role
import java.util.concurrent.TimeUnit

/**
 * OPTIONAL cloud backend for any OpenAI compatible `/chat/completions` endpoint. It is never used
 * unless the user enables it in the settings; the chat shows the host whenever text left the device.
 * The tool protocol is the same text protocol as locally, so the same validation applies.
 */
class OpenAiCompatBackend(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    private val client: OkHttpClient = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build(),
) : TextProtocolBackend() {
    override val label get() = "Cloud: ${java.net.URI(baseUrl).host ?: baseUrl} ($model)"
    override val isCloud = true
    override val template = ChatTemplate.CHATML

    override suspend fun rawGenerate(messages: List<ChatMessage>, onChunk: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("model", model).put("stream", true).put("temperature", 0.4)
                .put("messages", JSONArray(messages.map {
                    JSONObject().put("role", when (it.role) {
                        Role.SYSTEM -> "system"; Role.ASSISTANT -> "assistant"; else -> "user"
                    }).put("content", it.content)
                })).toString()
            val request = Request.Builder().url(baseUrl.trimEnd('/') + "/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            val call = client.newCall(request)
            val out = StringBuilder()
            // blocking IO is not interrupted by coroutine cancellation, so cancel the HTTP call itself
            val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
            job?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
            try {
                call.execute().use { resp ->
                    check(resp.isSuccessful) { "Cloud-Anbieter antwortete mit HTTP ${resp.code}" }
                    val source = resp.body!!.source()
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val delta = JSONObject(data).optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("delta")?.optString("content", "") ?: ""
                        if (delta.isNotEmpty()) { out.append(delta); onChunk(delta) }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                call.cancel(); throw e
            }
            out.toString()
        }
}
