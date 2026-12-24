package app.iris.assistant

import android.content.Context
import app.iris.capabilities.HostResult
import app.iris.core.CoreBridge
import app.iris.log.IrisLog
import app.iris.skills.ClockFormat
import app.iris.skills.WeatherService
import app.iris.skills.localized
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent

/**
 * The answers to a routed intent with its typed values: clock and date, alarms, weather and the calendar. A missing or
 * invalid value is asked back, and the next sentence fills it ([Pending.Slot]).
 */
internal class IntentAnswers(
    private val context: Context,
    private val alarms: AlarmActions,
    private val weather: WeatherService,
    private val day: DayAnswers,
    private val calendarAnswers: CalendarAnswers,
    private val conv: Conversation,
    private val log: TurnLog,
) {
    private val own = OwnActions(context)

    suspend fun handle(intent: RoutedIntent, raw: String, lang: String, locale: Locale, say: Say): Reply {
        log.skill = intent.kind.name.lowercase()
        IrisLog.d("Assistant", "route ${intent.kind} clarification=${intent.clarification}")

        // A weather question without a place uses the saved default (or the only place Breezy shared).
        @Suppress("NAME_SHADOWING")
        val intent = if (intent.kind == IntentKind.WEATHER && intent.clarification == Clarification.PLACE) {
            // The place of the weather question just before wins over the saved default.
            val carried = if (conv.lastTopic.current() == "weather") conv.workingMemory.get("place") else null
            (carried ?: weather.fallbackCity())?.let { intent.copy(place = it, clarification = null) } ?: intent
        } else intent
        if (intent.kind == IntentKind.WEATHER) intent.place?.let { log.places += it; conv.workingMemory.put("place", it) }
        intent.clarification?.let { c ->
            return when (c) {
                Clarification.TIME -> ask(intent, say(Situation.ASK_TIME, emptyMap()))
                Clarification.DURATION -> ask(intent, say(Situation.ASK_DURATION, emptyMap()))
                Clarification.PLACE, Clarification.PLACE_UNCLEAR -> ask(intent, say(Situation.ASK_PLACE, emptyMap()))
                Clarification.INVALID_TIME -> ask(intent, say(Situation.INVALID_TIME, emptyMap()))
                Clarification.INVALID_DATE -> Reply(say(Situation.INVALID_DATE, emptyMap()), ok = false)
            }
        }
        return when (intent.kind) {
            IntentKind.TIME -> {
                val now = ClockFormat.format(context, LocalTime.now(), locale)
                val said = say(Situation.TIME, mapOf("time" to now)).replace(Regex("(?<=[AP]M) Uhr"), "")
                Reply(said, card = ChatCard.Status(StatusKind.TIME, now, LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))), spoken = said, quiet = true)
            }
            IntentKind.DATE -> Reply(
                say(Situation.DATE, mapOf("date" to LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)))),
            )
            IntentKind.ALARM_SET -> {
                val time = intent.time ?: return ask(intent, say(Situation.ASK_TIME, emptyMap()))
                val r = alarms.set(time.hour, time.minute, intent.date?.date?.takeIf { it != LocalDate.now() }, locale)
                if (r.ok) CoreBridge.actedElsewhere("alarm.set", "time" to "%02d:%02d".format(Locale.ROOT, time.hour, time.minute))
                IrisLog.d("Assistant", "alarm set ok=${r.ok}")
                if (r.ok) Reply(r.text, card = ChatCard.Status(StatusKind.ALARM, ClockFormat.format(context, LocalTime.of(time.hour, time.minute), locale), intent.date?.date?.takeIf { it != LocalDate.now() }?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))))
                else Reply(r.text, false)
            }
            IntentKind.ALARM_NEXT -> alarms.describeNext().let { Reply(it.text, it.ok) }
            IntentKind.ALARM_LIST -> alarms.showAll(locale).let { Reply(it.text, it.ok) }
            // Timers are the Rust core's: a sentence that reaches this point is one the core did not understand.
            IntentKind.TIMER_SET, IntentKind.TIMER_QUERY, IntentKind.TIMER_CANCEL -> conv.notUnderstood(lang)
            IntentKind.WEATHER -> {
                // "Hour by hour": the chart of the next hours the weather app really sent.
                if (intent.date?.period == Period.NEXT_HOURS || wantsHourly(raw)) (own.run("weather.hourly", locale) as? HostResult.Ok)?.let { hours ->
                    val said = context.localized(locale).getString(R.string.device_weather_hours, hours.data.getString("place"))
                    return Reply(said, card = hours.cards.single(), spoken = said, quiet = true)
                }
                val card = weather.card(intent, locale)
                if (card != null) {
                    val said = weather.spoken(card, locale.language != "de")
                    conv.dialog.remember(Entity("weather", card.city, mapOf("period" to card.period, "condition" to card.condition, "temperature" to card.temperature, "range" to card.range.orEmpty(), "rain" to (card.rainChance?.toString().orEmpty()))))
                    Reply(said, card = card, spoken = said, quiet = true)
                }
                else Reply(weather.answer(intent, locale))
            }
            IntentKind.CALENDAR_QUERY -> day.agenda(intent, locale)
            IntentKind.CALENDAR_CREATE -> calendarAnswers.advance(CalendarDraft.parse(raw, LocalDate.now()), locale, say)
        }
    }

    private fun wantsHourly(text: String): Boolean = Regex("(?iu)(stündlich|stunde(n)?(verlauf|vorhersage|diagramm)|hourly|hour by hour|nächsten stunden|next (few )?hours)").containsMatchIn(text)

    private fun ask(intent: RoutedIntent, question: String): Reply {
        conv.pending = Pending.Slot(intent)
        return Reply(question)
    }
}
