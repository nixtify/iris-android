package org.stypox.dicio.iris.agent

enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

/**
 * One message of the conversation. Assistant messages may carry [toolCalls]; tool messages carry
 * the [toolName] and [toolOk] flag of the result in [content].
 */
data class ChatMessage(
    val role: Role,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolName: String? = null,
    val toolOk: Boolean = true,
)

/** Prompt formats of the supported model families; MediaPipe expects an already formatted prompt. */
enum class ChatTemplate(val stopMarkers: List<String>) {
    /** Qwen / ChatML with Hermes style tool calls. */
    CHATML(listOf("<|im_end|>", "<|endoftext|>")),

    /** Gemma has no system or tool role; those are folded into user turns. */
    GEMMA(listOf("<end_of_turn>")),

    /** Phi-4 mini. */
    PHI(listOf("<|end|>", "<|endoftext|>"));

    fun format(messages: List<ChatMessage>): String = when (this) {
        CHATML -> buildString {
            for (m in messages) {
                val role = when (m.role) {
                    Role.SYSTEM -> "system"
                    Role.USER, Role.TOOL -> "user"
                    Role.ASSISTANT -> "assistant"
                }
                append("<|im_start|>").append(role).append('\n').append(m.content).append("<|im_end|>\n")
            }
            append("<|im_start|>assistant\n")
        }
        PHI -> buildString {
            for (m in messages) {
                val role = when (m.role) { Role.SYSTEM -> "system"; Role.ASSISTANT -> "assistant"; else -> "user" }
                append("<|").append(role).append("|>").append(m.content).append("<|end|>")
            }
            append("<|assistant|>")
        }
        GEMMA -> buildString {
            val system = messages.filter { it.role == Role.SYSTEM }.joinToString("\n\n") { it.content }
            var systemPending = system.isNotBlank()
            for (m in messages) {
                if (m.role == Role.SYSTEM) continue
                val role = if (m.role == Role.ASSISTANT) "model" else "user"
                append("<start_of_turn>").append(role).append('\n')
                if (role == "user" && systemPending) { append(system).append("\n\n"); systemPending = false }
                append(m.content).append("<end_of_turn>\n")
            }
            append("<start_of_turn>model\n")
        }
    }

    /** Cuts the output at the first stop marker the runtime did not remove itself. */
    fun clean(output: String): String {
        var end = output.length
        for (marker in stopMarkers) {
            val i = output.indexOf(marker)
            if (i in 0 until end) end = i
        }
        return output.substring(0, end)
    }
}
