package org.stypox.dicio.iris.nlu

import org.json.JSONObject

data class PlaceExtraction(val place: String?, val needsClarification: Boolean = false)

/** The place of a weather question, from its clause (the core's `iris_nlu::place`). */
object PlaceExtractor {
    /** Short place replies. */
    fun extract(withoutDateAndTime: String): String? = resolve(withoutDateAndTime).place

    fun resolve(withoutDateAndTime: String): PlaceExtraction = JSONObject(uniffi.iris_ffi.nluPlace(withoutDateAndTime)).let {
        PlaceExtraction(NluCore.str(it, "place"), it.getBoolean("needs_clarification"))
    }
}
