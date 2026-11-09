package org.stypox.dicio.iris.lumo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * Exactly one preparation of the model conversation per context key.
 *
 * - Concurrent callers with the same key share ONE job. A waiting caller that is cancelled only stops
 *   waiting; it does not cancel the shared job (the old runner cancelled and restarted the whole
 *   initialisation, so the full rules reached the chat again).
 * - A different key (language, enabled skills, model changed) cancels the old job and starts a new one.
 * - If the initialisation prompt was already SENT when a job ended without confirmation, the chat
 *   contains an unconfirmed rules message. The next preparation must then start in a fresh chat
 *   ([DIRTY]) instead of appending the rules a second time.
 * No platform dependencies; the scope is supplied by the caller (the Lumo host scope).
 */
internal class LumoPreparation(private val scope: () -> CoroutineScope?) {
    enum class State { NONE, RUNNING, READY, DIRTY }

    private val lock = Any()
    private var job: Deferred<Unit>? = null
    private var key: String? = null
    private var bootstrapSent = false

    var state: State = State.NONE; private set
    /** Number of jobs actually started (for tests and diagnostics). */
    var started = 0; private set

    val running: Boolean get() = synchronized(lock) { state == State.RUNNING }

    /** Called by the job right after the rules were really handed to the chat (before the reply). */
    fun markBootstrapSent() = synchronized(lock) { bootstrapSent = true }

    /** [work] receives `freshChatNeeded` = true when an earlier rules message may still sit in the chat. */
    suspend fun ensure(requestedKey: String, work: suspend (freshChatNeeded: Boolean) -> Unit) {
        val shared: Deferred<Unit> = synchronized(lock) {
            if (state == State.READY && key == requestedKey) return
            val running = job
            if (state == State.RUNNING && key == requestedKey && running != null) return@synchronized running
            if (state == State.RUNNING) running?.cancel() // a different context: the old job is obsolete
            val workScope = scope() ?: throw IllegalStateException("no scope")
            val fresh = state == State.DIRTY || (state == State.RUNNING && bootstrapSent)
            bootstrapSent = false; key = requestedKey; state = State.RUNNING; started++
            lateinit var created: Deferred<Unit>
            created = workScope.async(start = CoroutineStart.LAZY) {
                try {
                    work(fresh)
                    synchronized(lock) { if (job === created) { state = State.READY } }
                } catch (e: CancellationException) {
                    synchronized(lock) { if (job === created) { state = if (bootstrapSent) State.DIRTY else State.NONE } }
                    throw e
                } catch (e: Throwable) {
                    synchronized(lock) { if (job === created) { state = if (bootstrapSent) State.DIRTY else State.NONE } }
                    throw e
                }
            }
            job = created
            created
        }
        shared.start()
        shared.await() // cancelling THIS caller cancels only the await, never the shared job
    }

    /** The page or provider state no longer matches: prepared context is not trustworthy. */
    fun invalidate() = synchronized(lock) {
        when (state) {
            State.READY -> state = State.NONE
            State.RUNNING -> { job?.cancel(); state = if (bootstrapSent) State.DIRTY else State.NONE }
            else -> Unit
        }
    }

    /**
     * The job itself changed the chat (fresh chat, cleared web data). It must keep running; only a
     * prepared/dirty state becomes plain NONE and the "rules sent" mark of this attempt is cleared.
     */
    fun resetFromInside() = synchronized(lock) {
        bootstrapSent = false
        if (state == State.READY || state == State.DIRTY) state = State.NONE
    }

    /** Waits for a running preparation without influencing it; failures are the callers' business. */
    suspend fun joinRunning() {
        val running = synchronized(lock) { job.takeIf { state == State.RUNNING } } ?: return
        try { running.await() } catch (e: CancellationException) { if (!running.isCancelled) throw e } catch (_: Throwable) { }
    }

    /** A brand new, empty chat exists: nothing stale can be in it. */
    fun freshChatCreated() = synchronized(lock) { job?.cancel(); job = null; key = null; bootstrapSent = false; state = State.NONE }

    fun cancelRunning() = synchronized(lock) {
        if (state == State.RUNNING) { job?.cancel(); state = if (bootstrapSent) State.DIRTY else State.NONE }
    }
}

/** Decides whether a changed page stamp really means a different chat. Pure; see LumoSession.updateStatus. */
internal object LumoContextVerdict {
    enum class Verdict { KEEP, REMARK, INVALID }

    /**
     * @param prepared token we marked into the page, @param page token the page reports now,
     * @param pageMessages user messages shown in the chat, @param sent user messages Iris sent into this chat.
     */
    fun decide(prepared: String, page: String, pageMessages: Int, sent: Int): Verdict = when {
        prepared.isEmpty() -> Verdict.KEEP // nothing prepared yet, nothing to protect
        page == prepared -> Verdict.KEEP
        // The single-page app changed its path but the chat is the same one we filled: re-adopt it
        // instead of sending the rules again.
        page.isEmpty() && pageMessages > 0 && pageMessages == sent -> Verdict.REMARK
        else -> Verdict.INVALID
    }
}

/** Returning from the Lumo page must not discard a prepared chat unless the user really changed the selection. */
internal object LumoSelectionChange {
    fun rememberFromWeb(stored:Pair<String,String>,before:Pair<String,String>?,after:Pair<String,String>):Boolean =
        after != ("" to "") && (stored == ("" to "") || (before != null && changed(before.first,before.second,after.first,after.second)))
    fun changed(storedModel: String, storedResponse: String, newModel: String, newResponse: String): Boolean {
        if (newModel.isEmpty() && newResponse.isEmpty()) return false
        val modelChanged = newModel.isNotEmpty() && newModel != storedModel
        val responseChanged = newResponse.isNotEmpty() && newResponse != storedResponse
        return modelChanged || responseChanged
    }
}
