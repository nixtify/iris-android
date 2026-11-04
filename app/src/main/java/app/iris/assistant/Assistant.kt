package app.iris.assistant

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import app.iris.log.IrisLog
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.chat.LocalChat
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.lumo.LumoReply
import org.stypox.dicio.iris.lumo.LumoUnavailable
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.IntentRouter
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.provider.CloudBrain
import org.stypox.dicio.iris.provider.CloudException
import org.stypox.dicio.iris.provider.CloudFailure

/** What Iris says back. [text] is shown in the chat and spoken. */
data class Reply(val text: String, val ok: Boolean = true)

/**
 * The assistant: turns one line of text into one reply. Small talk, time and date, alarms and timers are
 * answered on the phone; everything else goes to the AI provider the user set up, if any. Nothing here
 * claims an action happened unless Android reported it, and nothing is sent anywhere unless the user
 * enabled a provider.
 *
 * The routing rules and phrase packs are the ported Iris logic ([IntentRouter], [LocalChat],
 * [PersonaDefaults]); this class is the one place that connects them to the phone.
 */
@Singleton
class Assistant @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarms = AlarmActions(context)

    /** The intent that asked a question back (which place? which time?), until it is answered. */
    private var pending: RoutedIntent? = null

    suspend fun respond(input: String): Reply {
        val text = input.trim()
        val lang = Locale.getDefault().language.let { if (it == "de") "de" else "en" }
        val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
        val persona = PersonaDefaults.pack(lang)
        fun say(situation: Situation, slots: Map<String, String> = emptyMap()): String =
            persona.render(situation, slots) ?: ""

        // 1. An open question from the last turn gets first refusal on this input.
        pending?.let { previous ->
            pending = null
            IntentRouter.followUp(previous, text, lang)?.let { return handle(it, lang, locale, ::say) }
        }

        // 2. Small talk.
        LocalChat.classify(text)?.let { kind ->
            say(kind.situation).takeIf { it.isNotBlank() }?.let { return Reply(it) }
        }

        // 3. Things the phone can do or answer by itself.
        IntentRouter.route(text, lang)?.let { return handle(it, lang, locale, ::say) }

        // 4. Everything else: the AI provider, if the user set one up.
        return askProvider(text, lang, ::say)
    }

    private suspend fun handle(
        intent: RoutedIntent,
        lang: String,
        locale: Locale,
        say: (Situation, Map<String, String>) -> String,
    ): Reply {
        IrisLog.d("Assistant", "route ${intent.kind} clarification=${intent.clarification}")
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
            IntentKind.TIME -> Reply(say(Situation.TIME, mapOf("time" to LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))))
            IntentKind.DATE -> Reply(
                say(Situation.DATE, mapOf("date" to LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)))),
            )
            IntentKind.ALARM_SET -> {
                val time = intent.time ?: return ask(intent, say(Situation.ASK_TIME, emptyMap()))
                val r = alarms.set(time.hour, time.minute, intent.date?.date?.takeIf { it != LocalDate.now() }, locale)
                IrisLog.d("Assistant", "alarm set ok=${r.ok}")
                Reply(r.text, r.ok)
            }
            IntentKind.ALARM_NEXT -> alarms.describeNext().let { Reply(it.text, it.ok) }
            IntentKind.ALARM_LIST -> alarms.showAll(locale).let { Reply(it.text, it.ok) }
            IntentKind.TIMER_SET -> {
                val d = intent.duration ?: return ask(intent, say(Situation.ASK_DURATION, emptyMap()))
                setTimer(d.seconds.toInt().coerceAtLeast(1), intent.timerName, lang)
            }
            IntentKind.TIMER_QUERY, IntentKind.TIMER_CANCEL -> Reply(
                if (lang == "de") "Android lässt mich laufende Timer weder lesen noch beenden. Bitte öffne die Uhr-App."
                else "Android does not let me read or cancel running timers. Please open the clock app.",
                ok = false,
            )
            IntentKind.WEATHER, IntentKind.CALENDAR_QUERY, IntentKind.CALENDAR_CREATE -> Reply(
                if (lang == "de") "Diese Funktion ist in der neuen Version noch nicht eingerichtet."
                else "That feature is not set up in this version yet.",
                ok = false,
            )
        }
    }

    private fun ask(intent: RoutedIntent, question: String): Reply {
        pending = intent
        return Reply(question)
    }

    private fun setTimer(seconds: Int, name: String?, lang: String): Reply {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .putExtra(AlarmClock.EXTRA_MESSAGE, name ?: "Iris")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            // The clock app gives no receipt for timers, so say exactly that.
            Reply(
                if (lang == "de") "Timer für ${durationText(seconds, lang)} an die Uhr-App übergeben. Eine Bestätigung gibt Android nicht zurück."
                else "Timer for ${durationText(seconds, lang)} sent to the clock app. Android gives no confirmation.",
            )
        } catch (e: Exception) {
            IrisLog.w("Assistant", "timer request failed: ${e.javaClass.simpleName}")
            Reply(if (lang == "de") "Die Uhr-App hat den Timer nicht angenommen." else "The clock app did not accept the timer.", ok = false)
        }
    }

    private fun durationText(seconds: Int, lang: String): String {
        val h = seconds / 3600; val m = seconds % 3600 / 60; val s = seconds % 60
        val parts = buildList {
            if (h > 0) add(if (lang == "de") "$h Std." else "$h h")
            if (m > 0) add(if (lang == "de") "$m Min." else "$m min")
            if (s > 0 || isEmpty()) add(if (lang == "de") "$s Sek." else "$s s")
        }
        return parts.joinToString(" ")
    }

    private suspend fun askProvider(
        text: String,
        lang: String,
        say: (Situation, Map<String, String>) -> String,
    ): Reply {
        val de = lang == "de"
        return try {
            when (val r = CloudBrain.plan(context, text, lang, emptyList(), null, persona = "", currentInfo = false)) {
                is LumoReply.Text -> Reply(r.text).also { CloudBrain.remember(text, r.text) }
                is LumoReply.Ask -> Reply(if (de) "Dazu fehlt mir noch eine Angabe." else "I need one more detail for that.")
                is LumoReply.Tool -> Reply(
                    if (de) "Das kann ich noch nicht ausführen." else "I cannot do that yet.", ok = false,
                )
            }
        } catch (e: LumoUnavailable) {
            IrisLog.d("Assistant", "provider unavailable: ${e.message}")
            Reply(notConfigured(de), ok = false)
        } catch (e: CloudException) {
            IrisLog.w("Assistant", "provider failure: ${e.failure}")
            Reply(
                when (e.failure) {
                    CloudFailure.SETUP, CloudFailure.NO_MODEL -> notConfigured(de)
                    else -> if (de) "Der KI-Anbieter hat nicht geantwortet. Versuche es später noch einmal."
                    else "The AI provider did not answer. Try again later."
                },
                ok = false,
            )
        } catch (e: Exception) {
            IrisLog.w("Assistant", "provider error: ${e.javaClass.simpleName}")
            Reply(if (de) "Das hat nicht geklappt." else "That did not work.", ok = false)
        }
    }

    private fun notConfigured(de: Boolean) =
        if (de) "Dafür brauche ich einen KI-Anbieter, den du in den Einstellungen einrichten kannst. Lokal kann ich nur einfache Dinge wie Uhrzeit, Wecker und Timer."
        else "For that I need an AI provider, which you can set up in Settings. On my own I only handle simple things like time, alarms and timers."
}
