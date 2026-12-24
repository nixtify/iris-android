package app.iris.skills

import app.iris.assistant.ChatCard
import org.stypox.dicio.iris.overview.OverviewEvent

/** A day at a glance for the card of the overview: weather, appointments, next alarm. Each part may be missing. */
data class Glance(
    val date: String,
    val weather: ChatCard.Weather?,
    /** null when the calendar cannot be read; empty when there is simply nothing today. */
    val events: List<OverviewEvent>?,
    val nextAlarm: String?,
    /** Why there is no weather although the connection is on (stale, no place, nothing received); null when fine or switched off. */
    val weatherNotice: WeatherService.Notice? = null,
    val hourly: ChatCard.WeatherHourly? = null,
)
