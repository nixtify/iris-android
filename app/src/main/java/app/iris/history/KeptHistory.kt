package app.iris.history

import android.content.Context
import app.iris.core.wellFormed
import app.iris.log.IrisLog
import com.anisync.android.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.History
import java.io.File
import java.time.Instant

/**
 * The conversations, kept by the core in a file among the app's own (`history.db`): they go along to a new phone, never into a cloud
 * backup. What is said is written here line by line, the chat reads it again, and the model reads it from there. When the file cannot
 * be opened, or the user does not want them kept ([saves]), nothing is written: the talk stays in memory until the app ends, and the chat has
 * nothing earlier to show.
 */
class KeptHistory private constructor(private val directory: File, private val context: Context) : ChatHistory {
    /** One line as it is kept: what its answer holds, and who may read it. */
    class Answer(
        val text: String, val byModel: Boolean, val action: String? = null, val informed: Boolean? = null,
        /** The line stays on the phone: no model reads the question or the answer. */
        val local: Boolean = false,
        /** The skills whose data the answer holds, so that a later answer that was told of it is kept as private. */
        val marks: Collection<String> = emptyList(),
        val failed: Boolean = false,
        /** Who wrote it, as the turn's result says; the core keeps it from another provider the conversation is held with. */
        val provider: JSONObject? = null,
    )

    /** A message of the user as it was kept: its place, and the talk it went into; null when that cannot be read. */
    class Kept(val place: Long, val talk: PastTalk?)

    private var opened: History? = null
    @Volatile private var broken = false
    /** How often the user deleted the conversations or changed [saves], so that a line that ran meanwhile knows that its question is gone. */
    @Volatile var deletions = 0
        private set
    /** One thing after the other, so that an answer is written before the next question is, and both before the chat reads. */
    private val inOrder = Dispatchers.IO.limitedParallelism(1)
    private val writing = CoroutineScope(SupervisorJob() + inOrder)

    private val settings = context.getSharedPreferences("iris-history", Context.MODE_PRIVATE)
    /** Whether the user wants the conversations kept. They do until they say otherwise. What is in the file stays there until they delete it. */
    @Volatile var saves = settings.getBoolean(SAVES, true)
        private set

    /** From the next line on. The talk that goes on begins anew for the model: it is in the other place. */
    @Synchronized
    fun save(on: Boolean) {
        if (on == saves) return
        settings.edit().putBoolean(SAVES, on).apply()
        saves = on
        opened = null
        broken = false
        deletions++
    }

    @Synchronized
    fun store(): History? {
        if (opened == null) {
            opened = try {
                if (saves) History.open(directory.path).also { broken = false } else History.inMemory()
            } catch (e: Throwable) {
                // a newer or damaged file, a full disk or no core: not tried again while the app runs
                broken = true
                report("open", e.javaClass.simpleName)
                try { History.inMemory() } catch (e: Throwable) { null.also { report("memory", e.javaClass.simpleName) } }
            }
        }
        return opened
    }

    /** Read by the screen while it draws: it must not wait for [store] opening the file. */
    override val keeps: Boolean get() = saves && !broken

    /**
     * What the user said, before anything is done with it. [provider]: who it may be sent to, as in the settings of a turn, null when it
     * stays on the phone. [hidden]: the chat does not show it. Returns what was kept, null when nothing was.
     */
    suspend fun asked(text: String, provider: JSONObject?, hidden: Boolean = false): Kept? = withContext(inOrder) {
        val request = JSONObject().put("do", "asked").put("text", text).put("provider", provider ?: JSONObject.NULL).put("hidden", hidden)
        val done = apply(request) ?: return@withContext null
        // in the same turn of [inOrder], so that nothing reads the chat between the writing and the caller learning of it
        val talk = if (!keeps) null else try { talk(done.getString("talk")) } catch (e: Exception) { null.also { report("read", e.javaClass.simpleName) } }
        Kept(done.getLong("place"), talk)
    }

