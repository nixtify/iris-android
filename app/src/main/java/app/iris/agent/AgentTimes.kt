package app.iris.agent

import android.content.Context
import app.iris.skills.ClockFormat
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Days and times as the core writes them, in words. What cannot be read is shown as it came. [strings]: the resources of [locale]. */
internal class AgentTimes(private val context: Context, private val strings: Context, private val locale: Locale) {
    fun day(raw: String): String {
        val day = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return raw
        return when (day) {
            LocalDate.now() -> strings.getString(R.string.agent_today)
            LocalDate.now().plusDays(1) -> strings.getString(R.string.agent_tomorrow)
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(day)
        }
    }

    fun time(raw: String): String = runCatching { LocalTime.parse(raw) }.getOrNull()?.let { ClockFormat.format(context, it, locale) } ?: raw

    /** `YYYY-MM-DDTHH:MM` as the core writes it. */
    fun moment(raw: String): String =
        if ('T' in raw) strings.getString(R.string.agent_moment, day(raw.substringBefore('T')), time(raw.substringAfter('T'))) else raw

    /** When an alarm rings, inside a sentence: "um 07:00", "morgen um 07:00", "am Freitag um 07:00". */
    fun ringsAt(raw: String): String {
        val at = time(raw.substringAfter('T'))
        val date = runCatching { LocalDate.parse(raw.substringBefore('T')) }.getOrNull() ?: return strings.getString(R.string.agent_at_time, raw)
        return when (LocalDate.now().until(date, ChronoUnit.DAYS)) {
            0L -> strings.getString(R.string.agent_at_time, at)
            1L -> strings.getString(R.string.agent_moment, strings.getString(R.string.agent_tomorrow), at)
            in 2L..6L -> strings.getString(R.string.agent_moment_on, date.dayOfWeek.getDisplayName(TextStyle.FULL, locale), at)
            else -> strings.getString(R.string.agent_moment_on, day("$date"), at)
        }
    }
}
