package app.iris.skills

import android.content.Context
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * How Iris writes times: 24-hour or 12-hour (AM/PM), whichever language you speak. Automatic follows the language
 * (German 24-hour, English 12-hour... no: English also follows the phone's own 24-hour switch).
 */
object ClockFormat {
    const val AUTO = "auto"; const val H24 = "24"; const val H12 = "12"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("iris-clock", Context.MODE_PRIVATE)
    fun mode(c: Context): String = prefs(c).getString("mode", AUTO) ?: AUTO
    fun setMode(c: Context, value: String) { prefs(c).edit().putString("mode", value).apply() }

    fun is24(c: Context, locale: Locale): Boolean = when (mode(c)) {
        H24 -> true
        H12 -> false
        else -> android.text.format.DateFormat.is24HourFormat(c)
    }

    fun formatter(c: Context, locale: Locale): DateTimeFormatter = formatter(is24(c, locale), locale)

    /** By the phone's own switch alone: the setting in Iris cannot be read before the phone was unlocked after a restart. */
    fun ofPhone(c: Context, locale: Locale): DateTimeFormatter = formatter(android.text.format.DateFormat.is24HourFormat(c), locale)

    private fun formatter(is24: Boolean, locale: Locale): DateTimeFormatter =
        if (is24) DateTimeFormatter.ofPattern("HH:mm", locale) else DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun format(c: Context, time: LocalTime, locale: Locale): String = formatter(c, locale).format(time)

    /** A spoken/written clock time: "14:30 Uhr" in German 24-hour, "2:30 PM" otherwise. */
    fun withSuffix(c: Context, time: LocalTime, locale: Locale): String {
        val t = format(c, time, locale)
        return if (is24(c, locale) && locale.language == "de") "$t Uhr" else t
    }
}
