package org.stypox.dicio.skills.weather

import kotlinx.coroutines.flow.first
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.sentences.Sentences.Weather
import org.stypox.dicio.skills.weather.WeatherInfo.weatherDataStore
import org.stypox.dicio.util.ConnectionUtils
import org.stypox.dicio.util.StringUtils
import java.io.FileNotFoundException
import java.util.Locale
import kotlin.math.roundToInt

class WeatherSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Weather>) :
    StandardRecognizerSkill<Weather>(correspondingSkillInfo, data) {

    // Iris: all weather uses the user's local Breezy/Gadgetbridge connection, never an HTTP fallback.
    override suspend fun generateOutput(ctx: SkillContext, inputData: Weather): SkillOutput =
        org.stypox.dicio.iris.weather.WeatherAnswer.generate(ctx,
            org.stypox.dicio.iris.nlu.RoutedIntent(org.stypox.dicio.iris.nlu.IntentKind.WEATHER,
                org.stypox.dicio.iris.nlu.DateSlot(java.time.LocalDate.now(), org.stypox.dicio.iris.nlu.Period.NOW),
                (inputData as Weather.Current).where))
}
