package org.stypox.dicio.iris.lumo

import kotlinx.coroutines.*

/** Shared by the Android chat and connection test; no platform dependencies or background work.
 * Never call unqualified cancel() inside a CoroutineScope: it cancels the NEW caller, not the old request.
 */
internal class LumoRequestRunner {
    private val lock = Any()
    private var active: Deferred<*>? = null

    fun running(): Boolean = synchronized(lock) { active != null }

    fun stop(): Boolean {
        val worker = synchronized(lock) { active } ?: return false
        worker.cancel()
        return true
    }

    suspend fun <T> run(dispatcher: CoroutineDispatcher, onIdle: () -> Unit = {}, work: suspend () -> T): T = supervisorScope {
        // Register first even when Main.immediate starts work synchronously.
        val worker = async(dispatcher, start = CoroutineStart.LAZY) { work() }
        val previous = synchronized(lock) { val old = active; active = worker; old }
        try {
            previous?.cancelAndJoin()
            worker.start()
            worker.await()
        } finally {
            worker.cancel()
            synchronized(lock) {
                if (active === worker) { active = null; onIdle() }
            }
        }
    }
}
