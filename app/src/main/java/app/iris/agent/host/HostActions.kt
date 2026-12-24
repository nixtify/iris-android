package app.iris.agent.host

import android.content.Context
import app.iris.agent.AgentEvent
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.Prepared
import app.iris.log.IrisLog
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/** An action that has no capability yet: the core's checked arguments in, the data for the model out. */
internal typealias HostAction = suspend HostTurn.(HostArgs) -> JSONObject
/** What such an action is about, before it happens. */
internal typealias HostPreparation = suspend HostTurn.(HostArgs) -> Prepared

/**
 * The phone's own actions as the model calls them (`exec = "host"` in the core's `modules`, `Phone::call`). Each goes to the
 * same service a spoken request reaches, with its permission checks; the model gets plain data (the contract is the table "What
 * the phone returns" in the core's docs/AI_INTEGRATION.md) and the app shows its usual card with the answer. An action that needs
 * the user's yes was confirmed before it gets here.
 *
 * An action belongs to a capability ([Capabilities]); [forwarded] holds the ones that have not moved there yet (0.4c).
 *
 * Lookups arrive from several threads at once: a call takes the current [turn] once at its start, and what the areas share is
 * either immutable or made for concurrent use.
 */
internal class HostActions(
    context: Context,
    capabilities: Lazy<Capabilities> = lazy { Capabilities.of(context) },
) {
    private val capabilities by capabilities
    private val knowledge = KnowledgeActions(context.applicationContext)
    private val anime = AnimeActions(context.applicationContext)
    private val forwardedActions: Map<String, HostAction> = knowledge.actions + anime.actions
    private val preparations: Map<String, HostPreparation> = knowledge.preparations + anime.preparations
    private val fallback = context.applicationContext

    @Volatile private var running: HostTurn = HostTurn(fallback, "de")
    private val ahead = ThreadLocal<HostTurn?>()

    /** The turn whose actions run now. */
    var turn: HostTurn
        get() { ahead.get()?.let { turn = it }; return running }
        set(value) { ahead.remove(); running = value }

    /**
     * Runs [call], a turn of the core for [host]. The core may let it wait for the turn before it, whose actions still belong to that one:
     * [host] takes over with the first thing the core wants on this thread. Lookups come from other threads, but never before that.
     */
    fun <T> during(host: HostTurn, call: () -> T): T {
        ahead.set(host); underway[host.id] = host
        try { return call() } finally { ahead.remove(); underway.remove(host.id) }
    }

    /** The turns the core is busy with: one runs, and ticks wait behind it. */
    private val underway = ConcurrentHashMap<String, HostTurn>()

    /** An event of the core's (JSON), for the turn it names. That may be over: then nobody hears it. */
    fun hear(event: String) { AgentEvent.parse(JSONObject(event))?.let { underway[it.turn]?.hear(it) } }

    /** The ids of the actions that have no capability yet. */
    val forwarded: Set<String> get() = forwardedActions.keys

    /**
     * Carries out [action] with [args] (a JSON object). [consent]: the online service the user's yes to this call also allows. Never
     * throws: what goes wrong is `{"ok":false,"error":...}`. Once the turn is over, no action begins ([goesOn] is the exception).
     */
    fun call(action: String, args: String, consent: String? = null): String {
        val turn = turn
        if (turn.stopped && !turn.goesOn(action)) return failure("failed").toString()
        return try {
            val json = JSONObject(args)
            val given = HostArgs(json, turn.locale, consent)
            val run = forwardedActions[action]
            runBlocking { turn.during(action, json.toString()) { if (run != null) turn.run(given) else turn.carryOut(action, given) } }
        } catch (_: CancellationException) {
            // the turn is over; an exception must not reach the core, and nobody reads this answer
            failure("failed")
        } catch (e: Exception) {
            // the class, not the message: a message may quote what the user said
            IrisLog.w("Agent", "phone action $action failed: ${e.javaClass.simpleName}")
            failure("failed")
        }.toString()
    }

    /**
     * "Open the gallery and turn the torch on": the gallery covers the chat, and that ends the turn. What the same answer of the model
     * still asks for is carried out all the same, until the user ends the turn. Lookups are not: nobody reads what they find.
     */
    private fun HostTurn.goesOn(action: String): Boolean = coveredByItsApp && !capabilities.endsWithTurn(action)

    /** Has the capability do it: its cards are the user's, its data the model's. */
    private suspend fun HostTurn.carryOut(action: String, args: HostArgs): JSONObject {
        val result = if (goesOn(action)) capabilities.run(action, args) else stoppable { capabilities.run(action, args) }
        if (result is HostResult.Ok && result.leaves) leave(result.cards) else result.cards.forEach(::show)
        return result.json()
    }

    /** What [action] with [args] is about, before it happens; changes nothing (`Phone::prepare`). When that fails nobody is asked and nothing is done. */
    fun prepare(action: String, args: String): String {
        val turn = turn
        return try {
            val json = JSONObject(args).also { turn.preparing(action, it) }
            val given = HostArgs(json, turn.locale)
            val look = preparations[action]
            suspend fun looked() = if (look != null) turn.look(given) else if (action in forwardedActions) Prepared.Ready() else capabilities.prepare(action, given)
            val prepared = runBlocking { if (turn.goesOn(action)) looked() else turn.stoppable { looked() } }
            // several fit the name: the user sees them while the model asks which
            if (prepared is Prepared.Refused) prepared.cards.forEach(turn::show)
            prepared.json()
        } catch (_: CancellationException) {
            failure("failed")   // the turn is over, and so is the question
        } catch (e: Exception) {
            IrisLog.w("Agent", "looking at $action failed: ${e.javaClass.simpleName}")
            failure("failed")
        }.toString()
    }
}
