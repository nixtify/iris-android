package org.stypox.dicio.iris.agent

import org.json.JSONObject

/**
 * Base for runtimes that only complete raw text (MediaPipe, OpenAI-compatible APIs). The tools are
 * described in the prompt (Hermes/Qwen `<tool_call>` format) and parsed out of the answer, with
 * [StreamGate] keeping markup away from speech.
 */
abstract class TextProtocolBackend : LlmBackend {
    abstract val template: ChatTemplate

    /** Completes already formatted [messages] (system message first). Returns the full raw text. */
    protected abstract suspend fun rawGenerate(messages: List<ChatMessage>, onChunk: (String) -> Unit): String

    final override suspend fun generate(request: LlmRequest, onText: (String) -> Unit): LlmResponse {
        val wire = listOf(ChatMessage(Role.SYSTEM, PromptBuilder.system(request.persona, request.tools, request.now, request.facts))) +
            request.messages.map(::toWire)
        val gate = StreamGate()
        val raw = rawGenerate(wire) { chunk -> gate.push(chunk).let { if (it.isNotEmpty()) onText(it) } }
        gate.finish().let { if (it.isNotEmpty()) onText(it) }
        val parsed = ToolCallParser.parse(template.clean(raw))
        return LlmResponse(parsed.text, parsed.calls, parsed.malformed)
    }

    companion object {
        fun toWire(m: ChatMessage): ChatMessage = when (m.role) {
            Role.ASSISTANT -> ChatMessage(Role.ASSISTANT, m.content + m.toolCalls.joinToString("") { c ->
                "\n<tool_call>\n" + JSONObject().put("name", c.name).put("arguments", c.arguments) + "\n</tool_call>"
            })
            Role.TOOL -> ChatMessage(Role.TOOL, PromptBuilder.toolResponse(m.toolName ?: "tool", m.toolOk, m.content))
            else -> ChatMessage(m.role, m.content)
        }
    }
}
