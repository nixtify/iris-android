package org.stypox.dicio.iris.weather

import kotlinx.coroutines.flow.first
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.skills.weather.WeatherInfo.weatherDataStore
import org.stypox.dicio.skills.weather.ResolvedTemperatureUnit
import java.time.ZoneId
import java.time.ZonedDateTime

/** Android preferences adapter; forecast selection and genuine values live in the tested pure engine. */
class WeatherAnswer(val situation: Situation, private val slots: Map<String,String>) : HeadlineSpeechSkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String {
        val iris = IrisAssistant(ctx.android)
        return iris.activePack()?.render(situation,slots) ?: PersonaDefaults.pack(ctx.locale.language).render(situation,slots)!!
    }
    companion object {
        suspend fun generate(ctx: SkillContext, request: RoutedIntent): SkillOutput {
            if (!WeatherStore.enabled(ctx.android)) return WeatherAnswer(Situation.WEATHER_CONNECTION,emptyMap())
            val data=WeatherStore.places(ctx.android)
            if (data.isEmpty()) return WeatherAnswer(Situation.WEATHER_CONNECTION,emptyMap())
            val settings=ctx.android.weatherDataStore.data.first()
            val city=request.place ?: settings.defaultCity.takeIf { it.isNotBlank() } ?: data.singleOrNull()?.name
                ?: return WeatherAnswer(Situation.ASK_PLACE,emptyMap())
            val place=BreezyData.match(data,city) ?: return WeatherAnswer(Situation.WEATHER_CITY_MISSING,mapOf("city" to city))
            val zone=runCatching { ZoneId.of(WeatherStore.prefs(ctx.android).getString("zone",ZoneId.systemDefault().id)) }.getOrDefault(ZoneId.systemDefault())
            val scale=when (ResolvedTemperatureUnit.from(settings)) {
                ResolvedTemperatureUnit.CELSIUS -> TemperatureScale.CELSIUS
                ResolvedTemperatureUnit.FAHRENHEIT -> TemperatureScale.FAHRENHEIT
                ResolvedTemperatureUnit.KELVIN -> TemperatureScale.KELVIN
            }
            val result=WeatherForecast.answer(place,request,ZonedDateTime.now(),zone,ctx.locale,scale)
            return WeatherAnswer(result.situation,result.slots)
        }
    }
}
