package app.iris.capabilities

import android.content.Context
import app.iris.log.IrisLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Every capability of the app, and the one place with the rules of carrying one out: never on the caller's thread, not longer than its
 * limit, and what goes wrong is a result. The model's calls and the offline answers both come through here.
 */
internal class Capabilities @Inject constructor(all: Set<@JvmSuppressWildcards Capability>) {
    private val byAction = all.associateBy { it.action }

    init {
        require(byAction.size == all.size) { "two capabilities for ${all.groupBy { it.action }.filterValues { it.size > 1 }.keys}" }
    }

    /** The ids of the actions that have a capability. */
    val actions: Set<String> get() = byAction.keys

    fun status(action: String): Int? = byAction[action]?.status

    suspend fun run(action: String, args: HostArgs): HostResult {
        val capability = byAction[action] ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        return guarded(capability, HostResult.Failed(HostResult.Code.FAILED)) { capability.run(args) }
    }

    /** In doubt the user is asked. An action without a capability is not carried out, so there is nothing to ask. */
    suspend fun asksFirst(action: String, args: HostArgs): Boolean {
        val capability = byAction[action] ?: return false
        return guarded(capability, true) { capability.asksFirst(args) }
    }

    /** What [work] gives, or [otherwise] when it throws or takes too long. Whoever is cancelled stays cancelled. */
    private suspend fun <T : Any> guarded(capability: Capability, otherwise: T, work: suspend () -> T): T {
        // on its own, because a call into Android that hangs cannot be cancelled: nobody waits for it longer than the limit
        val running = CoroutineScope(Dispatchers.IO).async { work() }
        // the class, not the message: a message may quote what the user said
        fun wentWrong(why: String): T { IrisLog.w("Capability", "${capability.action} failed: $why"); return otherwise }
        return try {
            withTimeoutOrNull(capability.limit) { running.await() } ?: wentWrong("took longer than ${capability.limit}")
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            // nobody was cancelled: a time limit inside the capability ran out
            if (e is TimeoutCancellationException) wentWrong(e.javaClass.simpleName) else throw e
        } catch (e: Exception) {
            wentWrong(e.javaClass.simpleName)
        } finally {
            running.cancel()
        }
    }

    companion object {
        /** For code that Hilt does not build. */
        fun of(context: Context): Capabilities = EntryPointAccessors.fromApplication(context, CapabilitiesAccess::class.java).capabilities()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CapabilitiesAccess {
    fun capabilities(): Capabilities
}
