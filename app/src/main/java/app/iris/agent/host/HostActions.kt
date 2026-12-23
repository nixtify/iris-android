package app.iris.agent.host

import android.content.Context
import app.iris.log.IrisLog
import app.iris.skills.UntisService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/** One of the phone's own actions: the core's checked arguments in, the data for the model out. */
internal typealias HostAction = suspend HostTurn.(HostArgs) -> JSONObject

/**
 * The phone's own actions as the model calls them (`exec = "host"` in the core's `modules`, `Phone::call`). Each goes to the
 * same service a spoken request reaches, with its permission checks; the model gets plain data (the contract is the table "What
 * the phone returns" in the core's docs/AI_INTEGRATION.md) and the app shows its usual card with the answer. An action that needs
 * the user's yes was confirmed before it gets here.
 *
 * Lookups arrive from several threads at once: a call takes the current [turn] once at its start, and what the areas share is
 * either immutable or made for concurrent use.
 */
class HostActions(context: Context, untis: UntisService = UntisService(context.applicationContext)) {
    private val offered = OfferedChoices()
    private val launch = LaunchActions(context.applicationContext, offered)
    private val knowledge = KnowledgeActions(context.applicationContext, offered)
    private val actions: Map<String, HostAction> = buildMap {
        for (area in listOf(launch.actions, knowledge.actions, DeviceActions(context.applicationContext).actions, DayActions(context.applicationContext).actions,
            SchoolActions(untis).actions, AnimeActions(context.applicationContext).actions)) putAll(area)
    }
    private val fallback = context.applicationContext

    /** The turn whose actions run now. */
    @Volatile var turn: HostTurn = HostTurn(fallback, "de")

    /** The ids of every action the phone can carry out. */
    val ids: Set<String> get() = actions.keys

    /** Carries out [action] with [args] (a JSON object). Never throws: what goes wrong is `{"ok":false,"error":...}`. */
    fun call(action: String, args: String): String {
        val run = actions[action] ?: return failure("unknown_action").toString()
        val turn = turn
        return try {
            val given = JSONObject(args)
            runBlocking { turn.during(action, given.toString()) { turn.run(HostArgs(given)) } }
        } catch (_: CancellationException) {
            failure("failed")
        } catch (e: Exception) {
            // the class, not the message: a message may quote what the user said
            IrisLog.w("Agent", "phone action $action failed: ${e.javaClass.simpleName}")
            failure("failed")
        }.toString()
    }

    /** Whether this call must wait for the user's yes although its action does not always need one. */
    fun asksFirst(action: String, args: String): Boolean = try {
        val a = HostArgs(JSONObject(args))
        when (action) {
            "favorite.run" -> launch.asksFirst(a)
            "lyrics.show" -> knowledge.lyricsAskFirst()
            // What the model read in this turn (a message, a web page) may tell it to remember something, and what is remembered goes along
            // with every later request. So the memory never grows without the user's yes.
            "memory.remember" -> true
            else -> false
        }
    } catch (e: Exception) {
        IrisLog.w("Agent", "asking first for $action failed: ${e.javaClass.simpleName}")
        true   // in doubt the user is asked
    }
}
