package org.stypox.dicio.iris.overview

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** [begin] and [end] in epoch milliseconds, where the calendar was asked for them. */
data class OverviewEvent(val title: String, val timeText: String?, val allDay: Boolean, val begin: Long? = null, val end: Long? = null)

object DailyOverview {
    fun dateText(day: LocalDate, locale: Locale): String = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
}
