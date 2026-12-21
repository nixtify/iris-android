package app.iris.agent

import android.content.Context
import app.iris.core.CoreBridge
import app.iris.core.CoreReply
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.provider.CloudProviderId

/** The answer of `agent_turn` or `agent_confirm` (JSON of the core), in the app's types. */
sealed interface AgentResult {
    /** The router's choice and the turn's bookkeeping, for the log: no text. */
    val reason: String
    val difficulty: String
    /** What the core's skills answered on the way (with their entry cards). */
    val replies: List<CoreReply>

    /** The local brain answers. [offline]: the phone is offline in a mode that tells the user so. */
    data class Local(val offline: Boolean, override val reason: String, override val difficulty: String) : AgentResult { override val replies = emptyList<CoreReply>() }
    data class Answer(val text: String, val truncated: Boolean, val tier: String?, val doneIds: List<String>, override val replies: List<CoreReply>, override val reason: String, override val difficulty: String) : AgentResult
    data class Confirm(val id: String, val args: JSONObject, val risk: String, val tier: String?, val doneIds: List<String>, override val replies: List<CoreReply>, override val reason: String, override val difficulty: String) : AgentResult
    /** [fallback]: local, local_with_notice or error. */
    data class Failed(val error: String, val fallback: String, val tier: String?, val doneIds: List<String>, override val replies: List<CoreReply>, override val reason: String, override val difficulty: String) : AgentResult

    companion object {
        fun parse(o: JSONObject): AgentResult {
            val reason = o.optString("reason"); val difficulty = o.optString("difficulty")
            val tier = o.optString("tier").takeIf { it.isNotBlank() }
            val done = o.optJSONArray("done")?.let { a -> List(a.length()) { a.getJSONObject(it).optString("id") } }.orEmpty()
            val replies = o.optJSONArray("replies")?.let { a -> List(a.length()) { CoreBridge.reply(a.getJSONObject(it)) } }.orEmpty()
            return when (o.optString("kind")) {
                "local" -> Local(o.optBoolean("offline"), reason, difficulty)
                "answer" -> Answer(o.optString("text"), o.optBoolean("truncated"), tier, done, replies, reason, difficulty)
                "confirm" -> Confirm(o.getString("id"), o.optJSONObject("args") ?: JSONObject(), o.optString("risk"), tier, done, replies, reason, difficulty)
                else -> Failed(o.optString("error", "protocol"), o.optString("fallback", "error"), tier, done, replies, reason, difficulty)
            }
        }
    }
}

/** What the user is told around a turn of the model: the question before an action, why something failed. */
class AgentTexts(context: Context, private val lang: String) {
    private val context = context.applicationContext
    private val de = lang == "de"
    private val locale = if (de) Locale.GERMAN else Locale.ENGLISH
    private val res = this.context.createConfigurationContext(android.content.res.Configuration(this.context.resources.configuration).apply { setLocale(locale) })
    private fun s(id: Int, vararg args: Any) = res.getString(id, *args)

    private fun day(raw: String?): String? = raw?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { d ->
        when (d) {
            LocalDate.now() -> s(R.string.agent_today); LocalDate.now().plusDays(1) -> s(R.string.agent_tomorrow)
            else -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        }
    }
    private fun time(raw: String?): String? = raw?.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        ?.let { app.iris.skills.ClockFormat.format(context, it, locale) }

