package app.iris.capabilities

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import app.iris.work.AppSight
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Every capability of the app, and the one place with the rules of carrying one out: never on the caller's thread, not longer than its
 * limit, and what goes wrong is a result. When the user ends the turn, the caller is cancelled: a lookup ends with it, anything else is
 * finished and its result counts. The model's calls and the offline answers both come through here.
 */
internal class Capabilities @Inject constructor(all: Set<@JvmSuppressWildcards Capability>) {
    private val byAction = all.associateBy { it.action }

    init {
        require(byAction.size == all.size) { "two capabilities for ${all.groupBy { it.action }.filterValues { it.size > 1 }.keys}" }
    }

    /** The ids of the actions that have a capability. */
    val actions: Set<String> get() = byAction.keys

    fun endsWithTurn(action: String): Boolean = byAction[action]?.endsWithTurn ?: false

    fun acts(action: String): Boolean = byAction[action]?.acts ?: true

    suspend fun run(action: String, args: HostArgs): HostResult {
        val capability = byAction[action] ?: return HostResult.Failed(HostResult.Code.UNAVAILABLE)
        currentCoroutineContext().ensureActive()   // whoever is cancelled already begins nothing
        if (capability.opensApp && !AppSight.mayOpen()) return HostResult.Failed(HostResult.Code.NOT_VISIBLE)
        suspend fun result() = guarded(capability, HostResult.Failed(HostResult.Code.FAILED)) { capability.run(args) }.also { if (it is HostResult.Ok && it.leaves) AppSight.opened() }
        return if (capability.endsWithTurn) result() else withContext(NonCancellable) { result() }
    }

    /** In doubt nothing happens: when the capability cannot say what the call is about, nobody is asked and nothing is carried out. Looking changes nothing, so it always ends with the turn. */
    suspend fun prepare(action: String, args: HostArgs): Prepared {
        val capability = byAction[action] ?: return Prepared.Refused(HostResult.Failed(HostResult.Code.UNAVAILABLE))
        return guarded(capability, Prepared.Refused(HostResult.Failed(HostResult.Code.FAILED))) { capability.prepare(args) }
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
        /** Tests put invented ones here before the first is needed. */
        @VisibleForTesting internal var forTests: Capabilities? = null

        /** For code that Hilt does not build. */
        fun of(context: Context): Capabilities = forTests ?: EntryPointAccessors.fromApplication(context, CapabilitiesAccess::class.java).capabilities()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CapabilitiesAccess {
    fun capabilities(): Capabilities
}
