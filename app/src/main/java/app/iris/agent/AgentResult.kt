package app.iris.agent

import app.iris.core.CoreBridge
import app.iris.core.CoreReply
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** The answer of the core's `agent_turn`, in the app's types. */
sealed interface AgentResult {
    /** Why the core decided as it did, for the log: codes, no text of the user's. */
    val reason: String

    /** The modules whose guidance had no room in the request, for the log. */
    val leftOut: List<String>

    /** The phone's own assistant answers. [offline]: only because there is no connection, in a mode that relies on the model. */
    data class Local(val offline: Boolean, override val reason: String, override val leftOut: List<String> = emptyList()) : AgentResult

    /** What the model's turn did, whichever way it ended. */
    sealed interface Turn : AgentResult {
        val done: Done
        /** What the user said into the turn and nobody answered. */
        val unheard: List<String>
    }
    /** [expectsReply]: it ends by asking the user something. [informed]: the text may repeat what was looked up, and so words of others. Null: the core did not say. It goes back to the core with the text ([app.iris.assistant.Reply.informed]). */
    data class Answer(val text: String, val truncated: Boolean, override val done: Done, override val reason: String, val informed: Boolean? = null, override val leftOut: List<String> = emptyList(), val expectsReply: Boolean = false, override val unheard: List<String> = emptyList()) : Turn
    /** The model wants to do something, and the user must say yes first. [informed] is the question's own, because its arguments may name what was looked up. */
    data class Confirm(val question: Question, override val done: Done, override val reason: String, val informed: Boolean? = null, override val leftOut: List<String> = emptyList(), override val unheard: List<String> = emptyList()) : Turn
    /** The user stopped the work. [text]: how far it got, in the model's words; null when nothing was changed or the model did not get to say it. */
    data class Stopped(val text: String?, override val done: Done, override val reason: String, val informed: Boolean? = null, override val leftOut: List<String> = emptyList(), override val unheard: List<String> = emptyList()) : Turn
    data class Failed(val error: String, val fallback: Fallback, override val done: Done, override val reason: String, override val leftOut: List<String> = emptyList(), override val unheard: List<String> = emptyList()) : Turn

    /** The tick on a draft asks no model: [done] says what came of it. */
    data class Decided(override val done: Done, override val reason: String, override val leftOut: List<String> = emptyList(), override val unheard: List<String> = emptyList()) : Turn

    /** A waiting draft of the notes and lists. [step] is what `Workspace.undo` takes back once it was agreed to. */
    data class DraftRef(val id: String, val revision: Long, val step: String)

    /**
     * What the user is asked: whether to run [action] with [args], which the core checked and will use as they are. The core keeps it
     * open under [id] until it is answered, closed or ten minutes old.
     */
    data class Question(
        val id: String, val action: String, val args: JSONObject,
        /** The words that count as a yes here, as the core gives them; null when any clear yes does. */
        val yesText: String? = null,
        /** The user agreed, but without naming the action. */
        val needsNamed: Boolean = false,
        /** The same yes lets this online service (its host) be used from now on. */
        val consent: String? = null,
        /** `send`, `delete`, `pay`, or `act` where the core asks for another reason. */
        val risk: String = "",
        /** Iris's last words were this question, so a plain yes means it. */
        val asked: Boolean = true,
        /** When it was asked first. */
        val openedAt: Instant? = null,
        /** The user ticked it, and the core carries it out as soon as the running turn ends. */
        val confirmed: Boolean = false,
        /** Set when the question is about a whole rebuild; [args] then only count it. */
        val draft: DraftRef? = null,
        /** What a yes to a draft does, in a short sentence to read aloud. */
        val spoken: String? = null,
    )

    enum class Fallback { LOCAL, LOCAL_WITH_NOTICE, ERROR }

    /** An action that was tried, and the [result] the model read: data, never a sentence. [ok]: it worked. */
    data class Action(val id: String, val args: JSONObject, val result: JSONObject = JSONObject(), val risk: String = "") {
        val ok: Boolean get() = result.optBoolean("ok")
        /** Anything but a lookup; without a [risk] it counts as one that changes something. */
        val changes: Boolean get() = risk != "read"
        /** It changed something, or nobody can tell: only a clear no ("denied", "not_found") counts as not done. */
        val mayHaveChanged: Boolean get() = changes && (result.opt("ok") != false || result.optString("error") in UNCLEAR)

