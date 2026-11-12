package org.stypox.dicio.iris.lumo

import org.json.JSONObject

/** Only non-personal provider capabilities cross from the website into the native settings. */
data class LumoWebState(
    val ready: Boolean = false,
    val model: String = "",
    val responseMode: String = "",
    val guest: Boolean = false,
    val modelSelection: Boolean = false,
    val responseSelection: Boolean = false,
    val aperture: Boolean = false,
    val maxAvailability: String = "unknown",
    /** The web client exposes a web-search switch. Whether Proton grants it to this account is Proton's decision. */
    val search: Boolean = false,
) {
    fun permits(kind: String, value: String): Boolean = when (kind) {
        "model" -> ready && modelSelection && when (value) {
            "lumo-lite" -> true
            "lumo-max" -> maxAvailability == "available"
            "apertus-15" -> aperture
            else -> false
        }
        "response" -> ready && responseSelection && value in setOf("fast", "thinking")
        else -> false
    }

    fun confirms(kind: String, value: String): Boolean = ready && when (kind) {
        "model" -> model == value
        "response" -> responseMode == value
        else -> false
    }

    companion object {
        fun from(value: JSONObject) = LumoWebState(
            ready = value.optString("status") == "ready",
            model = value.optString("model").takeIf { it in setOf("lumo-lite", "lumo-max", "apertus-15", "lumo-preview") }.orEmpty(),
            responseMode = value.optString("responseMode").takeIf { it in setOf("fast", "thinking") }.orEmpty(),
            guest = value.optBoolean("guest"), modelSelection = value.optBoolean("modelSelection"),
            responseSelection = value.optBoolean("responseSelection"), aperture = value.optBoolean("aperture"),
            search = value.optBoolean("webSearch"),
            maxAvailability = value.optString("maxAvailability").takeIf { it in setOf("available", "unavailable_high_load", "unavailable_limit_reached") } ?: "unknown",
        )
    }
}
