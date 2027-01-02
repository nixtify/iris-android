package app.iris.core

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.agent.AgentHttp
import app.iris.agent.AgentParts
import app.iris.agent.host.HostActions
import app.iris.brain.BrainRuntime
import app.iris.history.KeptHistory
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.TimerSequence
import app.iris.local.RingFinding
import app.iris.log.IrisLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.History
import uniffi.iris_ffi.IrisCore
import java.time.ZoneId

/** Where a reminder is kept: "local" (Iris), "tasks" (CalDAV list), "calendar", or "both". The core reads it as the setting `reminder.destination`. */
object CoreChoice {
    private fun prefs(context: Context) = context.getSharedPreferences("iris-local", Context.MODE_PRIVATE)
    fun destination(context: Context): String = prefs(context).getString("reminder.destination", "local") ?: "local"
    fun setDestination(context: Context, value: String) { prefs(context).edit().putString("reminder.destination", value).apply() }
}

/** What the core answered, in the app's own types. */
class CoreReply(
    val text: String, val ok: Boolean, val skill: String, val intent: String, val entries: List<LocalEntry>, val cardTitle: String,
    /** The core asked a question of its own (a confirmation); the answer goes back to the core. */
    val asks: Boolean = false,
    /** Timers and reminders this sentence planned that will not ring as asked. */
    val rings: List<RingFinding> = emptyList(),
    /** The core was handed the notifications of other apps for this sentence: the text may hold their words. */
    val readOut: Boolean = false,
)

/** The Rust core (core/ in this repository), loaded on first use. */
object CoreBridge {
    @Volatile private var parts: AgentParts? = null
    private val core: IrisCore? get() = parts?.core
    private var broken = false
    /** The core was given the notes and the lists ([CoreWorkspace]); until then it offers no action that needs them. */
    private var hasWorkspace = false
    /** The kept conversations the core was given. */
    private var history: History? = null
    private val rings = RingNotes()

