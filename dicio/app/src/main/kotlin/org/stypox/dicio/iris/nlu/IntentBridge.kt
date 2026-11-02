package org.stypox.dicio.iris.nlu

import org.dicio.skill.skill.AlwaysBestScore
import org.stypox.dicio.di.SkillContextInternal
import org.stypox.dicio.eval.SkillHandler
import org.stypox.dicio.eval.SkillWithResult
import org.stypox.dicio.iris.IrisAssistant
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.skills.current_time.CurrentTimeSkill
import org.stypox.dicio.skills.timer.TimerSkill
import org.stypox.dicio.skills.weather.WeatherSkill
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Typed adapters preserve the evaluator's permission and result path; no sentence re-matching. */
class IntentBridge(private val ctx: SkillContextInternal, private val skills: SkillHandler, private val iris: IrisAssistant) {
    sealed interface Outcome {
        data class Message(val situation: Situation, val slots: Map<String, String> = emptyMap(), val fallback: String? = null) : Outcome
        data class Skill(val invocation: SkillWithResult<*>) : Outcome
    }
    suspend fun prepare(request: RoutedIntent): Outcome {
        val en = ctx.locale.language == "en"
        when (request.clarification) {
            Clarification.PLACE_UNCLEAR -> return Outcome.Message(Situation.ASK_PLACE)
            Clarification.PLACE -> if (request.kind != IntentKind.WEATHER) return Outcome.Message(Situation.ASK_PLACE)
            Clarification.TIME -> return Outcome.Message(Situation.ASK_TIME)
            Clarification.INVALID_DATE -> return Outcome.Message(Situation.INVALID_DATE)
            Clarification.INVALID_TIME -> return Outcome.Message(Situation.INVALID_TIME)
            Clarification.DURATION -> return Outcome.Message(Situation.ASK_DURATION)
            null -> Unit
        }
        fun unavailable(): Outcome = Outcome.Message(Situation.CAPABILITY_UNAVAILABLE, mapOf("action" to when (request.kind) {
            IntentKind.WEATHER -> (if (en) "forecast" else "Vorhersage") + " / ${request.place.orEmpty()} / ${request.date?.date}"
            IntentKind.CALENDAR_QUERY, IntentKind.CALENDAR_CREATE -> if (en) "calendar" else "Kalender"
            IntentKind.ALARM_SET, IntentKind.ALARM_NEXT -> (if (en) "alarms for" else "Wecker für") + " ${request.date?.date}"
            else -> request.kind.name.lowercase(ctx.locale)
        }))
        val enabled = skills.skillsById.value
        return when (request.kind) {
            IntentKind.WEATHER -> {
                val skill = enabled["weather"] as? WeatherSkill ?: return unavailable()
                // Typed Iris output adapter retains Dicio permission and conversation handling.
                val routed = object : org.dicio.skill.skill.Skill<RoutedIntent>(skill.correspondingSkillInfo, org.dicio.skill.skill.Specificity.HIGH) {
                    override fun score(ctx: org.dicio.skill.context.SkillContext, input: String) = org.dicio.skill.skill.AlwaysBestScore to request
                    override suspend fun generateOutput(ctx: org.dicio.skill.context.SkillContext, inputData: RoutedIntent) = org.stypox.dicio.iris.weather.WeatherAnswer.generate(ctx, inputData)
                }
                Outcome.Skill(SkillWithResult(routed, AlwaysBestScore, request))
            }
            IntentKind.TIME -> {
                val skill = enabled["current_time"] as? CurrentTimeSkill ?: return unavailable()
                Outcome.Skill(SkillWithResult(skill, AlwaysBestScore, Sentences.CurrentTime.Query))
            }
            IntentKind.DATE -> Outcome.Message(Situation.DATE, mapOf("date" to LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale))))
            IntentKind.TIMER_SET, IntentKind.TIMER_QUERY, IntentKind.TIMER_CANCEL -> {
                val skill = enabled["timer"] as? TimerSkill ?: return unavailable()
                val data: Sentences.Timer = when (request.kind) {
                    IntentKind.TIMER_SET -> Sentences.Timer.Set(request.duration?.let { org.dicio.numbers.unit.Duration(it) }, null)
                    IntentKind.TIMER_QUERY -> Sentences.Timer.Query(null)
                    else -> Sentences.Timer.Cancel(null)
                }
                Outcome.Skill(SkillWithResult(skill, AlwaysBestScore, data))
            }
            IntentKind.ALARM_SET -> {
                // AlarmClock has no portable one-shot date receipt. Do not silently set the wrong day.
                val t = request.time ?: return Outcome.Message(Situation.ASK_TIME)
                if (request.date != null) {
                    val dated = org.stypox.dicio.iris.alarm.DatedAlarms.set(ctx.android, request.date.date, t, ctx.locale)
                    return if (dated.ok) Outcome.Message(Situation.ALARM_DATED_SET, mapOf("date" to request.date.date.toString(), "time" to dated.time.orEmpty(), "status" to dated.status.orEmpty()), dated.text)
                    else Outcome.Message(Situation.ERROR, mapOf("reason" to dated.text), dated.text)
                }
                val result = iris.alarms.set(t.hour, t.minute)
                if (result.ok) Outcome.Message(Situation.ALARM_SET, mapOf("time" to result.time.orEmpty(), "status" to result.status.orEmpty()), result.text)
                else Outcome.Message(Situation.ERROR, mapOf("reason" to result.text), result.text)
            }
            IntentKind.ALARM_NEXT -> {
                val next = iris.alarms.nextAlarm()
                if (request.date != null && next?.toLocalDate() != request.date.date) return unavailable()
                if (next == null) Outcome.Message(Situation.ALARM_NONE, fallback = if (en) "Android reports no next alarm." else "Android meldet keinen nächsten Wecker.")
                else Outcome.Message(Situation.ALARM_NEXT, mapOf("time" to next.format(DateTimeFormatter.ofPattern("HH:mm")), "day" to next.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale))), iris.alarms.describeNext().text)
            }
            IntentKind.CALENDAR_QUERY, IntentKind.CALENDAR_CREATE -> unavailable()
        }
    }
}
