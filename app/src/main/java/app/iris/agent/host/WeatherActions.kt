package app.iris.agent.host

import android.content.Context
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.capabilities.weather.data
import app.iris.skills.WeatherService
import java.time.LocalDate
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

/** The weather of a place. */
internal class WeatherActions(context: Context) {
    private val weather = WeatherService(context)

    val actions: Map<String, HostAction> = mapOf(
        "weather.show" to { weatherOn(it.date("date"), it.text("place")) },
        "weather.forecast" to { weatherDays(it.text("place"), it.int("days", 7)) },
        "weather.hourly" to { weatherHours(it.int("hours", 12)) },
    )

    private fun question(day: LocalDate?, place: String?) = RoutedIntent(IntentKind.WEATHER, day?.let { DateSlot(it) }, place)

    private fun HostTurn.weatherOn(day: LocalDate?, place: String?): JSONObject {
        val card = weather.card(question(day, place), locale) ?: return noWeather(day, place)
        show(card)
        return card.data(day ?: LocalDate.now()).put("ok", true)
    }

    private fun HostTurn.weatherDays(place: String?, days: Int): JSONObject {
        val forecast = weather.forecast(place, days, locale) ?: return noWeather(null, place)
        show(weather.week(question(null, place), "week", locale).card)
        return success().put("place", forecast.place).put("unit", forecast.unit).put("days", forecast.days.json {
            JSONObject().put("date", it.date.toString()).put("condition", it.condition).known("low", it.low).known("high", it.high).known("rain_chance", it.rain)
        })
    }

    private fun HostTurn.weatherHours(hours: Int): JSONObject {
        // the chart needs two points; the model gets as many hours as it asked for
        val card = weather.hourly(locale, hours.coerceIn(2, 24)) ?: return noWeather(null, null)
        show(card)
        return success().put("place", card.city).put("unit", card.unit).put("hours", card.points.take(hours).json {
            JSONObject().put("time", it.hour).put("temperature", it.temperature).put("condition", it.kind.name.lowercase(Locale.ROOT)).known("rain_chance", it.rain)
        })
    }

    /** Why there is no weather, in the words of the local answer (not connected, no place, unknown city, data too old). */
    private fun HostTurn.noWeather(day: LocalDate?, place: String?): JSONObject =
        failure(if (weather.unknownPlace(place)) "not_found" else "unavailable", weather.answer(question(day, place), locale))
}
