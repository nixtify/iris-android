package org.stypox.dicio.iris.agent

import java.time.ZonedDateTime

/** Everything a backend needs for one model call. [messages] ends with a USER or TOOL message. */
data class LlmRequest(
    val persona: Persona,
    val now: ZonedDateTime,
    val tools: List<Tool>,
    val messages: List<ChatMessage>,
    /** Short results of recent tool calls, offered as context for follow-up questions. */
    val facts: String? = null,
)

data class LlmResponse(val text: String, val toolCalls: List<ToolCall>, val malformed: Boolean = false)

/**
 * A text generator. Implementations: LiteRT-LM (native tool calling, Gemma), MediaPipe (text
 * protocol, Qwen) and an optional OpenAI compatible cloud endpoint.
 */
interface LlmBackend {
    /** Human readable id for the log, e.g. "lokal: Gemma 4 E2B (GPU)". Shown so cloud use is transparent. */
    val label: String

    /** True if text leaves the device when this backend is used. */
    val isCloud: Boolean

    /**
     * Generates the next assistant message. [onText] receives speakable text incrementally (never
     * tool-call markup). Must stop on coroutine cancellation.
     */
    /** Loads the model into memory ahead of the first request (cold start of a 2.6 GB model takes ~40 s on the Pixel 9). */
    suspend fun warmUp() {}

    suspend fun generate(request: LlmRequest, onText: (String) -> Unit): LlmResponse
}
