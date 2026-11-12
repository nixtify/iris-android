package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger

class LumoPreparationTest : StringSpec({
    fun newPreparation() = CoroutineScope(SupervisorJob() + Dispatchers.Default).let { s -> s to LumoPreparation { s } }

    "concurrent callers with the same key share one initialisation" {
        val (scope, prep) = newPreparation()
        val runs = AtomicInteger(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val callers = (1..5).map { async { prep.ensure("k") { runs.incrementAndGet(); gate.await() } } }
            delay(100); gate.complete(Unit); callers.forEach { it.await() }
        }
        runs.get() shouldBe 1; prep.started shouldBe 1; prep.state shouldBe LumoPreparation.State.READY
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "cancelling one waiting caller does not cancel the shared initialisation" {
        val (scope, prep) = newPreparation()
        val finished = AtomicInteger(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val first = launch { prep.ensure("k") { gate.await(); finished.incrementAndGet() } }
            delay(50)
            val second = async { prep.ensure("k") { error("must not start a second job") } }
            delay(50); first.cancelAndJoin(); gate.complete(Unit)
            withTimeout(5_000) { second.await() }
        }
        finished.get() shouldBe 1; prep.started shouldBe 1; prep.state shouldBe LumoPreparation.State.READY
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "a prepared context is not prepared again, until it is invalidated" {
        val (scope, prep) = newPreparation()
        val runs = AtomicInteger()
        runBlocking {
            prep.ensure("k") { runs.incrementAndGet() }
            prep.ensure("k") { runs.incrementAndGet() }
            prep.ensure("k") { runs.incrementAndGet() }
            runs.get() shouldBe 1
            prep.invalidate(); prep.state shouldBe LumoPreparation.State.NONE
            prep.ensure("k") { runs.incrementAndGet() }
        }
        runs.get() shouldBe 2
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "a different context cancels the obsolete job and prepares once for the new key" {
        val (scope, prep) = newPreparation()
        val cancelled = AtomicInteger(); val runs = AtomicInteger(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val old = async { runCatching { prep.ensure("de") { try { gate.await() } catch (e: kotlinx.coroutines.CancellationException) { cancelled.incrementAndGet(); throw e } } } }
            delay(50)
            prep.ensure("en") { runs.incrementAndGet() }
            old.await()
        }
        cancelled.get() shouldBe 1; runs.get() shouldBe 1; prep.state shouldBe LumoPreparation.State.READY
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "after the rules were sent but not confirmed, the next preparation starts in a fresh chat" {
        val (scope, prep) = newPreparation()
        val seenFresh = mutableListOf<Boolean>(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val interrupted = async { runCatching { prep.ensure("k") { fresh -> seenFresh += fresh; prep.markBootstrapSent(); gate.await() } } }
            delay(50); prep.cancelRunning(); interrupted.await()
            prep.state shouldBe LumoPreparation.State.DIRTY
            prep.ensure("k") { fresh -> seenFresh += fresh }
        }
        seenFresh shouldBe listOf(false, true)
        prep.state shouldBe LumoPreparation.State.READY
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "an interruption before anything was sent needs no fresh chat" {
        val (scope, prep) = newPreparation()
        val seenFresh = mutableListOf<Boolean>(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val interrupted = async { runCatching { prep.ensure("k") { fresh -> seenFresh += fresh; gate.await() } } }
            delay(50); prep.cancelRunning(); interrupted.await()
            prep.ensure("k") { fresh -> seenFresh += fresh }
        }
        seenFresh shouldBe listOf(false, false)
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "a failure is reported to all waiters and the next call retries" {
        val (scope, prep) = newPreparation()
        val runs = AtomicInteger(); val gate = CompletableDeferred<Unit>()
        runBlocking {
            val a = async { runCatching { prep.ensure("k") { runs.incrementAndGet(); gate.await(); error("provider") } } }
            val b = async { runCatching { prep.ensure("k") { error("no second job") } } }
            delay(50); gate.complete(Unit)
            a.await().isFailure shouldBe true; b.await().isFailure shouldBe true
            prep.state shouldBe LumoPreparation.State.NONE
            prep.ensure("k") { runs.incrementAndGet() }
        }
        runs.get() shouldBe 2
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "a brand new empty chat clears any dirty state" {
        val (scope, prep) = newPreparation()
        val gate = CompletableDeferred<Unit>()
        runBlocking {
            val interrupted = async { runCatching { prep.ensure("k") { prep.markBootstrapSent(); gate.await() } } }
            delay(50); prep.cancelRunning(); interrupted.await()
            prep.state shouldBe LumoPreparation.State.DIRTY
            prep.freshChatCreated(); prep.state shouldBe LumoPreparation.State.NONE
        }
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    "page stamp verdicts" {
        val v = LumoContextVerdict
        v.decide("", "x", 3, 3) shouldBe LumoContextVerdict.Verdict.KEEP
        v.decide("tok", "tok", 3, 3) shouldBe LumoContextVerdict.Verdict.KEEP
        // the single-page app changed its path, same chat with the same number of messages: re-adopt, do not re-initialise
        v.decide("tok", "", 2, 2) shouldBe LumoContextVerdict.Verdict.REMARK
        // an empty or shorter chat is a real reset
        v.decide("tok", "", 0, 2) shouldBe LumoContextVerdict.Verdict.INVALID
        v.decide("tok", "", 1, 2) shouldBe LumoContextVerdict.Verdict.INVALID
        v.decide("tok", "other", 2, 2) shouldBe LumoContextVerdict.Verdict.INVALID
    }

    "returning from the Lumo page keeps the prepared chat unless the selection changed" {
        val c = LumoSelectionChange
        c.changed("lumo-lite", "fast", "lumo-lite", "fast") shouldBe false
        c.changed("lumo-lite", "fast", "", "") shouldBe false
        c.changed("lumo-lite", "fast", "lumo-max", "fast") shouldBe true
        c.changed("lumo-lite", "fast", "lumo-lite", "thinking") shouldBe true
        c.changed("", "", "lumo-lite", "fast") shouldBe true
    }
})
