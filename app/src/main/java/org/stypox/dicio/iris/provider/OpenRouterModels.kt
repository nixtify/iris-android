package org.stypox.dicio.iris.provider

import org.json.JSONObject

/**
 * One model from OpenRouter's public list (GET /api/v1/models). Prices are USD per token, delivered as strings.
 * Nothing here is promised: which models are free, and which support tool calling, changes on OpenRouter's side.
 */
data class OpenRouterModel(
    val id: String,
    val name: String,
    val contextLength: Int?,
    val promptPrice: String,
    val completionPrice: String,
    val tools: Boolean,
) {
    /** Free means both token prices are exactly zero. A ":free" suffix alone is not trusted. */
    val free: Boolean get() = isZero(promptPrice) && isZero(completionPrice)

    /** Short German label for the picker, e.g. "kostenlos · 262k Kontext · Werkzeuge" . */
    fun label(): String = buildString {
        append(if (free) "kostenlos" else "kostenpflichtig")
        contextLength?.let { append(" · ").append(if (it >= 1000) "${it / 1000}k" else "$it").append(" Kontext") }
        append(if (tools) " · Werkzeug-Aufrufe" else " · nur Text-Protokoll")
    }

    /** USD per one million input / output tokens, as plain text for the paid-model warning. */
    fun perMillion(): String = "${perMillion(promptPrice)} / ${perMillion(completionPrice)} USD pro 1 Mio. Tokens (Eingabe / Ausgabe)"

    private fun isZero(price: String) = price.toBigDecimalOrNull()?.signum() == 0
    private fun perMillion(price: String) = price.toBigDecimalOrNull()?.multiply(java.math.BigDecimal(1_000_000))?.stripTrailingZeros()?.toPlainString() ?: "?"
}

object OpenRouterCatalog {
    const val MIN_CONTEXT = 8_000

    /** Text-output chat models only. Free models first, then by name; unusable or malformed entries are skipped. */
    fun parse(json: String): List<OpenRouterModel> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        val out = ArrayList<OpenRouterModel>()
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val id = o.optString("id").takeIf { it.isNotBlank() && it.length <= 200 && it.none { c -> c.isISOControl() } } ?: continue
            val pricing = o.optJSONObject("pricing") ?: continue
            val prompt = pricing.optString("prompt"); val completion = pricing.optString("completion")
            if (prompt.toBigDecimalOrNull() == null || completion.toBigDecimalOrNull() == null) continue // negative/meta pricing is not a normal model
            if (prompt.toBigDecimal().signum() < 0 || completion.toBigDecimal().signum() < 0) continue
            val outputs = o.optJSONObject("architecture")?.optJSONArray("output_modalities")
            val textOut = outputs == null || (0 until outputs.length()).any { outputs.optString(it) == "text" }
            if (!textOut) continue
            val params = o.optJSONArray("supported_parameters")
            val tools = params != null && (0 until params.length()).any { params.optString(it) == "tools" }
            val ctx = if (o.isNull("context_length")) null else o.optInt("context_length", -1).takeIf { it > 0 }
            out.add(OpenRouterModel(id, o.optString("name", id).ifBlank { id }.take(120), ctx, prompt, completion, tools))
        }
        return out.sortedWith(compareByDescending<OpenRouterModel> { it.free }.thenBy { it.name.lowercase() })
    }

    /** Free models are offered by default; paid ones only when the user explicitly allowed paying. No silent switching. */
    fun selectable(models: List<OpenRouterModel>, allowPaid: Boolean): List<OpenRouterModel> =
        models.filter { (it.free || allowPaid) && (it.contextLength == null || it.contextLength >= MIN_CONTEXT) }
}
