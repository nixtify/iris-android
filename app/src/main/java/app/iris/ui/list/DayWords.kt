package app.iris.ui.list

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.iris.skills.ClockFormat
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Days in words as long as those are short, in the language of [context]: "Heute", "Gestern", "Montag", "17. Dezember", and with the
 * year when that is not the one of [today]. [clock] writes the times. A new day needs
 * new ones.
 */
class DayWords(private val context: Context, private val today: LocalDate, private val clock: DateTimeFormatter) {
    /** Where a weekday is clear without a date: "Montag" in a list of notes was the last one, in a list of tasks it is the next. */
    enum class Weekdays(internal val days: LongRange) { Past(-6L..-2L), Ahead(2L..6L) }

    private val locale: Locale = context.resources.configuration.locales[0]

    /** [inside] a sentence "heute" is written small. */
    fun say(date: LocalDate, weekdays: Weekdays, time: LocalTime? = null, inside: Boolean = false): String {
        val away = ChronoUnit.DAYS.between(today, date)
        val word = when (away) { -1L -> R.string.day_yesterday; 0L -> R.string.day_today; 1L -> R.string.day_tomorrow; else -> null }
        val day = when {
            word != null -> context.getString(word).let { if (inside) it.replaceFirstChar { c -> c.lowercase(locale) } else it }
            away in weekdays.days -> written(date, "EEEE")
            else -> written(date, context.getString(if (date.year == today.year) R.string.day_date else R.string.day_date_year))
        }
        return if (time == null) day else context.getString(R.string.day_time, day, time.format(clock))
    }

    /** For what happened: today with its [time], every other day without. */
    fun sayPast(date: LocalDate, time: LocalTime): String = say(date, Weekdays.Past, time.takeIf { date == today })

    private fun written(date: LocalDate, pattern: String) = date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/** The words of today, whenever [returns] or the language changes. */
@Composable
fun rememberDayWords(returns: Int): DayWords {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(returns, locale) { DayWords(context, LocalDate.now(), ClockFormat.formatter(context, locale)) }
}
