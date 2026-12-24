package app.iris.agent

import android.content.Context
import app.iris.skills.ClockFormat
import app.iris.skills.TrackerContract
import app.iris.skills.localized
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** What Iris herself says around a turn of the model: the question before an action, why there is no answer. In the language of the turn. */
internal class AgentTexts(private val context: Context, private val lang: String) {
    private val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
    private val strings = context.localized(locale)
    private fun say(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** The question before the action [id], with the values the model wants to use, so that a yes is a yes to exactly that. */
    fun question(id: String, args: JSONObject): String {
        fun value(name: String): String? = args.optString(name).takeIf { it.isNotBlank() && !args.isNull(name) }
        fun named(name: String): String = value(name).orEmpty()
        return when (id) {
            "alarm.dismiss" -> alarmQuestion(args, ::value)
            "reminder.delete" -> value("at")?.let { say(R.string.agent_ask_reminder_delete_at, named("title"), moment(it)) } ?: say(R.string.agent_ask_reminder_delete, named("title"))
            "reminder.clear" -> args.optInt("count").takeIf { it > 0 }?.let { strings.resources.getQuantityString(R.plurals.agent_ask_reminder_clear_count, it, it) } ?: say(R.string.agent_ask_reminder_clear)
            "list.remove" -> value("list")?.let { say(R.string.agent_ask_list_remove_from, named("item"), it) } ?: say(R.string.agent_ask_list_remove, named("item"))
            "list.clear" -> value("list")?.let { say(R.string.agent_ask_list_clear, it) } ?: say(R.string.agent_ask_generic)
            "note.remove" -> say(R.string.agent_ask_note_remove, named("text"))
            "note.clear" -> say(R.string.agent_ask_note_clear)
            "calendar.event" -> value("time")?.let { say(R.string.agent_ask_calendar_event_at, named("title"), day(named("date")), time(it)) }
                ?: say(R.string.agent_ask_calendar_event, named("title"), day(named("date")))
            "notification.reply" -> value("from")?.let { from ->
                // the app tells two people of the same name apart
                value("app")?.takeIf { it != from }?.let { say(R.string.agent_ask_reply_to_in, from, it, named("message")) } ?: say(R.string.agent_ask_reply_to, from, named("message"))
            } ?: say(R.string.agent_ask_reply, named("message"))
            "call.start" -> say(R.string.agent_ask_call, named("contact"))
            "anime.progress" -> say(R.string.agent_ask_anime_progress, named("title"), args.optInt("episode"))
            "anime.status" -> say(R.string.agent_ask_anime_status, named("title"), TrackerContract.statusWord(TrackerContract.status(named("status")), lang == "de"))
            "anime.refresh" -> say(R.string.agent_ask_anime_refresh)
            "memory.remember" -> say(R.string.agent_ask_memory_remember, named("fact"))
            "memory.forget" -> say(R.string.agent_ask_memory_forget, named("fact"))
            "favorite.run" -> say(R.string.agent_ask_favorite, named("name"))
            else -> say(R.string.agent_ask_generic)
        }
    }

    /**
     * An alarm has no name, only a time: the question says it with the day, so that it is heard when the one of tomorrow is meant. While
     * something rings, a yes is for that. What it is, the sound does not tell, and the clock app takes no request for the ringing alarm
     * alone, so the question also says what the yes hits otherwise.
     */
    private fun alarmQuestion(args: JSONObject, value: (String) -> String?): String {
        val named = value("time")?.let { say(R.string.agent_at_time, time(it)) }
        val known = value("at")?.let(::ringsAt)
        if (!args.optBoolean("ringing")) return when {
            named != null -> say(R.string.agent_ask_alarm_dismiss, known ?: named)
            known != null -> say(R.string.agent_ask_alarm_dismiss_next_at, known)
            else -> say(R.string.agent_ask_alarm_dismiss_next)
        }
        val question = if (named != null) say(R.string.agent_ask_alarm_dismiss, named) else say(R.string.agent_ask_alarm_dismiss_ringing)
        val next = value("next")?.let(::ringsAt)
        val otherwise = when {
            next != null -> say(R.string.agent_ask_alarm_or_next, next)
            named != null -> say(R.string.agent_ask_alarm_or_that_time)
            listOf("other_app", "app_unknown", "hidden_by_timer").any(args::optBoolean) -> say(R.string.agent_ask_alarm_or_unknown)
            else -> return question
        }
        return "$question $otherwise"
    }

    /** When an alarm rings, inside a sentence: "um 07:00", "morgen um 07:00", "am Freitag um 07:00". */
    private fun ringsAt(raw: String): String {
        val at = time(raw.substringAfter('T'))
        val date = runCatching { LocalDate.parse(raw.substringBefore('T')) }.getOrNull() ?: return say(R.string.agent_at_time, raw)
        return when (LocalDate.now().until(date, ChronoUnit.DAYS)) {
            0L -> say(R.string.agent_at_time, at)
            1L -> say(R.string.agent_moment, say(R.string.agent_tomorrow), at)
            in 2L..6L -> say(R.string.agent_moment_on, date.dayOfWeek.getDisplayName(TextStyle.FULL, locale), at)
            else -> say(R.string.agent_moment_on, day("$date"), at)
        }
    }

    /** [question] with the words that count as a yes to it, when not every yes does. They are the core's own, so exactly they work. */
    fun withYes(question: String, asked: AgentResult.Question): String = when (val yes = asked.yesText) {
        null -> question
        else -> say(if (asked.needsNamed) R.string.agent_ask_named else R.string.agent_ask_with_yes, question, yes)
    }

    private fun day(raw: String): String {
        val day = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return raw
        return when (day) {
            LocalDate.now() -> say(R.string.agent_today)
            LocalDate.now().plusDays(1) -> say(R.string.agent_tomorrow)
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(day)
        }
    }

    /** `YYYY-MM-DDTHH:MM` as the core writes it. */
    private fun moment(raw: String): String = say(R.string.agent_moment, day(raw.substringBefore('T')), time(raw.substringAfter('T')))

    private fun time(raw: String): String = runCatching { LocalTime.parse(raw) }.getOrNull()?.let { ClockFormat.format(context, it, locale) } ?: raw

    /** Who was asked, as the start of a sentence. */
    private fun service(): String = when (IrisCloudPreferences.provider(context)) {
        CloudProviderId.OPENROUTER -> "OpenRouter"
        CloudProviderId.VENICE -> "Venice AI"
        CloudProviderId.LUMO -> "Lumo"
        CloudProviderId.CUSTOM -> say(R.string.agent_own_server)
    }

    /** Why the model gave no answer ([error] is the core's code), with where to fix it if the user can. */
    fun failure(error: String): String = when (error) {
        "model", "protocol" -> if (ownServerMayLackTools()) say(R.string.agent_fail_own_server_tools) else say(if (error == "model") R.string.agent_fail_model else R.string.agent_fail_protocol, service())
        "authentication" -> say(R.string.agent_fail_authentication, service())
        "credits" -> say(R.string.agent_fail_credits, service())
        "rate_limit" -> say(R.string.agent_fail_rate_limit, service())
        "network" -> say(R.string.agent_fail_network, service())
        "offline" -> say(R.string.agent_fail_offline)
        "cancelled" -> say(R.string.agent_fail_cancelled)
        "provider" -> say(R.string.agent_fail_provider)
        "steps" -> say(R.string.agent_fail_steps)
        AgentTurns.CORE_FAILED -> say(R.string.agent_fail_core)
        else -> say(R.string.agent_fail_protocol, service())
    }

    /** The user has to change a setting; a failure that passes by itself is not worth a word when the phone could answer. */
    fun needsTheUser(error: String): Boolean = error in setOf("authentication", "credits", "model", "provider") || error == "protocol" && ownServerMayLackTools()

    /** A server refuses a request with tools in its own way when its model cannot use them; only the user knows whether that is it. */
    private fun ownServerMayLackTools(): Boolean = IrisCloudPreferences.provider(context) == CloudProviderId.CUSTOM && IrisCloudPreferences.customTools(context)

    /** The turn failed after something was begun: [done] is what Iris can name of it, [worked] whether any of it is known to have worked. */
    fun failedAfter(error: String, done: List<String>, worked: Boolean): String = when {
        done.isNotEmpty() -> say(R.string.agent_fail_done_before, failure(error), done.joinToString(" "))
        worked -> say(R.string.agent_fail_after_actions, failure(error))
        else -> say(R.string.agent_fail_maybe_done, failure(error))
    }

    fun unreachable(): String = say(R.string.notice_unreachable, service())
    fun offline(): String = say(R.string.notice_offline)
    fun truncated(): String = say(R.string.agent_truncated)
    fun onlyTalks(): String = say(R.string.agent_only_talks, service())
    fun declined(): String = say(R.string.agent_confirm_no)
    /** The user said yes, and nobody could check it: [why]. */
    fun notCarriedOut(why: String): String = say(R.string.agent_confirm_unchecked, why)
    /** Told to the model in place of an answer that stays on the phone: only which [action] shows the same, so that it can look for itself. */
    fun answeredOnThePhone(action: String?): String = if (action == null) say(R.string.agent_history_hidden) else say(R.string.agent_history_hidden_action, action)
}
