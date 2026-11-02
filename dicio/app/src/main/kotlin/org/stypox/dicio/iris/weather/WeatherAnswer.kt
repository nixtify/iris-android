package org.stypox.dicio.iris.weather

import kotlinx.coroutines.flow.first
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.*
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.skills.weather.WeatherInfo.weatherDataStore
import org.stypox.dicio.skills.weather.ResolvedTemperatureUnit
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

class WeatherAnswer(val situation: Situation, private val slots: Map<String,String>) : HeadlineSpeechSkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String {
        val iris = IrisAssistant(ctx.android)
        return iris.activePack()?.render(situation, slots) ?: PersonaDefaults.pack(ctx.locale.language).render(situation, slots)!!
    }
    companion object {
        suspend fun generate(ctx: SkillContext, request: RoutedIntent): SkillOutput {
            fun missing() = WeatherAnswer(Situation.WEATHER_CONNECTION, emptyMap())
            if (!WeatherStore.enabled(ctx.android)) return missing()
            val data = WeatherStore.places(ctx.android)
            if (data.isEmpty()) return missing()
            val settings = ctx.android.weatherDataStore.data.first()
            val city = request.place ?: settings.defaultCity.takeIf { it.isNotBlank() } ?: data.singleOrNull()?.name
                ?: return WeatherAnswer(Situation.ASK_PLACE, emptyMap())
            val place = BreezyData.match(data, city) ?: return WeatherAnswer(Situation.WEATHER_CITY_MISSING, mapOf("city" to city))
            if (!BreezyData.fresh(place, Instant.now())) return WeatherAnswer(Situation.WEATHER_STALE, mapOf("city" to place.name))
            val zone = runCatching { ZoneId.of(WeatherStore.prefs(ctx.android).getString("zone", ZoneId.systemDefault().id)) }.getOrDefault(ZoneId.systemDefault())
            val requestedDate = request.date?.date ?: LocalDate.now()
            val en = ctx.locale.language == "en"
            val period = when (requestedDate) { LocalDate.now() -> if (en) "today" else "heute"; LocalDate.now().plusDays(1) -> if (en) "tomorrow" else "morgen"; else -> requestedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale)) }
            if (request.date?.period !in listOf(null, Period.NOW, Period.DAY) || request.time != null) return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
            val unit = ResolvedTemperatureUnit.from(settings)
            // Imported temperatures are Kelvin. Respect the configured display unit without inventing values.
            fun format(k: Double): String {
                val c = k - 273.15
                return when (unit) { ResolvedTemperatureUnit.CELSIUS -> "${c.roundToInt()} °C"; ResolvedTemperatureUnit.FAHRENHEIT -> "${(c * 1.8 + 32).roundToInt()} °F"; ResolvedTemperatureUnit.KELVIN -> "${k.roundToInt()} K" }
            }
            if (request.date?.period == Period.NOW && request.advice.isEmpty()) {
                val temp = place.currentKelvin ?: return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
                return WeatherAnswer(Situation.WEATHER_IMPORTED, mapOf("city" to place.name, "period" to (if (en) "current" else "aktuell"), "temperature" to format(temp), "advice" to "", "condition" to BreezyData.condition(place.condition, en)))
            }
            val day = BreezyData.day(place, requestedDate, zone) ?: return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
            val min = day.minKelvin ?: return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
            val max = day.maxKelvin ?: return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
            if (min > max) return WeatherAnswer(Situation.WEATHER_PERIOD_MISSING, mapOf("city" to place.name, "period" to period))
            val advice = buildList {
                if (WeatherAdvice.JACKET in request.advice) add(if (min - 273.15 < 15) { if (en) "A jacket is advisable." else "Eine Jacke ist sinnvoll." } else { if (en) "A jacket is probably not necessary." else "Eine Jacke ist voraussichtlich nicht nötig." })
                if (WeatherAdvice.UMBRELLA in request.advice) add(when {
                    day.rain == null -> if (en) "No rain probability was provided." else "Es wurde keine Regenwahrscheinlichkeit übermittelt."
                    day.rain >= 40 -> if (en) "An umbrella is advisable." else "Ein Schirm ist sinnvoll."
                    else -> if (en) "The reported rain probability is low." else "Die gemeldete Regenwahrscheinlichkeit ist niedrig."
                })
                day.rain?.let { add(if (en) "Rain probability: $it percent." else "Regenwahrscheinlichkeit: $it Prozent.") }
            }.joinToString(" ")
            return WeatherAnswer(Situation.WEATHER_IMPORTED, mapOf("city" to place.name, "period" to period, "temperature" to "${format(min)} – ${format(max)}", "advice" to advice, "condition" to BreezyData.condition(day.condition, en)))
        }
    }
}
