package org.stypox.dicio.iris.lumo

import kotlinx.coroutines.*

/** Identical production-lifecycle cases run in Kotest and the standalone SDK-free probe. */
internal object LumoRequestCases {
    private object Legacy {
        var reached = false
        var memberCalled = false
        fun cancel() { memberCalled = true }
        suspend fun ask(): String = supervisorScope {
            cancel() // Deliberate negative control: this resolves to CoroutineScope.cancel.
            async { reached = true; "sent" }.await()
        }
    }
    val all: List<Pair<String, suspend () -> Unit>> = listOf(
        "the original unqualified call reproduces cancellation before any send" to {
            val result = runCatching { Legacy.ask() }
            check(result.exceptionOrNull() is CancellationException && !Legacy.reached && !Legacy.memberCalled)
        },
        "a fresh request actually reaches the transport and preserves the caller" to {
            val runner = LumoRequestRunner(); var sent = false
            check(runner.run(Dispatchers.Unconfined) { sent = true; "response" } == "response")
            check(sent && currentCoroutineContext().isActive)
        },
        "a second completed request works in the same session" to {
            val runner = LumoRequestRunner()
            check(runner.run(Dispatchers.Unconfined) { "first" } == "first")
            check(runner.run(Dispatchers.Unconfined) { "second" } == "second" && !runner.stop())
        },
        "transport failure releases the worker without cancelling the caller" to {
            val runner = LumoRequestRunner()
            check(runCatching { runner.run(Dispatchers.Unconfined) { error("synthetic failure") } }.exceptionOrNull() is IllegalStateException)
            check(currentCoroutineContext().isActive && runner.run(Dispatchers.Unconfined) { "retry" } == "retry")
        },
        "replacement waits for old cleanup and cannot let old idle reset new progress" to {
            withTimeout(2_000) { supervisorScope {
                val runner = LumoRequestRunner(); val entered = CompletableDeferred<Unit>()
                var cleaned = false; var oldIdle = 0; var newIdle = 0
                val old = async(Dispatchers.Unconfined) { runner.run(Dispatchers.Unconfined, { oldIdle++ }) {
                    try { entered.complete(Unit); awaitCancellation() } finally { cleaned = true }
                } }
                entered.await()
                check(runner.run(Dispatchers.Unconfined, { newIdle++ }) { check(cleaned && oldIdle == 0); "new" } == "new")
                check(runCatching { old.await() }.exceptionOrNull() is CancellationException)
                check(oldIdle == 0 && newIdle == 1)
            } }
        },
        "the stop button only cancels the worker and allows the next question" to {
            withTimeout(2_000) { supervisorScope {
                val runner = LumoRequestRunner(); val entered = CompletableDeferred<Unit>()
                val old = async(Dispatchers.Unconfined) { runner.run(Dispatchers.Unconfined) { entered.complete(Unit); awaitCancellation() } }
                entered.await(); check(runner.stop())
                check(runCatching { old.await() }.exceptionOrNull() is CancellationException)
                check(currentCoroutineContext().isActive && runner.run(Dispatchers.Unconfined) { "after stop" } == "after stop")
            } }
        },
        "closing the caller prevents a late reply and releases the worker" to {
            withTimeout(2_000) { supervisorScope {
                val runner = LumoRequestRunner(); val entered = CompletableDeferred<Unit>(); var late = false
                val caller = launch(Dispatchers.Unconfined) { runner.run(Dispatchers.Unconfined) { entered.complete(Unit); delay(60_000); late = true } }
                entered.await(); caller.cancelAndJoin(); check(!late && !runner.stop())
            } }
        },
        "closing a replacement during old cleanup never starts its queued send" to {
            withTimeout(2_000) { supervisorScope {
                val runner = LumoRequestRunner(); val entered = CompletableDeferred<Unit>()
                val cleanup = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); var sent = false
                val old = async(Dispatchers.Unconfined) { runner.run(Dispatchers.Unconfined) {
                    try { entered.complete(Unit); awaitCancellation() }
                    finally { withContext(NonCancellable) { cleanup.complete(Unit); release.await() } }
                } }
                entered.await()
                val replacement = launch(Dispatchers.Unconfined) { runner.run(Dispatchers.Unconfined) { sent = true } }
                cleanup.await(); replacement.cancelAndJoin(); check(!sent && !runner.stop())
                release.complete(Unit); check(runCatching { old.await() }.exceptionOrNull() is CancellationException)
            } }
        },
    )
}
