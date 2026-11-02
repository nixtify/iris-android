package org.stypox.dicio.iris.calendar

import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.DurationExtractor
import org.stypox.dicio.iris.nlu.TimeExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import java.time.LocalDate
import java.time.LocalTime

/** Kept separate from the title, so words like Morgen in a title cannot alter the appointment date. */
data class CalendarDraft(val title: String? = null, val date: LocalDate? = null, val time: LocalTime? = null,
    val minutes: Long = 60, val invalid: Boolean = false) {
    companion object {
        fun parse(raw: String, today: LocalDate): CalendarDraft {
            val marker=Regex("(?i)\\b(?:mit(?: dem)? (?:namen|titel)|namens|called|named|titled|with(?: the)? title)\\s+(.+)$").find(raw)
            val title=marker?.groupValues?.get(1)?.trim()?.trim('"','„','“')?.takeIf { it.isNotBlank() && it.length <= 120 }
            val body=Normalizer.normalize(if(marker==null)raw else raw.substring(0,marker.range.first))
            val date=DateExtractor.extract(body,today)
            val time=TimeExtractor.extract(date.rest)
            val duration=DurationExtractor.extract(date.rest)
            val explicitDuration=Regex("\\b(?:minuten?|minutes?|stunden?|hours?)\\b").containsMatchIn(date.rest)
            val minutes=duration?.toMinutes() ?: 60
            return CalendarDraft(title,date.slot?.date,time.time,minutes,
                date.invalid || time.invalid || time.ambiguous || minutes !in 1..1440 || (explicitDuration && duration==null) || (marker!=null && title==null))
        }
    }
}
