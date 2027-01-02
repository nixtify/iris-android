package app.iris.usage

import org.json.JSONException
import org.json.JSONObject

/** The parts of a request, by the core's names (`usage.parts`). */
enum class Part(internal val id: String) {
    CHARACTER("character"), GUIDANCE("guidance"), MEMORY("memory"), HISTORY("history"), TOOLS("tools"), RESULTS("results"), OTHER("other")
}

/**
 * What the model was asked for and what it took, as the provider counted it. A number nobody named is null and never 0; [unknownRounds] are
 * the rounds without numbers, which are in none of the sums. [parts] are the core's estimate.
 */
data class Spent(
    val rounds: Int, val input: Long? = null, val output: Long? = null, val cached: Long? = null, val costUsd: Double? = null,
    val unknownRounds: Int = 0, val parts: Map<Part, Long> = emptyMap(),
) {
    companion object {
        /** `usage` of a result of the core; null when the model was not asked. */
        fun ofTurn(usage: JSONObject): Spent? {
            val rounds = usage.optInt("rounds")
            if (rounds <= 0) return null
            val parts = usage.optJSONObject("parts")
            return Spent(rounds, usage.count("input"), usage.count("output"), usage.count("cached"), usage.price("cost_usd"), usage.optInt("unknown_rounds"),
                Part.entries.associateWith { parts?.count(it.id) ?: 0 }.filterValues { it > 0 })
        }

        /**
         * One request the app sent itself, without the core's agent, from the provider's whole answer (JSON, or the events of a stream); null
         * when there was none. Read as the core reads it (`iris_agent::usage`): Venice names the price beside `usage`, and with a part paid in
         * DIEM the dollars alone would be too little. OpenRouter names it in `usage`, in credits of one dollar each.
         */
        fun ofAnswer(body: String?): Spent {
            val answer = body?.let(::withUsage)
            val usage = answer?.optJSONObject("usage")
            val input = usage?.count("prompt_tokens")
            val output = usage?.count("completion_tokens")
            if (input == null || output == null) return Spent(1, unknownRounds = 1)
            val cost = answer.optJSONObject("cost")
            val usd = if (cost == null) usage.price("cost") else cost.price("usd").takeUnless { (cost.price("diem") ?: 0.0) > 0 }
            return Spent(1, input, output, usage.optJSONObject("prompt_tokens_details")?.count("cached_tokens"), usd)
        }

        private fun withUsage(body: String): JSONObject? {
            fun read(text: String) = try { JSONObject(text).takeIf { it.optJSONObject("usage") != null } } catch (_: JSONException) { null }
            return read(body) ?: body.lineSequence().filter { it.startsWith("data:") && "\"usage\"" in it }.mapNotNull { read(it.removePrefix("data:")) }.lastOrNull()
        }

        private fun JSONObject.count(name: String): Long? = (opt(name) as? Number)?.toLong()?.takeIf { it >= 0 }
        private fun JSONObject.price(name: String): Double? = (opt(name) as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 }
    }
}

/**
 * What a model costs by its provider's list, in dollars for a million tokens. Dearer prices for very long requests are left out: they begin
 * at 200,000 tokens or more, and the core sends at most 128 KiB.
 */
data class ModelPrice(val input: Double, val output: Double, val cached: Double? = null) {
    /** The price of what is known of [spent]; null when no tokens are. Without a count or a price for cached tokens they cost the full price. */
    fun of(spent: Spent): Double? {
        val sent = spent.input ?: return null
        val received = spent.output ?: return null
        val kept = (spent.cached ?: 0).coerceAtMost(sent)
        return ((sent - kept) * input + kept * (cached ?: input) + received * output) / 1_000_000
    }
}
