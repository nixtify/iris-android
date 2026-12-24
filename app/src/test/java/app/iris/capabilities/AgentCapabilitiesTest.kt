package app.iris.capabilities

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.agent.host.TurnView
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind
import com.anisync.android.R
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** The rules of carrying out a capability, with invented ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentCapabilitiesTest {
    private fun args(vararg values: Pair<String, Any>) = HostArgs(JSONObject(mapOf(*values)), Locale.GERMAN)
    private fun card(title: String) = ChatCard.Status(StatusKind.CALCULATION, title)
    private suspend fun Capabilities.answer(action: String, vararg values: Pair<String, Any>) = run(action, args(*values)).json().toString()

    @Test fun twoCapabilitiesForOneActionAreAnErrorAtTheStart() {
        val e = assertThrows(IllegalArgumentException::class.java) { Capabilities(setOf(ExampleCapability("tea.brew"), ExampleCapability("tea.brew"), ExampleCapability("tea.pour"))) }
        assertTrue(e.message, e.message!!.contains("tea.brew") && !e.message!!.contains("tea.pour"))
    }

    @Test fun whatNobodyCanDoIsUnavailable() = runBlocking {
        val none = Capabilities(emptySet())
        assertEquals("""{"ok":false,"error":"unavailable"}""", none.answer("tea.brew"))
        assertEquals("nobody is asked about it", """{"ok":false,"error":"unavailable"}""", none.prepare("tea.brew", args()).json().toString())
    }

    @Test fun anExceptionIsAFailureAndTheLogSaysNothingPrivate() = runBlocking {
        val broken = Capabilities(setOf(ExampleCapability("tea.brew", looks = { error("Oma") }) { throw IllegalStateException("Oma mag " + it.required("kind")) }))
        assertEquals("""{"ok":false,"error":"failed"}""", broken.answer("tea.brew", "kind" to "Kamille"))
        assertEquals("in doubt nothing happens", """{"ok":false,"error":"failed"}""", broken.prepare("tea.brew", args()).json().toString())
        val log = ShadowLog.getLogs().filter { it.tag == "Iris.Capability" }
        assertEquals(2, log.size)
        assertTrue("$log", log.all { "tea.brew" in it.msg && "IllegalStateException" in it.msg && "Oma" !in it.msg && "Kamille" !in it.msg && it.throwable == null })
    }

    @Test fun nobodyWaitsLongerThanTheLimit() = runBlocking {
        val never = CountDownLatch(1)
        // one that can be cancelled, and one that hangs in a call that cannot
        val slow = Capabilities(setOf(ExampleCapability("tea.brew", 100.milliseconds) { awaitCancellation() }, ExampleCapability("tea.pour", 100.milliseconds) { never.await(); HostResult.Ok() }))
        try {
            withTimeout(10.seconds) { for (action in slow.actions) assertEquals(action, """{"ok":false,"error":"failed"}""", slow.answer(action)) }
        } finally { never.countDown() }
        // the limit is the capability's own
        val patient = Capabilities(setOf(ExampleCapability("tea.brew", 100.milliseconds), ExampleCapability("tea.pour") { delay(300); HostResult.Ok() }))
        assertEquals("""{"ok":true}""", patient.answer("tea.pour"))
    }

    @Test fun aTimeLimitInsideACapabilityIsAFailureNotACancellation() = runBlocking {
        val inner = Capabilities(setOf(ExampleCapability("tea.brew") { withTimeout(20) { awaitCancellation() } }))
        assertEquals("""{"ok":false,"error":"failed"}""", inner.answer("tea.brew"))
    }

    @Test fun whoeverIsCancelledStaysCancelled() = runBlocking {
        val started = CompletableDeferred<Unit>(); val ended = CompletableDeferred<Throwable?>()
        val capabilities = Capabilities(setOf(ExampleCapability("tea.brew", endsWithTurn = true) {
            started.complete(Unit)
            try { awaitCancellation() } catch (e: Throwable) { ended.complete(e); throw e }
        }, ExampleCapability("tea.pour") { throw CancellationException("the user ended the turn") }))
        val outcome = CompletableDeferred<String>()
        val caller = launch { try { outcome.complete(capabilities.answer("tea.brew")) } catch (e: CancellationException) { outcome.complete("cancelled"); throw e } }
        started.await(); caller.cancel()
        assertEquals("cancelled", outcome.await())
        assertTrue("the work ends with its caller", withTimeout(10.seconds) { ended.await() } is CancellationException)
        // the capability itself was told to stop: that is no failure either
        assertEquals("the user ended the turn", runCatching { capabilities.answer("tea.pour") }.exceptionOrNull().let { assertTrue("$it", it is CancellationException); it!!.message })
        assertTrue(ShadowLog.getLogs().none { it.tag == "Iris.Capability" })
    }

    @Test fun whatChangesSomethingIsFinishedForACancelledCallerAndItsResultCounts() = runBlocking {
        val started = CompletableDeferred<Unit>(); val goOn = CompletableDeferred<Unit>()
        val capabilities = Capabilities(setOf(ExampleCapability("tea.brew") { started.complete(Unit); goOn.await(); HostResult.Ok(JSONObject().put("cups", 2)) }))
        val outcome = CompletableDeferred<String>()
        val caller = launch { outcome.complete(capabilities.answer("tea.brew")) }
        started.await(); caller.cancel(); goOn.complete(Unit)
        assertEquals("""{"ok":true,"cups":2}""", withTimeout(10.seconds) { outcome.await() })
    }

    @Test fun whoeverIsCancelledAlreadyBeginsNothing() = runBlocking {
        val begun = AtomicInteger()
        val capabilities = Capabilities(setOf(ExampleCapability("tea.brew") { begun.incrementAndGet(); HostResult.Ok() }))
        launch { coroutineContext.cancel(); capabilities.answer("tea.brew") }.join()
        assertEquals(0, begun.get())
    }

    /** Looking changes nothing, also where the action does. */
    @Test fun lookingEndsWithItsCaller() = runBlocking {
        val started = CompletableDeferred<Unit>(); val never = CountDownLatch(1)
        val capabilities = Capabilities(setOf(ExampleCapability("tea.brew", 60.seconds, looks = { started.complete(Unit); never.await(); Prepared.Ready() })))
        val caller = launch { capabilities.prepare("tea.brew", args()) }
        started.await()
        try { withTimeout(10.seconds) { caller.cancelAndJoin() } } finally { never.countDown() }
    }

    @Test fun fourLookupsRunAtTheSameTimeAwayFromTheMainThreadAndEachHasItsOwnCards() = runBlocking {
        val together = CyclicBarrier(4)
        val threads = Collections.synchronizedSet(mutableSetOf<Thread>())
        val capabilities = Capabilities(setOf(ExampleCapability("tea.brew") {
            threads += Thread.currentThread()
            together.await(10, TimeUnit.SECONDS)
            HostResult.Ok(JSONObject().put("kind", it.required("kind")), listOf(card(it.required("kind"))))
        }))
        val kinds = listOf("Kamille", "Minze", "Fenchel", "Salbei")
        val results = kinds.map { async { capabilities.run("tea.brew", args("kind" to it)) } }.awaitAll()
        assertEquals(kinds.map { listOf(card(it)) }, results.map { it.cards })
        assertEquals(kinds, results.map { it.json().getString("kind") })
        assertEquals(4, threads.size)
        assertFalse(Looper.getMainLooper().thread in threads)
    }

    /** As the core calls it: what the user reads meanwhile, which cards the turn shows, and in the language of the turn. */
    @Test fun theTurnShowsTheWordOfTheStepAndTheCardsAfterwards() {
        val seen = Collections.synchronizedList(mutableListOf<String?>())
        val context = ApplicationProvider.getApplicationContext<Application>()
        val actions = HostActions(context, capabilities = lazy { Capabilities(setOf(ExampleCapability("tea.brew", status = R.string.step_weather) {
            HostResult.Ok(JSONObject().put("seen", seen.size).put("lang", it.locale.language), listOf(card("Kamille")))
        }, ExampleCapability("tea.pour") { HostResult.Failed(HostResult.Code.DENIED, cards = listOf(card("Erlauben"))) })) })
        actions.turn = HostTurn(context, "en", object : TurnView {
            override fun status(text: String?) { seen += text }
            override fun leaving(card: ChatCard) = error("nothing takes the screen")
        })
        assertEquals("""{"ok":true,"seen":1,"lang":"en"}""", actions.call("tea.brew", "{}"))
        assertEquals("it stays while the model reads the result", listOf<String?>("Weather"), seen.toList())
        assertEquals("""{"ok":false,"error":"denied"}""", actions.call("tea.pour", "{}"))
        assertEquals("a step without a word shows none", listOf("Weather", null), seen.toList())
        assertEquals("a failure can bring a card too", listOf(card("Kamille"), card("Erlauben")), actions.turn.cards())
    }

    @Test fun choicesGoWithAmbiguousAndWithNothingElse() {
        assertThrows(IllegalArgumentException::class.java) { HostResult.Failed(HostResult.Code.AMBIGUOUS) }
        assertThrows(IllegalArgumentException::class.java) { HostResult.Failed(HostResult.Code.NOT_FOUND, listOf("Kamille")) }
        assertEquals("""{"ok":false,"error":"ambiguous","choices":["Kamille","Minze"]}""", HostResult.Failed(HostResult.Code.AMBIGUOUS, listOf("Kamille", "Minze")).json().toString())
        assertEquals("""{"ok":false,"error":"denied","message":"Kein Zutritt"}""", HostResult.Failed(HostResult.Code.DENIED, message = "Kein Zutritt").json().toString())
    }
}
