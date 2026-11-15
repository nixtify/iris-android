package org.stypox.dicio.iris.nlu

import org.json.JSONObject
import java.time.LocalDate

enum class Period { NOW, DAY, MORNING, AFTERNOON, EVENING, NEXT_HOURS, WEEK }
data class DateSlot(val date: LocalDate, val period: Period = Period.DAY, val hours: Int? = null, val days: Int = 1)
data class DateExtraction(val slot: DateSlot?, val rest: String, val invalid: Boolean = false)

/** The day a sentence is about, with the part of the day (the core's `iris_nlu::date`). */
object DateExtractor {
    fun extract(text: String, today: LocalDate): DateExtraction = JSONObject(uniffi.iris_ffi.nluDate(text, today.toString())).let {
        DateExtraction(NluCore.slot(it.opt("slot")), it.getString("rest"), it.getBoolean("invalid"))
    }
}
