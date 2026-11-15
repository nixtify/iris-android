package org.stypox.dicio.iris.nlu

import org.json.JSONObject
import java.time.LocalTime

data class TimeExtraction(val time: LocalTime?, val rest: String, val invalid: Boolean = false, val ambiguous: Boolean = false)

/** A clock time in a sentence, the rest without it, impossible or twice-named times (the core's `iris_nlu::time`). */
object TimeExtractor {
    fun extract(text: String): TimeExtraction = JSONObject(uniffi.iris_ffi.nluTime(text)).let {
        TimeExtraction(NluCore.time(it.opt("time")), it.getString("rest"), it.getBoolean("invalid"), it.getBoolean("ambiguous"))
    }
}
