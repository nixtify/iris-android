package org.stypox.dicio.iris.alarm

import java.time.*

/** Public AlarmClock intents have no one-shot date field. Never substitute weekly repetition. */
object ClockPlan {
    fun nextOccurrence(time: LocalTime, now: ZonedDateTime): ZonedDateTime? {
        var date=now.toLocalDate()
        var instant=AlarmPlan.resolve(date,time,now)
        if(instant==null && date.atTime(time)<=now.toLocalDateTime()) { date=date.plusDays(1);instant=AlarmPlan.resolve(date,time,now) }
        return instant?.atZone(now.zone)
    }
    fun supported(date: LocalDate?, time: LocalTime, now: ZonedDateTime): Boolean =
        nextOccurrence(time,now)?.let { date==null || it.toLocalDate()==date } == true
}
