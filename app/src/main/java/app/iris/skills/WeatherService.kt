package app.iris.skills

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.weather.BreezyData
import org.stypox.dicio.iris.weather.BreezyPlace
import org.stypox.dicio.iris.weather.TemperatureScale
import org.stypox.dicio.iris.weather.WeatherForecast
import org.stypox.dicio.iris.weather.WeatherStore

/**
 * Weather from Breezy Weather. Iris has no weather network code, no location access and no key: Breezy Weather
 * (a separate app) shares its forecast with Iris through Android's weather broadcast, and Iris only reads what
 * it was sent. The connection is off until the user turns it on in Settings, Skills.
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
        fun deg(kelvin: Double?) = degrees(kelvin, locale)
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

    /**
     * Today for the overview: the day's forecast with the temperature there is now. Without one it is the day's lowest and highest,
     * never one of the two alone, which would read like the temperature outside.
     */
    fun today(locale: Locale): ChatCard.Weather? {
        val card = card(RoutedIntent(IntentKind.WEATHER, DateSlot(LocalDate.now(), Period.DAY)), locale)
            ?: card(RoutedIntent(IntentKind.WEATHER, DateSlot(LocalDate.now(), Period.NOW)), locale) ?: return null
        val place = BreezyData.match(WeatherStore.places(context), card.city) ?: return null
        val now = degrees(temperatureNow(place, Instant.now()), locale)
        val measured = degrees(place.currentKelvin, locale)
        return when {
            now != null -> card.copy(temperature = now)
            card.range != null -> card.copy(temperature = card.range, range = null, temperatureIsRange = true)
            // An old measurement only where nothing else was sent.
            else -> measured?.let { card.copy(temperature = it) }
        }
    }

    /** What Breezy measured, for an hour; after that its forecast for the current hour. Null when that was not sent. */
    internal fun temperatureNow(place: BreezyPlace, now: Instant): Double? {
        val measured = place.currentKelvin
        if (measured != null && now.epochSecond - place.timestamp < HOUR) return measured
        return place.hourly.lastOrNull { it.kelvin != null && now.epochSecond - it.timestamp in 0 until HOUR }?.kelvin
    }

    private fun degrees(kelvin: Double?, locale: Locale): String? = kelvin?.let {
        "${Math.round(if (locale.country in FAHRENHEIT_COUNTRIES) (it - 273.15) * 1.8 + 32 else it - 273.15)}°"
    }

    /** Why the overview has no weather although the user turned the connection on; null when it is fine (or switched off on purpose). */
    enum class Notice { NO_DATA, NO_PLACE, CITY_MISSING, STALE }

    fun notice(): Notice? {
        if (!WeatherStore.enabled(context)) return null
        val places = WeatherStore.places(context)
        if (places.isEmpty()) return Notice.NO_DATA
        val city = fallbackCity() ?: return Notice.NO_PLACE
        val place = BreezyData.match(places, city) ?: return Notice.CITY_MISSING
        return if (BreezyData.fresh(place, Instant.now())) null else Notice.STALE
    }

    /**
     * The next [hours] hours from Breezy's hourly rows: only timestamps that were sent, starting with the current hour. Hours
     * inside the covered span that are missing are counted, not filled. Null with fewer than two real points.
     */
    fun hourly(locale: Locale, hours: Int = 12, now: ZonedDateTime = ZonedDateTime.now()): ChatCard.WeatherHourly? {
        if (!WeatherStore.enabled(context)) return null
        val place = (fallbackCity() ?: return null).let { BreezyData.match(WeatherStore.places(context), it) } ?: return null
        if (!BreezyData.fresh(place, now.toInstant())) return null
        return hourlyCard(place, locale, hours, now)
    }

    internal fun hourlyCard(place: BreezyPlace, locale: Locale, hours: Int, now: ZonedDateTime): ChatCard.WeatherHourly? {
        val zone = now.zone
        val first = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val last = first.plusHours(hours.toLong())
        val fahrenheit = locale.country in FAHRENHEIT_COUNTRIES
        val rows = place.hourly.filter { it.kelvin != null && it.timestamp >= first.toEpochSecond() && it.timestamp < last.toEpochSecond() }
            .distinctBy { it.timestamp }.sortedBy { it.timestamp }
        if (rows.size < 2) return null
        val clock = java.time.format.DateTimeFormatter.ofPattern("HH:mm", locale)
        val points = rows.map { h ->
            val c = h.kelvin!! - 273.15
            val v = Math.round(if (fahrenheit) c * 1.8 + 32 else c).toInt()
            val at = Instant.ofEpochSecond(h.timestamp).atZone(zone).toLocalDateTime()
            ChatCard.WeatherHourly.Point(((h.timestamp - rows.first().timestamp) / 3600).toInt(), at.format(clock), v, "$v°", kindOf(h.condition), h.rain, at)
        }
        val spanHours = ((rows.last().timestamp - rows.first().timestamp) / 3600).toInt() + 1
        return ChatCard.WeatherHourly(place.name, points, (spanHours - rows.size).coerceAtLeast(0), if (fahrenheit) "°F" else "°C")
    }

    /** The daily forecast as numbers in [unit]; what Breezy did not send stays null. */
    data class Forecast(val place: String, val unit: String, val days: List<Day>) {
        data class Day(val date: LocalDate, val condition: String, val low: Int?, val high: Int?, val rain: Int?)
    }

    /** The coming [days] days from today for [city] (or the usual place), or null when there is no real forecast ([answer] says why). */
    fun forecast(city: String?, days: Int, locale: Locale): Forecast? {
        if (!WeatherStore.enabled(context)) return null
        val place = BreezyData.match(WeatherStore.places(context), city ?: fallbackCity() ?: return null) ?: return null
        if (!BreezyData.fresh(place, Instant.now())) return null
        val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        val fahrenheit = locale.country in FAHRENHEIT_COUNTRIES
        fun degrees(kelvin: Double?): Int? = kelvin?.let { Math.round(if (fahrenheit) (it - 273.15) * 1.8 + 32 else it - 273.15).toInt() }
        // a daily row carries no date of its own; its sunrise tells the day
        val rows = place.days.mapNotNull { d -> d.sunrise?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() to d } }
            .distinctBy { it.first }.sortedBy { it.first }.filter { !it.first.isBefore(today) }.take(days)
        if (rows.isEmpty()) return null
        return Forecast(place.name, if (fahrenheit) "°F" else "°C", rows.map { (date, d) ->
            Forecast.Day(date, BreezyData.condition(d.condition, locale.language != "de").trimEnd('.'), degrees(d.minKelvin), degrees(d.maxKelvin), d.rain)
        })
    }

    /** Whether [city] was named and Breezy Weather shares no such place. */
    fun unknownPlace(city: String?): Boolean =
        city != null && WeatherStore.enabled(context) && WeatherStore.places(context).let { it.isNotEmpty() && BreezyData.match(it, city) == null }

    data class WeekAnswer(val text: String, val card: ChatCard.WeatherWeek?, val days: List<org.stypox.dicio.iris.dialog.Entity>, val ok: Boolean = true)

    /**
     * Several days at once: the week overview, the next rainy / sunny day, all rainy / sunny days. [mode]: week, next_rain, next_sun, rain_days, sun_days (the network's head "wx").
     * Only what Breezy Weather reported is used; days without a real sunrise stamp are skipped (the daily rows carry no date of their own).
     */
    fun week(request: RoutedIntent, mode: String, locale: Locale): WeekAnswer {
        val en = locale.language != "de"
        fun fail(t: String) = WeekAnswer(t, null, emptyList(), false)
        if (!WeatherStore.enabled(context)) return fail(PersonaDefaults.pack(if (en) "en" else "de").render(Situation.WEATHER_CONNECTION, emptyMap()).orEmpty())
        val places = WeatherStore.places(context)
        val city = request.place ?: fallbackCity() ?: return fail(PersonaDefaults.pack(if (en) "en" else "de").render(Situation.ASK_PLACE, emptyMap()).orEmpty())
        val place = BreezyData.match(places, city) ?: return fail(PersonaDefaults.pack(if (en) "en" else "de").render(Situation.WEATHER_CITY_MISSING, mapOf("city" to city)).orEmpty())
        if (!BreezyData.fresh(place, java.time.Instant.now())) return fail(if (en) "The weather data from Breezy Weather is out of date. Open Breezy Weather once to refresh it." else "Die Wetterdaten von Breezy Weather sind veraltet. Öffne Breezy Weather einmal, damit sie sich aktualisieren.")
        val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        val fahrenheit = locale.country in FAHRENHEIT_COUNTRIES
        fun deg(kelvin: Double?): String? = kelvin?.let { val v = if (fahrenheit) (it - 273.15) * 1.8 + 32 else it - 273.15; "${Math.round(v)}°" }
        val start = request.date?.date?.takeIf { !it.isBefore(today) } ?: today
        val all = place.days.mapNotNull { d -> d.sunrise?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() to d } }.distinctBy { it.first }.sortedBy { it.first }.filter { !it.first.isBefore(start) }
        if (all.isEmpty()) return fail(if (en) "I have no daily forecast for ${place.name} from then on." else "Ab dann habe ich keine Tagesvorhersage für ${place.name}.")
        fun isRain(d: org.stypox.dicio.iris.weather.BreezyDay) = d.condition in 300..599 || (d.rain ?: 0) >= 50
        fun isSun(d: org.stypox.dicio.iris.weather.BreezyDay) = (d.condition == 800 || d.condition == 801) && (d.rain ?: 0) < 30
        fun dayName(d: LocalDate) = when (d) {
            today -> if (en) "today" else "heute"; today.plusDays(1) -> if (en) "tomorrow" else "morgen"; today.plusDays(2) -> if (en) "the day after tomorrow" else "übermorgen"
            else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
        }
        fun shortName(d: LocalDate) = when (d) { today -> if (en) "Today" else "Heute"; today.plusDays(1) -> if (en) "Tomorrow" else "Morgen"; else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, locale) + " " + d.dayOfMonth + "." }
        val shown = if (mode == "week") all.take(7) else all.take(10)
        val matcher: (org.stypox.dicio.iris.weather.BreezyDay) -> Boolean = when (mode) { "next_rain", "rain_days" -> ::isRain; "next_sun", "sun_days" -> ::isSun; else -> { _ -> false } }
        val hits = shown.filter { matcher(it.second) }
        fun list(ds: List<Pair<LocalDate, org.stypox.dicio.iris.weather.BreezyDay>>) = ds.joinToString(", ") { dayName(it.first) + (it.second.rain?.let { r -> " ($r %)" } ?: "") }
        val title = when (mode) {
            "next_rain", "rain_days" -> if (en) "Rainy days" else "Regentage"; "next_sun", "sun_days" -> if (en) "Sunny days" else "Sonnentage"
            else -> if (en) "The coming days" else "Die nächsten Tage"
        }
        val text = when (mode) {
            "next_rain" -> hits.firstOrNull()?.let { (d, v) -> if (en) "The next rain comes ${dayName(d)}${v.rain?.let { " ($it % chance)" }.orEmpty()}." else "Der nächste Regen kommt ${dayName(d)}${v.rain?.let { " ($it % Wahrscheinlichkeit)" }.orEmpty()}." }
                ?: (if (en) "I see no rain in the next ${shown.size} days." else "In den nächsten ${shown.size} Tagen sehe ich keinen Regen.")
            "next_sun" -> hits.firstOrNull()?.let { (d, v) -> if (en) "The next sunny day is ${dayName(d)}${deg(v.maxKelvin)?.let { ", up to $it" }.orEmpty()}." else "Der nächste sonnige Tag ist ${dayName(d)}${deg(v.maxKelvin)?.let { ", bis $it" }.orEmpty()}." }
                ?: (if (en) "I see no really sunny day in the next ${shown.size} days." else "In den nächsten ${shown.size} Tagen sehe ich keinen richtig sonnigen Tag.")
            "rain_days" -> if (hits.isEmpty()) (if (en) "No rainy day in the next ${shown.size} days." else "In den nächsten ${shown.size} Tagen regnet es nicht.") else (if (en) "Rain is likely on: " else "Regen ist wahrscheinlich: ") + list(hits) + "."
            "sun_days" -> if (hits.isEmpty()) (if (en) "No really sunny day in the next ${shown.size} days." else "In den nächsten ${shown.size} Tagen gibt es keinen richtig sonnigen Tag.") else (if (en) "Sunny: " else "Sonnig: ") + list(hits) + "."
            else -> {
                val rainy = shown.filter { isRain(it.second) }; val sunny = shown.filter { isSun(it.second) }
                val warm = shown.filter { it.second.maxKelvin != null }.maxByOrNull { it.second.maxKelvin!! }
                (if (en) "${place.name}, the next ${shown.size} days. " else "${place.name}, die nächsten ${shown.size} Tage. ") +
                    (if (rainy.isEmpty()) (if (en) "No rain expected. " else "Kein Regen erwartet. ") else (if (en) "Rain likely on: " else "Regen wahrscheinlich: ") + list(rainy) + ". ") +
                    (if (sunny.isNotEmpty()) (if (en) "Sunny: " else "Sonnig: ") + sunny.joinToString(", ") { dayName(it.first) } + ". " else "") +
                    (warm?.let { (d, v) -> if (en) "Warmest ${dayName(d)}, ${deg(v.maxKelvin)}." else "Am wärmsten ${dayName(d)}, ${deg(v.maxKelvin)}." } ?: "")
            }
        }.trim()
        val hitDates = hits.map { it.first }.toSet()
        val firstOnly = if (mode == "next_rain" || mode == "next_sun") hits.firstOrNull()?.first else null
        val card = ChatCard.WeatherWeek(place.name, title, shown.map { (d, v) ->
            ChatCard.WeatherWeek.Day(shortName(d), kindOf(v.condition), deg(v.maxKelvin), deg(v.minKelvin), v.rain, if (firstOnly != null) d == firstOnly else d in hitDates)
        })
        val entities = shown.map { (d, v) -> org.stypox.dicio.iris.dialog.Entity("weatherday", dayName(d), mapOf("high" to deg(v.maxKelvin).orEmpty(), "low" to deg(v.minKelvin).orEmpty(), "rain" to (v.rain?.toString().orEmpty()), "condition" to BreezyData.condition(v.condition, en).trimEnd('.'))) }
        return WeekAnswer(text, card, entities)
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
        const val HOUR = 3600L
        val FAHRENHEIT_COUNTRIES = setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")
    }
}
