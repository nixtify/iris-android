package app.iris.agent

import android.content.Context
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.core.CoreBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.iris_ffi.IrisCore

/** The core with the app's sides of a turn: who carries its requests, who runs its actions, where the growing answer goes. */
internal class AgentParts(val core: IrisCore, val http: AgentHttp, val actions: HostActions, val text: AgentText)

/**
 * Runs the core's turns one after the other. The core holds a lock for as long as a turn runs, and every call about a turn waits for
 * it, so none of them is made from the caller's thread: a caller only suspends.
 *
 * A turn that is cancelled stops its request to the model first; an action already running is finished, because half an action is
 * worse than a late answer. The cancelled caller returns when the core let go, and only then the next turn begins.
 */
internal class AgentTurns(private val context: Context) {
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
        calls.launch { one.withLock { if (begun == asked) CoreBridge.agent(context)?.core?.agentCancel() } }
    }

    private suspend fun run(host: HostTurn, sending: () -> Unit, call: (IrisCore) -> String): AgentResult? = one.withLock {
        begun++
        val parts = withContext(Dispatchers.IO) { CoreBridge.agent(context) } ?: return null
        parts.actions.turn = host
        parts.text.begin()
        parts.http.begin(sending)
        val running = calls.async { AgentResult.parse(JSONObject(call(parts.core))) }
        try {
            running.await()
        } catch (e: CancellationException) {
            parts.http.stop(); host.stop()
            withContext(NonCancellable) { running.join() }
            throw e
        }
    }
}
