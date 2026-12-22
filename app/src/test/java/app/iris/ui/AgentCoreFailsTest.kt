package app.iris.ui

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentHttp
import app.iris.agent.AgentParts
import app.iris.agent.AgentResult
import app.iris.agent.AgentText
import app.iris.agent.AgentTurns
import app.iris.agent.FakeModel
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.assistant.Assistant
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.IrisCore
import uniffi.iris_ffi.NoPointer

/** The core itself fails in a turn: the user still gets an answer, now and with the next request. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentCoreFailsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        shadowOf(context).grantPermissions(Manifest.permission.WRITE_CALENDAR)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { CoreBridge.eventWriterForTests = null; model.disconnect() }

    private class FailingCore(private val before: () -> Unit) : IrisCore(NoPointer) {
        override fun agentTurn(request: String): String { before(); throw InternalException("example") }
        override fun agentCancel(): Unit = throw InternalException("example")
    }

    private fun turns(before: () -> Unit = {}) = AgentTurns { AgentParts(FailingCore(before), AgentHttp(context), HostActions(context), AgentText()) }

    @Test fun aFailingCoreLeavesTheRequestToThePhone() = runBlocking {
        val turns = turns()
        val result = turns.turn(JSONObject(), HostTurn(context, "de")) as AgentResult.Failed
        assertEquals(AgentTurns.CORE_FAILED to AgentResult.Fallback.LOCAL, result.error to result.fallback)
        turns.drop()
        assertTrue("the next turn begins", turns.turn(JSONObject(), HostTurn(context, "de")) is AgentResult.Failed)
    }

    @Test fun afterSomethingWasDoneTheRequestIsNotStartedAgain() = runBlocking {
        val host = HostTurn(context, "de")
        val result = turns { host.acted = true }.turn(JSONObject(), host) as AgentResult.Failed
        assertEquals(AgentResult.Fallback.ERROR, result.fallback)
    }

    /** The calendar throws while the core waits for it, with the core's locks held: a panic in the real core. */
    @Test fun afterAPanicBothThePhoneAndTheModelGoOn() {
        CoreBridge.eventWriterForTests = { error("the calendar is broken") }
        model.calls("calendar_event" to JSONObject().put("title", "Zahnarzt").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00"))
        var reply = assistant.say("Trag morgen um 15 Uhr den Zahnarzt in den Kalender ein")
        if (assistant.awaitingAnswer) reply = assistant.say("Ja")
        assertFalse(reply.ok)
        assertEquals("Bei mir ist dabei etwas schiefgegangen. Ein Teil deiner Anfrage lief da schon, deshalb fange ich sie nicht noch einmal von vorn an.", reply.text)

        model.isUnreachable()
        val timer = assistant.say("Timer für 5 Minuten")
        assertTrue(timer.text, timer.ok)
        assertEquals(1, store.all(EntryKind.TIMER).size)
        model.says("Paris.")
        assertEquals("Paris.", assistant.say("Was ist die Hauptstadt von Frankreich?").text)
    }
}
