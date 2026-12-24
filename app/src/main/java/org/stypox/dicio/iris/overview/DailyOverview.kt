package org.stypox.dicio.iris.overview

import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** One data source of the overview: either real data or an honest reason why there is none. */
sealed interface Source<out T> {
    data class Data<T>(val value: T) : Source<T>
    /** The source could not be read (missing permission, no provider, error). This is never "empty". */
    data class Unavailable(val hint: String? = null) : Source<Nothing>
}

/** [begin] and [end] in epoch milliseconds, where the calendar was asked for them. */
data class OverviewEvent(val title: String, val timeText: String?, val allDay: Boolean, val begin: Long? = null, val end: Long? = null)

/** Builds the factual part of a daily overview from real data. Pure; the persona only frames it. */
object DailyOverview {
    fun dateText(day: LocalDate, locale: Locale): String = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))

    fun compose(
        en: Boolean,
        events: Source<List<OverviewEvent>>,
        nextAlarm: Source<ZonedDateTime?>,
        weather: Source<String>,
        notifications: Source<Int>?,
        locale: Locale,
        maxEvents: Int = 8,
    ): String {
        val parts = ArrayList<String>()
        val missing = ArrayList<String>()
        when (events) {
            is Source.Data -> parts += if (events.value.isEmpty())
                (if (en) "No appointments are reported in your visible calendars. That does not guarantee free time." else "In deinen eingeblendeten Kalendern sind keine Termine gemeldet. Das ist keine Zusicherung freier Zeit.")
            else {
                val shown = events.value.take(maxEvents).joinToString("; ") { e ->
                    val title = e.title.ifBlank { if (en) "Untitled" else "Ohne Titel" }
                    when {
                        e.allDay -> "$title (${if (en) "all day" else "ganztägig"})"
                        e.timeText != null -> "$title ${if (en) "at" else "um"} ${e.timeText}"
                        else -> title
                    }
                }
                val more = if (events.value.size > maxEvents) (if (en) " and ${events.value.size - maxEvents} more" else " und ${events.value.size - maxEvents} weitere") else ""
                (if (en) "Appointments: " else "Termine: ") + shown + more + "."
            }
            is Source.Unavailable -> parts += (if (en) "I cannot read your calendar" else "Ich kann deinen Kalender nicht lesen") + (events.hint?.let { " ($it)" } ?: "") + "."
        }
        when (nextAlarm) {
            is Source.Data -> parts += nextAlarm.value?.let {
                (if (en) "Next alarm: " else "Nächster Wecker: ") + it.format(DateTimeFormatter.ofPattern("EEEE, HH:mm", locale)) + (if (en) "." else " Uhr.")
            } ?: (if (en) "Android reports no next alarm." else "Android meldet keinen nächsten Wecker.")
            is Source.Unavailable -> missing += if (en) "alarm" else "Wecker"
        }
        when (weather) {
            is Source.Data -> parts += weather.value
            is Source.Unavailable -> missing += if (en) "weather" else "Wetter"
        }
        when (notifications) {
            is Source.Data -> if (notifications.value > 0) parts += if (en) "${notifications.value} notification${if (notifications.value == 1) "" else "s"} waiting." else "${notifications.value} ${if (notifications.value == 1) "Benachrichtigung wartet" else "Benachrichtigungen warten"}."
            is Source.Unavailable -> missing += if (en) "notifications" else "Benachrichtigungen"
            null -> Unit
        }
        if (missing.isNotEmpty()) parts += (if (en) "Not available: " else "Nicht verfügbar: ") + missing.joinToString(", ") + "."
        return parts.joinToString(" ")
    }
}
