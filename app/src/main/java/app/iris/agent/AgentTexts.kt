package app.iris.agent

import android.content.Context
import app.iris.capabilities.objects
import app.iris.skills.TrackerContract
import app.iris.skills.localized
import com.anisync.android.R
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** What Iris herself says around a turn of the model: the question before an action, why there is no answer. In the language of the turn. */
internal class AgentTexts(private val context: Context, private val lang: String) {
    private val locale = if (lang == "de") Locale.GERMAN else Locale.ENGLISH
    private val strings = context.localized(locale)
    private val times = AgentTimes(context, strings, locale)
    private fun say(id: Int, vararg args: Any): String = strings.getString(id, *args)

    /** The question before the action [id], with the values the model wants to use, so that a yes is a yes to exactly that. */
    fun question(id: String, args: JSONObject): String {
        fun value(name: String): String? = args.optString(name).takeIf { it.isNotBlank() && !args.isNull(name) }
        fun named(name: String): String = value(name).orEmpty()
        return when (id) {
            "alarm.dismiss" -> alarmQuestion(args, ::value)
            "reminder.delete" -> value("at")?.let { say(R.string.agent_ask_reminder_delete_at, named("title"), times.moment(it)) } ?: say(R.string.agent_ask_reminder_delete, named("title"))
            "reminder.clear" -> args.optInt("count").takeIf { it > 0 }?.let { strings.resources.getQuantityString(R.plurals.agent_ask_reminder_clear_count, it, it) } ?: say(R.string.agent_ask_reminder_clear)
            "list.remove" -> value("list")?.let { say(R.string.agent_ask_list_remove_from, named("item"), it) } ?: say(R.string.agent_ask_list_remove, named("item"))
            "list.clear" -> value("list")?.let { say(R.string.agent_ask_list_clear, it) } ?: say(R.string.agent_ask_generic)
            "note.delete" -> listOfNotNull(
                value("folder")?.let { say(R.string.agent_ask_note_delete_in, named("title"), it) } ?: say(R.string.agent_ask_note_delete, named("title")),
                // two notes may have the same name; what the name says already is not said again
                value("text")?.removePrefix(named("title"))?.trim()?.ifEmpty { null }?.let { say(R.string.agent_ask_note_says, if (it.length > NOTE_START) it.take(NOTE_START).trimEnd() + "…" else it) },
            ).joinToString(" ")
            "note.delete_folder" -> {
                // the folder for notes without a place is only emptied
                val stays = args.optBoolean("stays")
                val holds = listOf(R.plurals.agent_notes to args.optInt("notes"), R.plurals.agent_folders_inside to args.optInt("folders"))
                    .filter { it.second > 0 || stays && it.first == R.plurals.agent_notes }.map { (id, count) -> strings.resources.getQuantityString(id, count, count) }
                when (holds.size) {
                    0 -> say(R.string.agent_ask_folder_delete_empty, named("folder"))
                    1 -> say(if (stays) R.string.agent_ask_folder_empty else R.string.agent_ask_folder_delete, named("folder"), holds[0])
                    else -> say(if (stays) R.string.agent_ask_folder_empty_both else R.string.agent_ask_folder_delete_both, named("folder"), holds[0], holds[1])
                }
            }
            "tag.delete" -> args.optJSONArray("used")?.objects().orEmpty().map { strings.resources.getQuantityString(R.plurals.agent_tag_used, it.optInt("notes"), it.optString("tag"), it.optInt("notes")) }
                .let { strings.resources.getQuantityString(R.plurals.agent_ask_tag_delete, it.size, it.joinToString()) }
            "calendar.event" -> value("time")?.let { say(R.string.agent_ask_calendar_event_at, named("title"), times.day(named("date")), times.time(it)) }
                ?: say(R.string.agent_ask_calendar_event, named("title"), times.day(named("date")))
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
        val named = value("time")?.let { say(R.string.agent_at_time, times.time(it)) }
        val known = value("at")?.let(times::ringsAt)
        if (!args.optBoolean("ringing")) return when {
            named != null -> say(R.string.agent_ask_alarm_dismiss, known ?: named)
            known != null -> say(R.string.agent_ask_alarm_dismiss_next_at, known)
            else -> say(R.string.agent_ask_alarm_dismiss_next)
        }
        val question = if (named != null) say(R.string.agent_ask_alarm_dismiss, named) else say(R.string.agent_ask_alarm_dismiss_ringing)
        return listOfNotNull(question, otherAlarm(args)).joinToString(" ")
    }

    /** What a yes to `alarm.dismiss` hits when it is not an alarm that rings right now; null when nothing rings or nothing else can be hit. */
    fun otherAlarm(args: JSONObject): String? {
        fun value(name: String): String? = args.optString(name).takeIf { it.isNotBlank() && !args.isNull(name) }
        val next = value("next")
        return when {
            !args.optBoolean("ringing") -> null
            next != null -> say(R.string.agent_ask_alarm_or_next, times.ringsAt(next))
            value("time") != null -> say(R.string.agent_ask_alarm_or_that_time)
            listOf("other_app", "app_unknown", "hidden_by_timer").any(args::optBoolean) -> say(R.string.agent_ask_alarm_or_unknown)
            else -> null
        }
    }

    /** [question] with the words that count as a yes to it, once a plain yes was not enough. They are the core's own, so exactly they work. */
    fun withYes(question: String, asked: AgentResult.Question): String =
        asked.yesText?.takeIf { asked.needsNamed }?.let { say(R.string.agent_ask_named, question, it) } ?: question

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

    private companion object {
        /** So much of a note's text is enough to know it by, also when it is read out. */
        const val NOTE_START = 60
    }
}
