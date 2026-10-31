package org.stypox.dicio.iris.agent

import org.json.JSONObject

/** A tool invocation proposed by the language model. Nothing here is trusted until validated. */
data class ToolCall(val name: String, val arguments: JSONObject)

/** Model output split into free text (to speak) and proposed tool calls. */
data class ParsedOutput(val text: String, val calls: List<ToolCall>, val malformed: Boolean)

/**
 * Parses Hermes/Qwen style `<tool_call>{"name":..,"arguments":{..}}</tool_call>` blocks.
 * A bare JSON object with `name` and `arguments` is accepted as a fallback because small models
 * regularly forget the tags. Everything that cannot be parsed is reported as [malformed]
 * instead of being executed or spoken.
 */
object ToolCallParser {
    private val block = Regex("<tool_call>(.*?)(?:</tool_call>|$)", setOf(RegexOption.DOT_MATCHES_ALL))
    private val stray = Regex("</?tool_call>|<\\|im_(?:start|end)\\|>|<end_of_turn>|<start_of_turn>")

    fun parse(raw: String): ParsedOutput {
        val calls = ArrayList<ToolCall>()
        var malformed = false
        var text = raw
        if (raw.contains("<tool_call>")) {
            for (m in block.findAll(raw)) {
                val call = parseCall(m.groupValues[1].trim())
                if (call != null) calls.add(call) else malformed = true
            }
            text = block.replace(raw, "")
        } else {
            val trimmed = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                val call = parseCall(trimmed)
                if (call != null) { calls.add(call); text = "" }
            }
        }
        return ParsedOutput(stray.replace(text, "").trim(), calls, malformed)
    }

    private fun parseCall(json: String): ToolCall? = try {
        val o = JSONObject(json)
        val name = o.optString("name", "")
        val args = o.optJSONObject("arguments") ?: o.optJSONObject("parameters") ?: JSONObject()
        if (name.isBlank()) null else ToolCall(name.trim(), args)
    } catch (_: Exception) {
        null
    }
}
