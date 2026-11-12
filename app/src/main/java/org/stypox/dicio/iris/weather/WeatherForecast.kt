package org.stypox.dicio.iris.weather

import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.nlu.WeatherAdvice
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class TemperatureScale { CELSIUS, FAHRENHEIT, KELVIN }
data class ForecastReply(val situation: Situation, val slots: Map<String, String>)

/** Pure selection/rendering boundary; supplied clocks and cached data make real responses testable. */
object WeatherForecast {
    fun answer(place: BreezyPlace, request: RoutedIntent, now: ZonedDateTime, zone: ZoneId,
               locale: Locale, scale: TemperatureScale): ForecastReply {
        val en = locale.language == "en"
        val date = request.date?.date ?: now.toLocalDate()
        val period = request.date?.period ?: Period.NOW
        val base = when (date) {
            now.toLocalDate() -> if (en) "today" else "heute"
            now.toLocalDate().plusDays(1) -> if (en) "tomorrow" else "morgen"
            else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        }
        val name = when (period) {
            Period.MORNING -> if (en) "morning" else "Vormittag"
            Period.AFTERNOON -> if (en) "afternoon" else "Nachmittag"
            Period.EVENING -> if (en) "evening" else "Abend"
            Period.WEEK -> if (en) "week starting" else "Woche ab"
            else -> ""
        }
        var label = if (name.isEmpty()) base else "$base $name"
        request.time?.let { label = "$label ${if (en) "at" else "um"} ${it.format(DateTimeFormatter.ofPattern("HH:mm"))}" }
        fun missing() = ForecastReply(Situation.WEATHER_PERIOD_MISSING,mapOf("city" to place.name,"period" to label))
        if (!BreezyData.fresh(place,now.toInstant())) return ForecastReply(Situation.WEATHER_STALE,mapOf("city" to place.name))
        // Several days: one daily line per day that Breezy actually delivered; missing days are named, never filled in.
        val spanDays = if (period == Period.WEEK) 7 else (request.date?.days ?: 1)
        if (spanDays > 1 && request.time == null && period in setOf(Period.DAY, Period.WEEK)) {
            fun value2(k: Double): Int = when (scale) { TemperatureScale.CELSIUS -> (k-273.15).roundToInt(); TemperatureScale.FAHRENHEIT -> ((k-273.15)*1.8+32).roundToInt(); TemperatureScale.KELVIN -> k.roundToInt() }
            val unit2 = when (scale) { TemperatureScale.CELSIUS -> if (en) "degrees Celsius" else "Grad Celsius"; TemperatureScale.FAHRENHEIT -> if (en) "degrees Fahrenheit" else "Grad Fahrenheit"; TemperatureScale.KELVIN -> "Kelvin" }
            fun dayName(d: LocalDate) = when (d) { now.toLocalDate() -> if (en) "today" else "heute"; now.toLocalDate().plusDays(1) -> if (en) "tomorrow" else "morgen"; else -> d.format(DateTimeFormatter.ofPattern("EEEE", locale)) }
            val lines = ArrayList<String>(); val absent = ArrayList<String>(); val mins = ArrayList<Double>(); val maxs = ArrayList<Double>()
            for (offset in 0 until spanDays.coerceAtMost(16)) {
                val d = date.plusDays(offset.toLong())
                val row = BreezyData.day(place, d, zone)
                val lo = row?.minKelvin; val hi = row?.maxKelvin
                if (row == null || lo == null || hi == null || !lo.isFinite() || !hi.isFinite() || lo > hi) { absent += dayName(d); continue }
                mins += lo; maxs += hi
                val temp = if (value2(lo) == value2(hi)) "${value2(lo)}" else "${value2(lo)} ${if (en) "to" else "bis"} ${value2(hi)}"
                lines += "${dayName(d)}: $temp $unit2" + (BreezyData.condition(row.condition, en).takeIf { it.isNotBlank() }?.let { ", $it" } ?: "") +
                    (row.rain?.let { if (en) ", rain probability $it percent" else ", Regenwahrscheinlichkeit $it Prozent" } ?: "")
            }
            if (lines.isEmpty()) return missing()
            val range = "${dayName(date)} ${if (en) "to" else "bis"} ${dayName(date.plusDays((spanDays.coerceAtMost(16) - 1).toLong()))}"
            val missingNote = if (absent.isEmpty()) "" else (if (en) " No data was shared for: ${absent.joinToString(", ")}." else " Für ${absent.joinToString(", ")} wurden keine Daten geteilt.")
            return ForecastReply(Situation.WEATHER_IMPORTED, mapOf("city" to place.name, "period" to range,
                "temperature" to "${value2(mins.min())} ${if (en) "to" else "bis"} ${value2(maxs.max())} $unit2", "condition" to lines.joinToString("; ") + ".", "advice" to missingNote))
        }
        // Contradictory slots must not silently collapse to a different, answerable period.
        if (period == Period.NOW && date != now.toLocalDate()) return missing()
        request.time?.let { time ->
            val allowed = when (period) {
                Period.DAY -> true
                Period.MORNING -> time.hour in 6..11
                Period.AFTERNOON -> time.hour in 12..17
                Period.EVENING -> time.hour in 18..23
                else -> false
            }
            if (!allowed) return missing()
        }
        fun value(k: Double): Int = when (scale) {
            TemperatureScale.CELSIUS -> (k-273.15).roundToInt()
            TemperatureScale.FAHRENHEIT -> ((k-273.15)*1.8+32).roundToInt()
            TemperatureScale.KELVIN -> k.roundToInt()
        }
        val unit = when (scale) {
            TemperatureScale.CELSIUS -> if (en) "degrees Celsius" else "Grad Celsius"
            TemperatureScale.FAHRENHEIT -> if (en) "degrees Fahrenheit" else "Grad Fahrenheit"
            TemperatureScale.KELVIN -> "Kelvin"
        }
        fun summary(min: Double,max: Double,codes: List<Int?>,rain: List<Int?>,hourly: Boolean): ForecastReply {
            if (!min.isFinite() || !max.isFinite() || min > max) return missing()
            val maxRain = rain.filterNotNull().maxOrNull()
            val rainComplete = rain.isNotEmpty() && rain.all { it != null }
            val advice = buildList {
                if (WeatherAdvice.JACKET in request.advice) add(if (min-273.15 < 15) {
                    if (en) "A jacket is advisable." else "Eine Jacke ist sinnvoll."
                } else { if (en) "A jacket is probably not necessary." else "Eine Jacke ist voraussichtlich nicht nötig." })
                if (WeatherAdvice.UMBRELLA in request.advice) add(when {
                    maxRain != null && maxRain >= 40 -> if (en) "An umbrella is advisable." else "Ein Schirm ist sinnvoll."
                    !rainComplete -> if (en) "Rain probabilities are incomplete; umbrella advice is uncertain." else "Die Regenwahrscheinlichkeiten sind unvollständig; eine Schirmempfehlung ist unsicher."
                    else -> if (en) "The reported rain probability is low." else "Die gemeldete Regenwahrscheinlichkeit ist niedrig."
                })
                if (maxRain != null) add(if (hourly) {
                    if (en) "Highest reported hourly rain probability: $maxRain percent." else "Höchste gemeldete stündliche Regenwahrscheinlichkeit: $maxRain Prozent."
                } else { if (en) "Reported rain probability: $maxRain percent." else "Gemeldete Regenwahrscheinlichkeit: $maxRain Prozent." })
                if (!rainComplete && WeatherAdvice.UMBRELLA !in request.advice)
                    add(if (en) "Rain probabilities are incomplete." else "Die Regenwahrscheinlichkeiten sind unvollständig.")
            }.joinToString(" ")
            return ForecastReply(Situation.WEATHER_IMPORTED,mapOf(
                "city" to place.name,"period" to label,
                "temperature" to if (value(min) == value(max)) "${value(min)} $unit" else "${value(min)} ${if (en) "to" else "bis"} ${value(max)} $unit",
                "condition" to codes.map { BreezyData.condition(it,en) }.distinct().joinToString(" "),"advice" to advice))
        }
        if (period == Period.NOW && request.time == null && request.advice.isEmpty()) {
            label = if (en) "current" else "aktuell"
            val temp = place.currentKelvin ?: return missing()
            return summary(temp,temp,listOf(place.condition),emptyList(),false).let {
                // The current-temperature payload carries no current-hour rain probability.
                it.copy(slots=it.slots + ("advice" to ""))
            }
        }
        if (period == Period.DAY && request.time == null) {
            val day=BreezyData.day(place,date,zone) ?: return missing()
            return summary(day.minKelvin ?: return missing(),day.maxKelvin ?: return missing(),listOf(day.condition),listOf(day.rain),false)
        }
        // Every requested timestamp must be present exactly once; gaps and duplicates are not interpolated.
        val index = place.hourly.groupBy { it.timestamp }
        val times: List<ZonedDateTime> = if (request.time != null) {
            val local=date.atTime(request.time)
            val offsets=zone.rules.getValidOffsets(local)
            if (offsets.size != 1) return missing()
            listOf(ZonedDateTime.ofStrict(local,offsets.single(),zone))
        } else if (period == Period.NEXT_HOURS || period == Period.NOW) {
            val hours=if (period == Period.NOW) 3 else request.date?.hours ?: 6
            if (hours !in 1..168) return missing()
            label=if (en) "next $hours hours" else "nächste $hours Stunden"
            val first=now.toInstant().atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1)
            (0 until hours).map { first.plusHours(it.toLong()) }
        } else {
            val start=when(period) { Period.MORNING -> 6; Period.AFTERNOON -> 12; Period.EVENING -> 18; else -> return missing() }
            val all=(start until start+6).map {
                val local=date.atTime(it,0)
                val offsets=zone.rules.getValidOffsets(local)
                if (offsets.size != 1) return missing()
                ZonedDateTime.ofStrict(local,offsets.single(),zone)
            }
            all.filter { !it.toInstant().isBefore(now.toInstant()) }
        }
        if (times.isEmpty() || times.any { it.toInstant().isBefore(now.toInstant()) }) return missing()
        val rows=times.map { index[it.toEpochSecond()]?.singleOrNull() ?: return missing() }
        val temps=rows.map { it.kelvin ?: return missing() }
        if (request.time == null) {
            val crossDate=times.first().toLocalDate() != times.last().toLocalDate()
            val crossOffset=times.first().offset != times.last().offset
            val pattern=when { crossOffset -> "dd.MM. HH:mm XXX"; crossDate -> "dd.MM. HH:mm"; else -> "HH:mm" }
            val formatter=DateTimeFormatter.ofPattern(pattern,locale)
            label += " (${if(en) "hourly readings" else "Stundenwerte"} ${times.first().format(formatter)}–${times.last().format(formatter)})"
        }
        return summary(temps.min(),temps.max(),rows.map { it.condition },rows.map { it.rain },true)
    }
}
