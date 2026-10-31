package org.stypox.dicio.iris.agent

/**
 * Decides which part of a streamed model answer may already be spoken. Text before a tool call
 * ("Moment, ich schaue nach.") is fine; the tool call itself, partial tags and bare JSON are never
 * spoken.
 */
class StreamGate {
    private val all = StringBuilder()
    private var emitted = 0

    /** Appends [chunk] and returns newly speakable text. */
    fun push(chunk: String): String {
        all.append(chunk)
        val safeEnd = safeEnd(all)
        if (safeEnd <= emitted) return ""
        val out = all.substring(emitted, safeEnd)
        emitted = safeEnd
        return out
    }

    /** At the end, returns the remainder of plain text that was held back, if it is not a tool call. */
    fun finish(): String {
        val s = all.toString()
        if (s.contains("<tool_call>") || s.trimStart().startsWith("{")) return ""
        val out = s.substring(emitted.coerceAtMost(s.length))
        emitted = s.length
        return out
    }

    private fun safeEnd(s: CharSequence): Int {
        val text = s.toString()
        if (text.trimStart().startsWith("{") || text.trimStart().startsWith("`")) return 0
        val tag = "<tool_call>"
        val full = text.indexOf(tag)
        if (full >= 0) return full
        // hold back a trailing partial tag such as "<tool_c"
        val lt = text.lastIndexOf('<')
        if (lt >= 0 && tag.startsWith(text.substring(lt))) return lt
        // the model's own end markers are never spoken
        val marker = Regex("<\\|im_end\\|>|<end_of_turn>|<\\|endoftext\\|>").find(text)
        if (marker != null) return marker.range.first
        val pipe = text.lastIndexOf("<|")
        if (pipe >= 0 && text.length - pipe < 14) return pipe
        return text.length
    }
}
