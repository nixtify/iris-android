package app.iris.agent

import android.content.Context
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.LineEnd
import app.iris.brain.BrainRuntime
import app.iris.core.CoreBridge
import app.iris.core.wellFormed
import app.iris.log.IrisLog
import app.iris.usage.UsageMeter
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.iris_ffi.Interjection
import uniffi.iris_ffi.IrisCore

/** The core with the app's sides of a turn: who carries its requests, who runs its actions. */
internal class AgentParts(val core: IrisCore, val http: AgentHttp, val actions: HostActions)

/**
 * Runs the core's turns one after the other. The core holds a lock for as long as a turn runs, and every call about a turn waits for
 * it, so none of them is made from the caller's thread: a caller only suspends. A tick is the exception to the order here: the core has
 * to know of it while a turn runs, and lets it wait itself.
 *
 * A turn that is cancelled stops its request to the model and its lookups; an action that changes something and already runs is
 * finished, because half an action is worse than a late answer. The cancelled caller returns when the core let go, and only then the
 * next turn begins. What the turn still wants to ask by then is closed: nobody has seen it, so no yes can mean it. For the same reason a
 * request waits for the ticks before it: the model may ask something new after one, and that must not be open when the core gets a "yes"
 * the user said earlier.
 *
 * [opened] gets what is open after each turn, from any thread; null when the core failed and did not say. [spent] gets each of the core's
 * results for what it took, also one nobody waits for any more, with the id of the question that was ticked before it.
 */