    /**
     * What Iris answered to the message at [place], and what the user [said] into the work on it; [answer] is null when nothing was said
     * or shown. Written behind the caller's back: the line that was just shown cannot be called back.
     */
    fun answered(place: Long, answer: Answer?, said: List<String> = emptyList()) {
        writing.launch {
            // before the answer, as it was said; a model reads it between the question and that
            said.forEach { apply(JSONObject().put("do", "asked").put("text", it).put("into", place)) }
            if (answer == null) return@launch
            val request = JSONObject().put("do", "answered").put("to", place).put("text", answer.text).put("by", if (answer.byModel) "model" else "phone")
                .putOpt("action", answer.action).putOpt("informed", answer.informed).putOpt("provider", answer.provider)
                .put("local", answer.local).put("failed", answer.failed).put("marks", JSONArray(answer.marks))
            apply(request)
        }
    }

    /** Deletes every conversation; false when that did not work. It goes through also when the caller is gone meanwhile. */
    suspend fun deleteAll(): Boolean {
        deletions++
        // while nothing is kept, what was kept before is still in the file, and the talk in memory goes as well
        return writing.async { keeps && apply(JSONObject().put("do", "delete_all")) != null && !broken || discard() }.await()
    }

    /** The file cannot be opened or not be emptied: it goes with what is beside it, and the next line begins a new one. */
    @Synchronized
    private fun discard(): Boolean {
        opened = null
        broken = false
        return directory.deleteRecursively()
    }

    override suspend fun talkBefore(place: Long?): PastTalk? = talkIn(JSONObject().put("get", "talk_before").put("place", place ?: JSONObject.NULL))

    override suspend fun talk(id: String): PastTalk? = talkIn(JSONObject().put("get", "talk").put("id", id))

    override suspend fun page(id: String, place: Long?, count: Int): PastPage {
        val page = query(JSONObject().put("get", "page").put("talk", id).put("before", place ?: JSONObject.NULL).put("count", count))
        val messages = page.getJSONArray("messages")
        return PastPage(
            (0 until messages.length()).map(messages::getJSONObject).mapNotNull { message ->
                val byUser = message.getBoolean("by_user")
                // the words of others are not kept: an answer that was made of them says so instead
                val text = message.getString("text").ifBlank { if (!byUser && message.optString("omitted") == "private") context.getString(R.string.history_not_kept) else "" }
                if (text.isBlank()) null else PastMessage(message.getLong("place"), byUser, text, Instant.ofEpochMilli(message.getLong("at")))
            },
            page.getBoolean("earlier"),
        )
    }

    private suspend fun talkIn(request: JSONObject): PastTalk? {
        val talk = query(request).optJSONObject("talk") ?: return null
        return PastTalk(
            talk.getString("id"), Instant.ofEpochMilli(talk.getLong("started_at")),
            if (talk.has("title")) talk.getString("title") else null, if (talk.has("topic")) talk.getString("topic") else null,
        )
    }

    private suspend fun query(request: JSONObject): JSONObject = withContext(inOrder) {
        val history = checkNotNull(store()) { "no history" }
        JSONObject(history.query(request.toString().wellFormed())).also { check(it.getBoolean("ok")) { "history: ${it.optString("error")}" } }
    }

    /** The answer of the core, or null when nothing was changed. */
    private fun apply(request: JSONObject): JSONObject? {
        val history = store() ?: return null
        return try {
            val result = JSONObject(history.apply(request.toString().wellFormed()))
            // a line whose talk was deleted meanwhile is meant to be gone
            if (result.getBoolean("ok")) result else null.also { report(request.getString("do"), result.optString("error") + " " + result.optString("rule")) }
        } catch (e: Throwable) {
            null.also { report(request.getString("do"), e.javaClass.simpleName) }
        }
    }

    /** Codes and classes only: a message may quote what was said. */
    private fun report(what: String, why: String) = IrisLog.w("History", "$what failed: ${why.trim()}")

    companion object {
        private const val SAVES = "saves"
        private var one: KeptHistory? = null

        /** The one history of the app. */
        @Synchronized
        fun of(context: Context): KeptHistory {
            val directory = File(context.applicationContext.filesDir, "history")
            return one?.takeIf { it.directory == directory } ?: KeptHistory(directory, context.applicationContext).also { one = it }
        }
    }
}
