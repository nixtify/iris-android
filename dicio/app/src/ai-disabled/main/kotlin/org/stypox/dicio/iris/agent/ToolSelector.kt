package org.stypox.dicio.iris.agent

/**
 * Chooses the tools offered to the model for one request: tools whose trigger words occur in the
 * text, tools used in the previous turn (follow-ups like "und in Berlin?") and tools hinted by the
 * classic Dicio matcher. Offering all tools made a 1.5B model fail (see docs/LLM_TEST_REPORT.md).
 */
object ToolSelector {
    const val MAX_TOOLS = 6

    fun select(registry: ToolRegistry, userText: String, recent: Set<String>, hinted: Set<String>): List<Tool> {
        val text = userText.lowercase()
        val picked = LinkedHashMap<String, Tool>()
        for (t in registry.all) if (t.matches(text)) picked[t.name] = t
        for (n in hinted) registry.find(n)?.let { picked.putIfAbsent(n, it) }
        // follow-up only when the sentence is short and nothing else matched
        if (picked.isEmpty() && text.split(' ').size <= 6) {
            for (n in recent) registry.find(n)?.let { picked.putIfAbsent(n, it) }
        }
        return picked.values.take(MAX_TOOLS)
    }
}
