package org.stypox.dicio.iris.alarm

import java.time.*

object AlarmPlan {
    /** Refuse past, nonexistent and ambiguous civil times rather than shifting the requested date. */
    fun resolve(date: LocalDate, time: LocalTime, now: ZonedDateTime): Instant? {
        val local = LocalDateTime.of(date, time)
        val offsets = now.zone.rules.getValidOffsets(local)
        if (offsets.size != 1) return null
        return local.toInstant(offsets.single()).takeIf { it.isAfter(now.toInstant()) }
    }
}