internal class AgentTurns(
    private val opened: (List<AgentResult.Question>?) -> Unit = {}, private val spent: (JSONObject, String?) -> Unit = { _, _ -> }, private val load: () -> AgentParts?,
) {
    constructor(context: Context, opened: (List<AgentResult.Question>?) -> Unit) : this(opened, { result, tick -> UsageMeter.turn(context, result, tick) }, { CoreBridge.agent(context) })

    private val one = Mutex()
    /** The ticks the core is not done with. Its monitor also guards [entering]. */
    private val ticks = mutableSetOf<Running>()
    /** The turns the core has, or is about to get. */
    private val underway = ConcurrentHashMap<HostTurn, Running>()
    /** A request is about to go to the core, which a tick must not get ahead of: it goes as soon as this completes. */
    private var entering: CompletableDeferred<Unit>? = null
    /** The core's calls outlive the caller that started them. */
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** A turn the core is busy with, or will be. [result] is null when the core cannot be loaded. */
    class Running internal constructor(internal val sending: AgentHttp.Sending) {
        internal lateinit var result: Deferred<AgentResult?>
        @Volatile internal var core: IrisCore? = null
    }

    /**
     * One request (`agent_turn`), or null when the core cannot be loaded. [first] runs when every tick before it is over and the core has
     * asked what it had to ask: what is open then and was never shown has to be closed there.
     */
    suspend fun turn(request: JSONObject, host: HostTurn, first: () -> Unit = {}): AgentResult? = one.withLock {
        host.end = currentCoroutineContext()[LineEnd]
        val enters = CompletableDeferred<Unit>()
        while (true) (synchronized(ticks) { ticks.firstOrNull().also { if (it == null) entering = enters } } ?: break).result.join()
        try {
            first()
            await(start(host) { enters.complete(Unit); it.agentTurn(request.put("turn", host.id).toString().wellFormed()) }, host::stop)
        } finally { synchronized(ticks) { entering = null }; enters.complete(Unit) }
    }

    /**
     * The user ticked the question [id] (`agent_confirm`). Returns at once: the core notes the tick although a turn may be running, and
     * carries the action out right after that one. [done]: it was carried out, and the model is told. [over] gets the result as soon as it
     * is there, before anyone waits for it.
     */
    fun confirm(id: String, host: HostTurn, done: () -> Unit, over: (AgentResult) -> Unit): Running = synchronized(ticks) {
        start(host, done, over, after = entering, tick = id) { it.agentConfirm(id, true, host.id) }.also { tick ->
            ticks += tick
            tick.result.invokeOnCompletion { synchronized(ticks) { ticks -= tick } }
        }
    }

    /** What came of a tick. When the caller is cancelled the action is carried out all the same, only the model is not asked further. */
    suspend fun await(tick: Running): AgentResult? = await(tick) {}

    /**
     * The user says [text] while the turn of [host] runs. Suspends while the call is still on its way into the core, or too much is waiting
     * there already. [Interjection.REFUSED]: the turn is over, and nobody has heard it. Null: the core is not to get the turn yet, or had it.
     */
    suspend fun interject(host: HostTurn, text: String, stops: () -> Unit = {}): Interjection? {
        val running = underway[host] ?: return null
        // as the core gets it, which is what it gives back should nobody have heard it
        val words = text.wellFormed()
        while (running.result.isActive) {
            running.core?.let { core ->
                // first, because the turn may be over right after the core has it
                host.interjections += words
                val said = try { core.agentInterject(host.id, words) } catch (e: Throwable) { CoreBridge.agentFailed(e); Interjection.REFUSED }
                // [stops] first: what waits behind this turn has to be stopped before this one makes room
                if (said == Interjection.STOPS) { stops(); halt(running, host) }
                if (said != Interjection.REFUSED) return said
                host.interjections.removeAt(host.interjections.lastIndex)
            }
            delay(AGAIN_MS)
        }
        return Interjection.REFUSED
    }

    /**
     * The user stops the work of [host]: an action that changes something is finished, nothing begins after it, and Iris says how far she
     * got. A second time she does not say that either. False: the core does not have the turn yet, so whoever waits for it is cancelled.
     */
    suspend fun stop(host: HostTurn): Boolean {
        val running = underway[host] ?: return false
        val core = running.core ?: return false
        // the call may be on its way into the core at this moment: then it is known there a little later
        while (running.result.isActive) {
            if (runCatching { core.agentStop(host.id) }.getOrDefault(false)) { halt(running, host); break }
            delay(AGAIN_MS)
        }
        return true
    }

    /** What the core cannot end itself: lookups on the phone, and a request that has brought nothing yet. */
    private fun halt(running: Running, host: HostTurn) { host.halt(); running.sending.breakOff() }

    /** Nobody waits for what comes of the [tick] any more. The action is carried out, but the model is not asked, and what it asks is closed. */
    fun leave(tick: Running) { tick.sending.stop(); calls.launch { closeUnseen(tick) } }

    /** [asks]: the turn asks the model now. [after]: it goes to the core once this is complete. [tick]: the question it goes on from. */
    private fun start(host: HostTurn, asks: () -> Unit = {}, over: (AgentResult) -> Unit = {}, after: Deferred<Unit>? = null, tick: String? = null, call: (IrisCore) -> String): Running {
        lateinit var parts: AgentParts
        val running = Running(AgentHttp.Sending { parts.actions.turn = host; asks() })
        running.result = calls.async {
            parts = load() ?: return@async null
            running.core = parts.core
            host.endInCore = { runCatching { parts.core.agentStop(host.id) } }
            after?.await()
            parts.actions.during(host) { parts.http.during(running.sending) { carriedOut(parts, host, over, tick, call) } }
        }
        underway[host] = running
        running.result.invokeOnCompletion { underway -= host }
        return running
    }

    private suspend fun await(running: Running, stop: () -> Unit): AgentResult? = try {
        running.result.await()
    } catch (e: CancellationException) {
        running.sending.stop(); stop()
        withContext(NonCancellable) { calls.launch { closeUnseen(running) }.join() }
        throw e
    }

    private suspend fun closeUnseen(running: Running) {
        val unseen = running.result.await() as? AgentResult.Confirm ?: return
        runCatching { running.core?.agentCancel(unseen.question.id) }.onFailure(CoreBridge::agentFailed)
    }

    /** The core's answer. When the core itself fails, the phone takes the request, unless a part of it was carried out already. */
    private fun carriedOut(parts: AgentParts, host: HostTurn, over: (AgentResult) -> Unit, tick: String?, call: (IrisCore) -> String): AgentResult = try {
        val answer = JSONObject(call(parts.core))
        spent(answer, tick)
        AgentResult.parse(answer).also {
            // first, so that a question that came too late stays to say so when the core does not list it any more
            over(it)
            opened(AgentResult.open(answer))
            // the core may have loaded the network to judge this request: its idle time starts again
            if (CoreBridge.brainLoaded()) BrainRuntime.used()
            if (it.leftOut.isNotEmpty()) IrisLog.i("Agent", "no room for the guidance of ${it.leftOut.joinToString()}")
        }
    } catch (e: Throwable) {
        CoreBridge.agentFailed(e)
        opened(null)
        // after a sentence of the user's the phone does not take over: the request as it was may be taken back by now
        val phoneMay = !host.acted && !host.stored && host.interjections.isEmpty()
        AgentResult.Failed(CORE_FAILED, if (phoneMay) AgentResult.Fallback.LOCAL else AgentResult.Fallback.ERROR, AgentResult.Done(), CORE_FAILED)
    }

    companion object {
        /** The error of a turn that ended because the core failed, not the model. */
        const val CORE_FAILED = "core_failed"
        private const val AGAIN_MS = 10L
    }
}
