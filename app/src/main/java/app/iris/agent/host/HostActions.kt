package app.iris.agent.host

import android.content.Context
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.log.IrisLog
import app.iris.skills.UntisService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/** An action that has no capability yet: the core's checked arguments in, the data for the model out. */
internal typealias HostAction = suspend HostTurn.(HostArgs) -> JSONObject

/**
 * The phone's own actions as the model calls them (`exec = "host"` in the core's `modules`, `Phone::call`). Each goes to the
 * same service a spoken request reaches, with its permission checks; the model gets plain data (the contract is the table "What
 * the phone returns" in the core's docs/AI_INTEGRATION.md) and the app shows its usual card with the answer. An action that needs
 * the user's yes was confirmed before it gets here.
 *
 * An action belongs to a capability ([Capabilities]); [forwarded] holds the ones that have not moved there yet (0.4a to c).
 *
 * Lookups arrive from several threads at once: a call takes the current [turn] once at its start, and what the areas share is
 * either immutable or made for concurrent use.
 */
internal class HostActions(
    context: Context,
    untis: UntisService = UntisService(context.applicationContext),
    capabilities: Lazy<Capabilities> = lazy { Capabilities.of(context) },
) {
    private val capabilities by capabilities
    private val offered = OfferedChoices()
    private val launch = LaunchActions(context.applicationContext, offered)
    private val knowledge = KnowledgeActions(context.applicationContext, offered)
    private val forwardedActions: Map<String, HostAction> = buildMap {
        for (area in listOf(launch.actions, knowledge.actions, DeviceActions(context.applicationContext).actions, DayActions(context.applicationContext).actions,
            SchoolActions(untis).actions, AnimeActions(context.applicationContext).actions)) putAll(area)
    }
    private val fallback = context.applicationContext

    /** The turn whose actions run now. */
    @Volatile var turn: HostTurn = HostTurn(fallback, "de")

    /** The ids of the actions that have no capability yet. */
    val forwarded: Set<String> get() = forwardedActions.keys

    /** Carries out [action] with [args] (a JSON object). Never throws: what goes wrong is `{"ok":false,"error":...}`. Once the turn is over, no action begins ([goesOn] is the exception). */
    fun call(action: String, args: String): String {
        val turn = turn
        if (turn.stopped && !turn.goesOn(action)) return failure("failed").toString()
        return try {
            val json = JSONObject(args)
            val given = HostArgs(json, turn.locale)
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
     * "Open the gallery and turn the torch on": the gallery covers the chat, and the chat ends the turn. That was Iris, not the user, so
     * what the same answer of the model still asks for is carried out. Lookups are not: nobody reads what they find.
     */
    private fun HostTurn.goesOn(action: String): Boolean = left && !capabilities.endsWithTurn(action)

    /** Has the capability do it: its cards are the user's, its data the model's. */
    private suspend fun HostTurn.carryOut(action: String, args: HostArgs): JSONObject {
        capabilities.status(action)?.let(::status)
        val result = if (goesOn(action)) capabilities.run(action, args) else stoppable { capabilities.run(action, args) }
        val leaves = result is HostResult.Ok && result.leaves
        result.cards.forEach { if (leaves) showLeaving(it) else show(it) }
        return result.json()
    }

    /** Whether this call must wait for the user's yes although its action does not always need one. */
    fun asksFirst(action: String, args: String): Boolean = try {
        val turn = turn
        val a = HostArgs(JSONObject(args), turn.locale)
        when (action) {
            "favorite.run" -> launch.asksFirst(a)
            "lyrics.show" -> knowledge.lyricsAskFirst()
            // What the model read in this turn (a message, a web page) may tell it to remember something, and what is remembered goes along
            // with every later request. So the memory never grows without the user's yes.
            "memory.remember" -> true
            else -> action !in forwardedActions && runBlocking { if (turn.goesOn(action)) capabilities.asksFirst(action, a) else turn.stoppable { capabilities.asksFirst(action, a) } }
        }
    } catch (_: CancellationException) {
        true   // the turn is over, and so is the question
    } catch (e: Exception) {
        IrisLog.w("Agent", "asking first for $action failed: ${e.javaClass.simpleName}")
        true   // in doubt the user is asked
    }
}