        private companion object {
            /** What is also said when only the answer got lost: a server may have the new task although it did not say so. */
            val UNCLEAR = setOf("", "failed", "unavailable", "setting_not_restored")
        }
    }

    /**
     * The [actions] tried so far, and what the core's own skills said to them (with their entries). [unknownLevel]: the level set for thinking
     * that the model does not have; it did not think. [personaFellBack]: a part of the user's choice of a character no longer exists, and its
     * default took the place. [historyMarks]: the skills whose data the kept answers hold that the model was told of. [provider]: who was asked, as the settings name it.
     */
    data class Done(
        val actions: List<Action> = emptyList(), val replies: List<CoreReply> = emptyList(), val unknownLevel: String? = null, val personaFellBack: Boolean = false,
        val historyMarks: Set<String> = emptySet(), val provider: JSONObject? = null,
    )

    companion object {
        /** Everything that waits for the user after this result, oldest first; null when the core did not get to say it. */
        fun open(json: JSONObject): List<Question>? = json.optJSONArray("open")?.let(::questions)

        /** Open confirmations as the core lists them (`agent_open`, `open` in every result). */
        fun questions(list: JSONArray): List<Question> = list.rows(::question)

        fun parse(json: JSONObject): AgentResult {
            val reason = json.optString("reason")
            fun texts(name: String) = json.optJSONArray(name)?.let { all -> List(all.length(), all::getString) }.orEmpty()
            val leftOut = texts("guidance_left_out")
            val done = Done(
                json.optJSONArray("done").rows { Action(it.optString("id"), it.optJSONObject("args") ?: JSONObject(), it.optJSONObject("result") ?: JSONObject(), it.optString("risk")) },
                json.optJSONArray("replies").rows { CoreBridge.reply(it) },
                json.optString("unknown_level").ifBlank { null },
                personaFellBack = json.has("persona_fallback"),
                historyMarks = json.optJSONArray("history_marks")?.let { marks -> List(marks.length(), marks::getString) }.orEmpty().toSet(),
                provider = json.optJSONObject("provider"),
            )
            val informed = json.opt("informed") as? Boolean
            return when (json.optString("kind")) {
                "local" -> Local(json.optBoolean("offline"), reason, leftOut)
                "answer" -> Answer(json.optString("text"), json.optBoolean("truncated"), done, reason, informed, leftOut, json.optBoolean("expects_reply"), texts("unheard"))
                "confirm" -> Confirm(question(json), done, reason, informed, leftOut, texts("unheard"))
                "stopped" -> Stopped(json.optString("text").ifBlank { null }, done, reason, informed, leftOut, texts("unheard"))
                "decided" -> Decided(done, reason, leftOut, texts("unheard"))
                else -> Failed(json.optString("error").ifBlank { "protocol" }, when (json.optString("fallback")) {
                    "local" -> Fallback.LOCAL; "local_with_notice" -> Fallback.LOCAL_WITH_NOTICE; else -> Fallback.ERROR
                }, done, reason, leftOut, texts("unheard"))
            }
        }

        private fun question(json: JSONObject) = Question(json.getString("id"), json.optString("action"), json.optJSONObject("args") ?: JSONObject(),
            json.optString("yes_text").ifBlank { null }, json.optBoolean("needs_named"), json.optString("consent").ifBlank { null },
            json.optString("risk"), json.optBoolean("asked", true), json.optLong("opened_at").takeIf { it > 0 }?.let(Instant::ofEpochMilli), json.optBoolean("confirmed"),
            json.optJSONObject("draft")?.let { DraftRef(it.getString("id"), it.optLong("revision"), it.optString("step")) }, json.optString("spoken").ifBlank { null })

        private fun <T> JSONArray?.rows(row: (JSONObject) -> T): List<T> = if (this == null) emptyList() else List(length()) { row(getJSONObject(it)) }
    }
}
