package app.iris.agent

import android.content.Context
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.LineEnd
import app.iris.brain.BrainRuntime
import app.iris.core.CoreBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.iris_ffi.IrisCore

/** The core with the app's sides of a turn: who carries its requests, who runs its actions. */
internal class AgentParts(val core: IrisCore, val http: AgentHttp, val actions: HostActions)

/**
 * Runs the core's turns one after the other. The core holds a lock for as long as a turn runs, and every call about a turn waits for
 * it, so none of them is made from the caller's thread: a caller only suspends.
 *
 * A turn that is cancelled stops its request to the model and its lookups; an action that changes something and already runs is
 * finished, because half an action is worse than a late answer. The cancelled caller returns when the core let go, and only then the
 * next turn begins.
 */
internal class AgentTurns(private val load: () -> AgentParts?) {
    constructor(context: Context) : this({ CoreBridge.agent(context) })

    private val one = Mutex()
    /** The core's calls outlive the caller that started them. */
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Counts the turns: a question is only dropped while its turn is still the last one. */
    @Volatile private var begun = 0

    /** One request (`agent_turn`), or null when the core cannot be loaded. [sending] is called when a request goes out to the model. */
    suspend fun turn(request: JSONObject, host: HostTurn, sending: () -> Unit = {}): AgentResult? = run(host, sending) { it.agentTurn(request.toString()) }

    /** The user's answer to the action the last turn asked about (`agent_confirm`). */
    suspend fun confirm(yes: Boolean, host: HostTurn, sending: () -> Unit = {}): AgentResult? = run(host, sending) { it.agentConfirm(yes) }

    /** The action the last turn asked about is not wanted any more. Returns at once; a turn that begins before the core heard of it replaces the question anyway. */
    fun drop() {
        val asked = begun
        calls.launch { one.withLock { if (begun == asked) try { load()?.core?.agentCancel() } catch (e: Throwable) { CoreBridge.agentFailed(e) } } }
    }

    private suspend fun run(host: HostTurn, sending: () -> Unit, call: (IrisCore) -> String): AgentResult? = one.withLock {
        begun++
        val parts = withContext(Dispatchers.IO) { load() } ?: return null
        host.end = currentCoroutineContext()[LineEnd]
        parts.actions.turn = host
        parts.http.begin { host.text.working(); sending() }
        val running = calls.async { carriedOut(parts, host, call) }
        try {
            running.await()
        } catch (e: CancellationException) {
            parts.http.stop(); host.stop()
            withContext(NonCancellable) { running.join() }
            throw e
        }
    }

    /** The core's answer. When the core itself fails, the phone takes the request, unless a part of it was carried out already. */
    private fun carriedOut(parts: AgentParts, host: HostTurn, call: (IrisCore) -> String): AgentResult = try {
        AgentResult.parse(JSONObject(call(parts.core))).also {
            // the core may have loaded the network to judge this request: its idle time starts again
            if (CoreBridge.brainLoaded()) BrainRuntime.used()
        }
    } catch (e: Throwable) {
        CoreBridge.agentFailed(e)
        AgentResult.Failed(CORE_FAILED, if (host.acted) AgentResult.Fallback.ERROR else AgentResult.Fallback.LOCAL, AgentResult.Done(), CORE_FAILED)
    }

    companion object {
        /** The error of a turn that ended because the core failed, not the model. */
        const val CORE_FAILED = "core_failed"
    }
}