    /** Whether a skill of the core is waiting for an answer (the microphone should open again). */
    @Synchronized
    fun awaitingAnswer(): Boolean = try { core?.awaitsAnswer() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** Something other than the core answered: its "say that again" and "do that again" must not reach back past it. */
    @Synchronized
    fun answeredElsewhere() {
        try { core?.answeredElsewhere() } catch (e: Throwable) { unavailable(e) }
    }

    /**
     * The app carried out an action itself, without the core ("ruf Alex an" while the phone answers): "rückgängig" means this from now on,
     * and the core says that it cannot take it back instead of taking back what came before. [action] and [args] are named as in the core's
     * registry. To be called right after the action: a line the user ends has still done it. The core is loaded for it, because it may know
     * older requests from before a restart. It writes this down, so never on the caller's thread, and waits for a running answer, so outside
     * this object's lock.
     */
    suspend fun actedElsewhere(context: Context, action: String, vararg args: Pair<String, Any?>) = withContext(NonCancellable + Dispatchers.IO) {
        try { agent(context)?.core?.actedElsewhere(action, JSONObject(mapOf(*args)).toString()) } catch (e: Throwable) { unavailable(e) }
        Unit
    }

    /** The user dismissed the question the core waits on: it goes, and only it. Entries and running timers stay. */
    @Synchronized
    fun cancelQuestion(): Boolean = try { core?.cancelQuestion() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** What the model asked and the user has not answered (`agent_open`, a JSON list), or null without a core. Waits for nothing, so the screen may ask. */
    fun openConfirmations(): String? = try { core?.agentOpen() } catch (e: Throwable) { unavailable(e); null }

    /** The user dismissed the confirmation [id]. It counts at once, also while a turn runs, and waits for nothing. */
    fun cancelConfirmation(id: String): String? = try { core?.agentCancel(id) } catch (e: Throwable) { unavailable(e); null }

    /** Tests write calendar events here instead of to a device calendar. */
    @VisibleForTesting
    var eventWriterForTests: ((JSONObject) -> String?)? = null

    /** What time the core is told; ten minutes make an open question lapse. */
    @VisibleForTesting internal var clockForTests: (() -> Long)? = null

    /** Tests put the model's server here before the core is loaded. */
    @VisibleForTesting internal var modelClientForTests: OkHttpClient? = null

    /** The one core of the app, made on first use and told where the trained network is. */
    private fun engine(context: Context): IrisCore = parts(context).core

    private fun parts(context: Context): AgentParts = (parts ?: load(context)).also {
        if (!hasWorkspace) CoreWorkspace.whole(context)?.let { file ->
            it.core.setWorkspace(file); hasWorkspace = true
            // the panel shows a rebuild before it happens; a draft from before a restart is asked about again from here on
            it.core.showDrafts(if (java.util.Locale.getDefault().language == "de") "de" else "en")
        }
        // another one than before after the file was thrown away
        KeptHistory.of(context).store()?.let { now -> if (now !== history) { it.core.setHistory(now); history = now } }
    }

    private fun load(context: Context): AgentParts {
        val app = context.applicationContext
        val actions = HostActions(app)
        val http = modelClientForTests?.let { AgentHttp(app, it) } ?: AgentHttp(app)
        val core = IrisCore(WellFormedPhone(WatchedPhone(AndroidPhone(app, actions, rings)) { actions.turn }))
        core.setHttp(http)
        BrainFiles.dir(app)?.let { dir -> core.setBrain(dir.absolutePath, BrainFiles.library()) }
        return AgentParts(core, http, actions).also { parts = it }
    }

    /**
     * The core and the app's sides of a turn, for [app.iris.agent.AgentTurns] alone, or null when the core cannot be loaded. A turn runs
     * outside this object's lock: it takes as long as the model does, and the questions the screen asks here must not wait for it.
     */
    @Synchronized
    internal fun agent(context: Context): AgentParts? = if (broken) null else try { parts(context) } catch (e: Throwable) { unavailable(e); null }

    /** A reminder just rang (the app's scheduler did it): the core remembers it for "erinnere mich in 10 Minuten nochmal". */
    @Synchronized
    fun rang(context: Context, id: String) {
        if (broken) return
        try {
            engine(context).rang(id)
        } catch (e: Throwable) { unavailable(e) }
    }

    /** What the network makes of a sentence (JSON of `IrisCore.understand`), or null when it cannot run. */
    @Synchronized
    fun understand(context: Context, brainContext: String, text: String): String? {
        if (broken) return null
        return try { engine(context).understand(text.wellFormed(), brainContext.wellFormed()) } catch (e: Throwable) { unavailable(e); null }
    }

    /** Loads the network now. False when it cannot be loaded. */
    @Synchronized
    fun warmUp(context: Context): Boolean {
        if (broken) return false
        return try { engine(context).warmUp() } catch (e: Throwable) { unavailable(e); false }
    }

    @Synchronized
    fun releaseBrain() { try { core?.releaseBrain() } catch (e: Throwable) { unavailable(e) } }

    @Synchronized
    fun brainLoaded(): Boolean = try { core?.brainLoaded() ?: false } catch (e: Throwable) { unavailable(e); false }

    /** Why the network could not be loaded, if it could not (no sentence content, only the kind of failure). */
    @Synchronized
    fun brainError(context: Context): String? = if (broken) "core unavailable" else try { engine(context).brainError() } catch (e: Throwable) { unavailable(e); e.javaClass.simpleName }

    private fun unavailable(e: Throwable) {
        IrisLog.w("Core", "rust core unavailable: ${e.javaClass.simpleName}: ${e.message?.take(120)}")
        giveUp(e)
    }

    /** A turn that ran outside this object's lock ended with [e]. The class, not the message: a message may quote what the user said. */
    @Synchronized
    internal fun agentFailed(e: Throwable) {
        IrisLog.w("Agent", "the core failed in a turn: ${e.javaClass.simpleName}")
        giveUp(e)
    }

    /**
     * After a panic the locks the core held stay unusable, and every later call would fail as well: the next one gets a new core. What
     * the old one remembered (open questions, the list talked about last) is gone; entries and timers are the app's and stay.
     */
    private fun giveUp(e: Throwable) {
        if (e is LinkageError) broken = true
        if (e is InternalException) reset()
    }

    /** Drops the loaded core and everything it remembers. */
    @Synchronized
    internal fun reset() { parts = null; history = null; hasWorkspace = false; CoreWorkspace.forget() }

    /** The core's answer, or null when it is not available or did not claim the sentence. "Rückgängig" reaches back to [beganAt] at most, where the conversation began. */
    fun ask(context: Context, text: String, lang: String, beganAt: Long? = null): CoreReply? = run(context) { beganAt?.let(it::conversationBegan); it.process(text.wellFormed(), lang) }

    @Synchronized
    private fun run(context: Context, call: (IrisCore) -> String): CoreReply? {
        if (broken) return null
        return try {
            val engine = engine(context)
            rings.begin()
            val readBefore = WatchedPhone.readOuts.get()
            val json = JSONObject(call(engine))
            // the core's own classifier may have loaded the network for this sentence: its idle time starts again
            if (engine.brainLoaded()) BrainRuntime.used()
            if (json.getString("kind") == "unhandled") null else reply(json, rings.end(context), readOut = WatchedPhone.readOuts.get() != readBefore)
        } catch (e: Throwable) {
            // A missing or broken native library must never take the assistant down: the Kotlin path answers.
            unavailable(e); null
        }
    }

    /** A reply of the core's skills, as `process` and the `replies` of a turn give it. */
    internal fun reply(json: JSONObject, rings: List<RingFinding> = emptyList(), readOut: Boolean = false): CoreReply {
        val card = json.optJSONObject("card")
        val entries = when (card?.optString("type")) {
            "entries" -> card.getJSONArray("items").let { a -> List(a.length()) { entryOf(a.getJSONObject(it)) } }
            "timer" -> listOf(entryOf(card.getJSONObject("entry")))
            else -> emptyList()
        }
        return CoreReply(json.getString("text"), json.getString("kind") != "failed", json.optString("skill"), json.optString("intent"), entries, card?.optString("title").orEmpty(),
            asks = json.getString("kind") == "question", rings = rings, readOut = readOut)
    }

    internal fun entryOf(o: JSONObject) = LocalEntry(
        id = o.getString("id"), kind = EntryKind.valueOf(o.getString("kind")), title = o.getString("title"),
        collection = o.optString("collection"), dueAt = if (o.isNull("due_at")) null else o.getLong("due_at"),
        zone = o.optString("zone").ifBlank { ZoneId.systemDefault().id }, repeat = o.optString("repeat"), pending = o.optBoolean("pending", true),
        createdAt = o.optLong("created_at"), remainingMs = o.optLong("remaining_ms"), durationMs = o.optLong("duration_ms"),
        sequence = o.optJSONObject("sequence")?.let(TimerSequence::of),
    )

    internal fun json(e: LocalEntry): JSONObject = JSONObject()
        .put("id", e.id).put("kind", e.kind.name).put("title", e.title).put("collection", e.collection)
        .put("due_at", e.dueAt ?: JSONObject.NULL).put("zone", e.zone).put("repeat", e.repeat).put("pending", e.pending)
        .put("created_at", e.createdAt).put("remaining_ms", e.remainingMs).put("duration_ms", e.durationMs)
        .apply { e.sequence?.let { put("sequence", it.json()) } }
}
