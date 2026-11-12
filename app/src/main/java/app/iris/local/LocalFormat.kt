package app.iris.local

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How entries are worded on cards, in the list and in answers: one place, so all three say the same. */
object LocalFormat {
    /** "today, 18:00", "tomorrow, 08:00", "Fri, 08:00", "12 Nov, 08:00"; the year only when it is not this one. */
    fun whenLabel(dueAt: Long, zone: String, locale: Locale, now: ZonedDateTime = ZonedDateTime.now(), timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)): String {
        val at = Instant.ofEpochMilli(dueAt).atZone(runCatching { ZoneId.of(zone) }.getOrDefault(now.zone))
        val de = locale.language == "de"
        val days = ChronoUnit.DAYS.between(now.withZoneSameInstant(at.zone).toLocalDate(), at.toLocalDate())
        val day = when {
            days == 0L -> if (de) "heute" else "today"
            days == 1L -> if (de) "morgen" else "tomorrow"
            days == -1L -> if (de) "gestern" else "yesterday"
            days in 2..6 -> at.format(DateTimeFormatter.ofPattern("EEEE", locale))
            at.year == now.year -> at.format(DateTimeFormatter.ofPattern(if (de) "d. MMM" else "d MMM", locale))
            else -> at.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        }
        return "$day, ${at.format(timeFormatter)}"
    }

    fun repeatLabel(repeat: String, de: Boolean): String = when (repeat) {
        "daily" -> if (de) "täglich" else "daily"
        "weekdays" -> if (de) "werktags" else "weekdays"
        "weekly" -> if (de) "wöchentlich" else "weekly"
        else -> if (repeat.startsWith("days:")) repeat.removePrefix("days:").split(',').mapNotNull(String::toIntOrNull).filter { it in 1..7 }.joinToString(", ") {
            java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, if (de) Locale.GERMAN else Locale.ENGLISH)
        } else ""
    }

    /** A running clock: "04:12", from an hour on "1:04:12". */
    fun clock(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    /** A length the way it is said: "5 Minuten", "1 Stunde 10 Minuten", "30 seconds". */
    fun duration(seconds: Long, de: Boolean): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600; val m = s / 60 % 60; val sec = s % 60
        fun unit(n: Long, oneDe: String, manyDe: String, oneEn: String, manyEn: String) = "$n " + if (de) (if (n == 1L) oneDe else manyDe) else (if (n == 1L) oneEn else manyEn)
        return listOfNotNull(
            if (h > 0) unit(h, "Stunde", "Stunden", "hour", "hours") else null,
            if (m > 0) unit(m, "Minute", "Minuten", "minute", "minutes") else null,
            if (sec > 0 || s == 0L) unit(sec, "Sekunde", "Sekunden", "second", "seconds") else null,
        ).joinToString(" ")
    }
}