    /** The question before an action that waits for the user's yes, worded from the checked values the model gave. */
    fun question(id: String, a: JSONObject): String {
        fun t(name: String) = a.optString(name).takeIf { it.isNotBlank() && !a.isNull(name) }
        return when (id) {
            "alarm.dismiss" -> time(t("time"))?.let { s(R.string.agent_ask_alarm_dismiss_at, it) } ?: s(R.string.agent_ask_alarm_dismiss_next)
            "reminder.delete" -> s(R.string.agent_ask_reminder_delete, t("title").orEmpty())
            "reminder.clear" -> s(R.string.agent_ask_reminder_clear)
            "list.remove" -> t("list")?.let { s(R.string.agent_ask_list_remove_from, t("item").orEmpty(), it) } ?: s(R.string.agent_ask_list_remove, t("item").orEmpty())
            "list.clear" -> s(R.string.agent_ask_list_clear, t("list").orEmpty())
            "note.remove" -> s(R.string.agent_ask_note_remove, t("text").orEmpty())
            "note.clear" -> s(R.string.agent_ask_note_clear)
            "calendar.event" -> {
                val title = t("title").orEmpty(); val d = day(t("date")) ?: s(R.string.agent_today)
                time(t("time"))?.let { s(R.string.agent_ask_calendar_event_at, title, d, it) } ?: s(R.string.agent_ask_calendar_event, title, d)
            }
            "notification.reply" -> t("from")?.let { s(R.string.agent_ask_reply_to, it, t("message").orEmpty()) } ?: s(R.string.agent_ask_reply, t("message").orEmpty())
            "call.start" -> s(R.string.agent_ask_call, t("contact").orEmpty())
            "anime.progress" -> s(R.string.agent_ask_anime_progress, t("title").orEmpty(), a.optInt("episode"))
            "anime.status" -> s(R.string.agent_ask_anime_status, t("title").orEmpty(),
                app.iris.skills.TrackerContract.statusWord(if (t("status") == "watching") "CURRENT" else t("status").orEmpty().uppercase(Locale.ROOT), de))
            "anime.refresh" -> s(R.string.agent_ask_anime_refresh)
            "memory.forget" -> s(R.string.agent_ask_memory_forget, t("fact").orEmpty())
            "favorite.run" -> PersonaDefaults.pack(lang).render(Situation.USER_ACTION_CONFIRM, mapOf("action" to t("name").orEmpty())) ?: s(R.string.agent_ask_generic)
            else -> s(R.string.agent_ask_generic)
        }
    }

    /** Who answered (for "OpenRouter did not answer"): the provider of the tier the turn used. */
    fun provider(tier: String?): String {
        val t = AgentSettings.Tier.entries.firstOrNull { it.id == tier }
        return when (t?.let { AgentSettings.model(context, it) }?.provider) {
            CloudProviderId.OPENROUTER -> "OpenRouter"; CloudProviderId.VENICE -> "Venice AI"; CloudProviderId.CUSTOM -> s(R.string.agent_own_server)
            else -> s(R.string.agent_the_ai)
        }
    }

    /** Why the model gave no answer, said plainly with where to fix it. */
    fun failure(error: String, tier: String?): String {
        val who = provider(tier)
        return when (error) {
            "authentication" -> s(R.string.agent_fail_authentication, who)
            "credits" -> s(R.string.agent_fail_credits, who)
            "rate_limit" -> s(R.string.agent_fail_rate_limit, who)
            "network" -> s(R.string.agent_fail_network, who)
            "cancelled" -> s(R.string.agent_fail_cancelled)
            "model" -> s(R.string.agent_fail_model, who)
            "provider" -> s(R.string.agent_fail_provider)
            "steps" -> s(R.string.agent_fail_steps)
            else -> s(R.string.agent_fail_protocol, who)
        }
    }

    /** Said before the local answer when the model could not be reached in a mode that relies on it. */
    fun notice(tier: String?): String = s(R.string.agent_notice_unreachable, provider(tier))
    fun offline(): String = s(R.string.agent_notice_offline)
    fun noModel(privateOnly: Boolean): String = s(if (privateOnly) R.string.agent_notice_no_private_model else R.string.agent_notice_no_model)
    fun truncated(): String = s(R.string.agent_truncated)
    fun cancelled(): String = s(R.string.agent_confirm_no)
    fun again(): String = s(R.string.agent_ask_again)
    fun doneBefore(): String = s(R.string.agent_done_before)
}
