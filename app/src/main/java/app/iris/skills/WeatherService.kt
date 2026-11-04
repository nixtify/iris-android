package app.iris.skills

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.weather.BreezyData
import org.stypox.dicio.iris.weather.BreezyPlace
import org.stypox.dicio.iris.weather.TemperatureScale
import org.stypox.dicio.iris.weather.WeatherForecast
import org.stypox.dicio.iris.weather.WeatherStore

/**
 * Weather from Breezy Weather. Iris has no weather network code, no location access and no key: Breezy Weather
 * (a separate app) shares its forecast with Iris through Android's weather broadcast, and Iris only reads what
 * it was sent. The connection is off until the user turns it on in Settings, Services.
 */
class WeatherService(private val context: Context) {
    data class Status(val enabled: Boolean, val places: List<String>, val receivedAtMillis: Long?)

    fun status(): Status {
        val prefs = WeatherStore.prefs(context)
        val received = prefs.getLong("received", 0L).takeIf { it > 0 }
        return Status(WeatherStore.enabled(context), WeatherStore.places(context).map { it.name }, received)
    }

    fun setEnabled(on: Boolean) = WeatherStore.setEnabled(context, on)

    fun defaultCity(): String = WeatherStore.prefs(context).getString("default-city", "").orEmpty()
    fun setDefaultCity(city: String) { WeatherStore.prefs(context).edit().putString("default-city", city.trim().take(120)).apply() }

    /** The city to use when the question names none: the saved default, or the only place Breezy shared. */
    fun fallbackCity(): String? = defaultCity().takeIf { it.isNotBlank() }
        ?: WeatherStore.places(context).singleOrNull()?.name

    /** The reply to a weather question, or the situation the persona words when something is missing. */
    fun answer(request: RoutedIntent, locale: Locale): String {
        val lang = if (locale.language == "de") "de" else "en"
        val pack = PersonaDefaults.pack(lang)
        fun say(s: Situation, slots: Map<String, String> = emptyMap()) = pack.render(s, slots).orEmpty()

        if (!WeatherStore.enabled(context)) return say(Situation.WEATHER_CONNECTION)
        val places: List<BreezyPlace> = WeatherStore.places(context)
        if (places.isEmpty()) return say(Situation.WEATHER_CONNECTION)
        val city = request.place ?: fallbackCity() ?: return say(Situation.ASK_PLACE)
        val place = BreezyData.match(places, city) ?: return say(Situation.WEATHER_CITY_MISSING, mapOf("city" to city))
        val scale = if (locale.country in FAHRENHEIT_COUNTRIES) TemperatureScale.FAHRENHEIT else TemperatureScale.CELSIUS
        val result = WeatherForecast.answer(place, request, ZonedDateTime.now(), ZoneId.systemDefault(), locale, scale)
        return say(result.situation, result.slots)
    }

    /** The forecast sentence, or null when there is no real forecast (not connected, no place, stale, missing period). */
    fun forecastText(request: RoutedIntent, locale: Locale): String? {
        if (!WeatherStore.enabled(context)) return null
        val places = WeatherStore.places(context)
        val city = request.place ?: fallbackCity() ?: return null
        val place = BreezyData.match(places, city) ?: return null
        val scale = if (locale.country in FAHRENHEIT_COUNTRIES) TemperatureScale.FAHRENHEIT else TemperatureScale.CELSIUS
        val result = WeatherForecast.answer(place, request, ZonedDateTime.now(), ZoneId.systemDefault(), locale, scale)
        if (result.situation != Situation.WEATHER_IMPORTED) return null
        return PersonaDefaults.pack(if (locale.language == "de") "de" else "en").render(result.situation, result.slots)
    }

    /** The weather as a card (kind, temperatures, rain chance) from the same Breezy data, or null when there is no real forecast. */
    fun card(request: RoutedIntent, locale: Locale): ChatCard.Weather? {
        if (!WeatherStore.enabled(context)) return null
        val en = locale.language != "de"
        val places = WeatherStore.places(context)
        val city = request.place ?: fallbackCity() ?: return null
        val place = BreezyData.match(places, city) ?: return null
        val zone = ZoneId.systemDefault()
        if (!BreezyData.fresh(place, java.time.Instant.now())) return null
        val fahrenheit = locale.country in FAHRENHEIT_COUNTRIES
        fun deg(kelvin: Double?): String? = kelvin?.let {
            val v = if (fahrenheit) (it - 273.15) * 1.8 + 32 else it - 273.15
            "${Math.round(v)}°"
        }
        val date = request.date?.date ?: LocalDate.now()
        val isNow = date == LocalDate.now() && (request.date?.period == null || request.date?.period == org.stypox.dicio.iris.nlu.Period.NOW)
        val day = BreezyData.day(place, date, zone)
        val code = if (isNow) place.condition ?: day?.condition else day?.condition
        val temp = if (isNow) deg(place.currentKelvin) else deg(day?.maxKelvin)
        temp ?: return null
        val periodLabel = when {
            isNow -> if (en) "Now" else "Jetzt"
            date == LocalDate.now() -> if (en) "Today" else "Heute"
            date == LocalDate.now().plusDays(1) -> if (en) "Tomorrow" else "Morgen"
            else -> date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
        }
        val low = deg(day?.minKelvin); val high = deg(day?.maxKelvin)
        return ChatCard.Weather(
            city = place.name,
            period = periodLabel,
            kind = kindOf(code),
            condition = BreezyData.condition(code, en).trimEnd('.'),
            temperature = temp,
            range = if (low != null && high != null) "$low / $high" else null,
            rainChance = day?.rain,
        )
    }

    /** The weather as a spoken sentence, worded freshly each time; the card shows the numbers. */
    fun spoken(c: ChatCard.Weather, en: Boolean): String {
        val cond = c.condition.replaceFirstChar { it.lowercase() }
        val now = c.period == "Now" || c.period == "Jetzt"
        val temp = c.temperature.removeSuffix("°") + (if (en) " degrees" else " Grad")
        val rain = c.rainChance
        val rainText = when {
            rain == null -> ""
            rain < 20 -> if (en) listOf(" No rain expected.", " It should stay dry.").random() else listOf(" Regen wird nicht erwartet.", " Es bleibt voraussichtlich trocken.").random()
            rain < 60 -> if (en) " There is a chance of rain." else " Es kann zwischendurch regnen."
            else -> if (en) " Rain is likely." else " Es wird wahrscheinlich regnen."
        }
        val main = if (en) {
            if (now) listOf("Right now it is $cond at about $temp.", "It is $cond, around $temp.").random()
            else listOf("${c.period} it will be $cond at about $temp.", "${c.period}: $cond, around $temp.").random()
        } else {
            if (now) listOf("Gerade ist es $cond bei etwa $temp.", "Aktuell $cond, ungefähr $temp.").random()
            else listOf("${c.period} wird es $cond bei etwa $temp.", "${c.period} $cond, um die $temp.").random()
        }
        return main + rainText
    }

    private fun kindOf(code: Int?): WeatherKind = when (code) {
        in 200..299 -> WeatherKind.STORM
        in 300..599 -> WeatherKind.RAIN
        in 600..699 -> WeatherKind.SNOW
        in 700..799 -> WeatherKind.FOG
        800, 801 -> WeatherKind.SUN
        else -> WeatherKind.CLOUD
    }

    private companion object {
        val FAHRENHEIT_COUNTRIES = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")
    }
}
