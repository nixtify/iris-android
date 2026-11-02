package org.stypox.dicio.iris.classic

import org.dicio.skill.skill.SkillOutput
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.skills.calculator.CalculatorOutput
import org.stypox.dicio.skills.current_time.CurrentTimeOutput
import org.stypox.dicio.skills.flashlight.FlashlightOutput
import org.stypox.dicio.skills.media.MediaOutput
import org.stypox.dicio.skills.open.OpenOutput
import org.stypox.dicio.skills.timer.TimerOutput
import org.stypox.dicio.skills.weather.WeatherOutput
import kotlin.math.roundToInt

/** A situation plus the REAL values taken from a skill's result; a personality may only phrase these. */
data class Mapped(val situation: Situation, val slots: Map<String, String>)

object OutputMapper {
    /** Returns null for outputs without a personality situation; Dicio's own text is then spoken. */
    fun map(output: SkillOutput): Mapped? = when (output) {
        is WeatherOutput.Success -> Mapped(Situation.WEATHER, mapOf(
            "city" to output.city,
            "temp" to output.temperatureUnit.convert(output.temp).roundToInt().toString(),
            "description" to output.description.lowercase(),
            "wind" to output.windSpeed.roundToInt().toString(),
        ))
        is WeatherOutput.Failed -> Mapped(Situation.ERROR, mapOf("reason" to
            if (output.city.isBlank()) "Ich konnte keine Stadt bestimmen." else "Für ${output.city} habe ich keine Wetterdaten gefunden."))
        is CurrentTimeOutput -> Mapped(Situation.TIME, mapOf("time" to output.timeStr))
        is FlashlightOutput.Success -> Mapped(if (output.turnedOn) Situation.FLASHLIGHT_ON else Situation.FLASHLIGHT_OFF, emptyMap())
        is FlashlightOutput.Error -> Mapped(Situation.ERROR, mapOf("reason" to "Die Taschenlampe konnte nicht geschaltet werden."))
        is OpenOutput ->
            if (output.packageName != null) Mapped(Situation.APP_OPENED, mapOf("app" to (output.appName ?: "")))
            else Mapped(Situation.APP_NOT_FOUND, mapOf("app" to (output.appName ?: "diese App")))
        is MediaOutput -> output.performedAction?.let { a ->
            Mapped(Situation.MEDIA, mapOf("action" to when (a) {
                is Sentences.Media.Play -> "Wiedergabe"
                is Sentences.Media.Pause -> "Pause"
                is Sentences.Media.Next -> "nächstes Lied"
                is Sentences.Media.Previous -> "voriges Lied"
            }))
        } ?: Mapped(Situation.ERROR, mapOf("reason" to "Es läuft kein Medienplayer."))
        is TimerOutput.Set -> Mapped(Situation.TIMER_SET, mapOf("duration" to durationText(output.milliseconds)))
        is CalculatorOutput -> output.spokenResult.takeIf { it.isNotBlank() }?.let { Mapped(Situation.CALCULATION, mapOf("result" to it)) }
        else -> null
    }

    fun durationText(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return listOfNotNull(
            h.takeIf { it > 0 }?.let { "$it ${if (it == 1L) "Stunde" else "Stunden"}" },
            m.takeIf { it > 0 }?.let { "$it ${if (it == 1L) "Minute" else "Minuten"}" },
            s.takeIf { it > 0 || total == 0L }?.let { "$it ${if (it == 1L) "Sekunde" else "Sekunden"}" },
        ).joinToString(" ")
    }
}
