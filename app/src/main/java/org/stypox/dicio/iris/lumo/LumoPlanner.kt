package org.stypox.dicio.iris.lumo

/** At most one format repair, before ANY local action. Scope/replay failures are never retried. */
object LumoPlanner {
    suspend fun plan(input: String, language: String, capabilities: List<LumoCapability>, receipt: String?, nativeTools: Boolean = false, compact: Boolean = false, persona: String = "", currentInfo: Boolean = false, knowledge: Boolean = false, exchange: suspend (String, String) -> String): LumoReply {
        for (attempt in 0..1) {
            val request = java.util.UUID.randomUUID().toString()
            val reminder = if (attempt == 0) "" else "The previous response did not follow the data format. Stay the language engine of Iris; just return a JSON routing proposal or ask-slot. Iris, not you, performs device functions.\n"
            val payload = if (compact && attempt == 0) LumoProtocol.compact(input, request, language, capabilities, receipt, persona = persona, currentInfo = currentInfo) else LumoProtocol.prompt(input, request, language, capabilities, receipt, nativeTools = nativeTools && attempt == 0, persona = persona, currentInfo = currentInfo)
            val raw = exchange(reminder + payload, request)
            try {
                val reply = LumoProtocol.parse(raw, request, capabilities.map { it.id }.toSet())
                // A knowledge question was already judged by Iris: "search for kebab in Berlin" must not be refused as a phone command.
                if (reply is LumoReply.Text && (!knowledge && LumoClaims.requiresTool(input) || LumoClaims.unsupportedCompletion(reply.text))) throw LumoProtocolException("unverified_claim")
                return reply
            } catch (e: LumoProtocolException) {
                // The chat answered in plain prose instead of the data format. For a knowledge question that is a fine answer.
                if (knowledge && e.code in setOf("json_required", "invalid_json", "invalid_fence")) proseAnswer(raw)?.let { return LumoReply.Text(it) }
                if (attempt == 1 || e.code !in setOf("json_required", "invalid_json", "invalid_fence", "unverified_claim")) throw e
            }
        }
        throw LumoProtocolException("invalid_json")
    }

    private fun proseAnswer(raw: String): String? {
        val t = raw.trim().removePrefix("```").removeSuffix("```").trim()
        if (t.length < 2 || t.length > 4000 || t.startsWith("{") || t.any { it.code < 32 && it != '\n' && it != '\t' }) return null
        return t
    }
}
