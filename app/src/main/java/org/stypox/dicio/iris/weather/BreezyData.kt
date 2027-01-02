package org.stypox.dicio.iris.weather

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.*
import java.util.Locale
import java.util.zip.GZIPInputStream

data class BreezyDay(val sunrise: Long?, val minKelvin: Double?, val maxKelvin: Double?, val condition: Int?, val rain: Int?)
data class BreezyHour(val timestamp: Long, val kelvin: Double?, val condition: Int?, val rain: Int?)
data class BreezyPlace(val name: String, val timestamp: Long, val currentKelvin: Double?, val condition: Int?, val text: String?, val days: List<BreezyDay>, val hourly: List<BreezyHour> = emptyList())

/** Interoperability with Breezy Weather's Gadgetbridge broadcast. No HTTP client or geocoder. */
object BreezyData {
    const val ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER"
    const val MAX_JSON_BYTES = 2 * 1024 * 1024
    const val MAX_HOURLY = 192
    fun decompress(bytes: ByteArray): String {
        require(bytes.size <= 1024 * 1024)
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer); if (n < 0) break
                require(out.size() + n <= MAX_JSON_BYTES) { "Weather payload too large" }
                out.write(buffer, 0, n)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
    fun parse(raw: String): List<BreezyPlace> {
        require(raw.toByteArray().size <= MAX_JSON_BYTES)
        val locations = if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONArray().put(JSONObject(raw))
        fun JSONObject.number(key: String) = (opt(key) as? Number)?.toDouble()?.takeIf { it.isFinite() }
        fun JSONObject.temperature(key: String) = number(key)?.takeIf { it in 173.0..343.0 }
        fun JSONObject.epoch(key: String) = number(key)?.takeIf { it in 1.0..4102444800.0 && it % 1.0 == 0.0 }?.toLong()
        fun JSONObject.integer(key: String) = number(key)?.takeIf { it in 0.0..10000.0 && it % 1.0 == 0.0 }?.toInt()
        fun JSONObject.rain() = integer("precipProbability")?.takeIf { it in 0..100 }
        fun JSONObject.day(min: String, max: String) = BreezyDay(epoch("sunRise"), temperature(min), temperature(max), integer("conditionCode"), rain())
        return (0 until minOf(locations.length(), 20)).mapNotNull { index ->
            val o = locations.optJSONObject(index) ?: return@mapNotNull null
            val name = o.optString("location").trim().take(120)
            val timestamp = o.epoch("timestamp")
            if (name.isBlank() || name.any { it.isISOControl() } || timestamp == null) return@mapNotNull null
            val currentDay = o.day("todayMinTemp", "todayMaxTemp").copy(condition = o.integer("currentConditionCode"))
            val forecast = o.optJSONArray("forecasts")
            val days = listOf(currentDay) + (0 until minOf(forecast?.length() ?: 0, 32)).mapNotNull { forecast?.optJSONObject(it)?.day("minTemp", "maxTemp") }
            val hourlyJson=o.optJSONArray("hourly")
            val hourly=(0 until minOf(hourlyJson?.length() ?: 0,MAX_HOURLY)).mapNotNull { row ->
                val item=hourlyJson?.optJSONObject(row) ?: return@mapNotNull null
                val epoch=item.epoch("timestamp") ?: return@mapNotNull null
                BreezyHour(epoch,item.temperature("temp"),item.integer("conditionCode"),item.rain())
            }
            BreezyPlace(name, timestamp, o.temperature("currentTemp"), o.integer("currentConditionCode"), o.optString("currentCondition").takeIf { it.isNotBlank() }?.take(160), days, hourly)
        }
    }
    fun condition(code: Int?, en: Boolean): String = when (code) {
        in 200..299 -> if (en) "Thunderstorms." else "Gewitter."
        in 300..399 -> if (en) "Drizzle." else "Nieselregen."
        in 500..599 -> if (en) "Rain." else "Regen."
        in 600..699 -> if (en) "Snow or sleet." else "Schnee oder Schneeregen."
        741 -> if (en) "Fog." else "Nebel."
        721 -> if (en) "Haze." else "Dunst."
        771 -> if (en) "Wind." else "Wind."
        800 -> if (en) "Clear skies." else "Klar."
        in 801..804 -> if (en) "Cloudy." else "Bewölkt."
        else -> if (en) "No weather condition provided." else "Kein Wetterzustand übermittelt."
    }
    /** The one of [places] that [city] names, also with the end of its sentence ("Linz."). */
    fun match(places: List<BreezyPlace>, city: String): BreezyPlace? = city.trim().let { said ->
        named(places, said) ?: said.trimEnd('.', '!', '?', ',', ' ').takeIf { it != said && it.isNotEmpty() }?.let { named(places, it) }
    }
    private fun named(places: List<BreezyPlace>, city: String): BreezyPlace? {
        val wanted = city.lowercase(Locale.ROOT)
        val exact = places.filter { it.name.lowercase(Locale.ROOT) == wanted }
        if (exact.size == 1) return exact.single()
        val qualified = places.filter { it.name.lowercase(Locale.ROOT).startsWith("$wanted,") || it.name.lowercase(Locale.ROOT).startsWith("$wanted (") }
        return qualified.singleOrNull()
    }
    fun fresh(place: BreezyPlace, now: Instant): Boolean = Duration.between(Instant.ofEpochSecond(place.timestamp), now).seconds in -600..21600
    /** Daily rows have no date field. Only use a real sunrise timestamp; never assume array index = tomorrow. */
    fun day(place: BreezyPlace, date: LocalDate, zone: ZoneId): BreezyDay? = place.days.singleOrNull { row -> row.sunrise?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() == date } == true }
}
