package app.iris.agent

import android.content.Context
import app.iris.skills.localized
import com.anisync.android.R
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Date, time and time zone for a model that only talks. A model with tools gets them from the core and can look at the clock itself. */
internal object CurrentTime {
    fun line(context: Context, lang: String, now: ZonedDateTime = ZonedDateTime.now()): String {
        val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
        val date = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        return context.localized(locale).getString(R.string.agent_now, date, now.format(DateTimeFormatter.ofPattern("HH:mm")), now.zone.id)
    }
}
