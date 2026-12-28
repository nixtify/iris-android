package app.iris.ui

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentHttp
import app.iris.agent.AgentParts
import app.iris.agent.AgentResult
import app.iris.agent.AgentTurns
import app.iris.agent.FakeModel
import app.iris.agent.host.HostActions
import app.iris.agent.host.HostTurn
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import app.iris.core.AndroidPhone
import app.iris.core.CoreBridge
import app.iris.core.CoreChoice
import app.iris.core.WatchedPhone
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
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
        allowNotifications(context)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { CoreBridge.eventWriterForTests = null; model.disconnect() }

    private class FailingCore(private val before: () -> Unit) : IrisCore(NoPointer) {
        override fun agentTurn(request: String): String { before(); throw InternalException("example") }
    }

    private fun turns(before: () -> Unit = {}) = AgentTurns { AgentParts(FailingCore(before), AgentHttp(context), HostActions(context)) }

    @Test fun aFailingCoreLeavesTheRequestToThePhone() = runBlocking {
        val turns = turns()
        val result = turns.turn(JSONObject(), HostTurn(context, "de")) as AgentResult.Failed
        assertEquals(AgentTurns.CORE_FAILED to AgentResult.Fallback.LOCAL, result.error to result.fallback)
        assertTrue("the next turn begins", turns.turn(JSONObject(), HostTurn(context, "de")) is AgentResult.Failed)
    }

    @Test fun afterSomethingWasDoneTheRequestIsNotStartedAgain() = runBlocking {
        val host = HostTurn(context, "de")
        val result = turns { host.acted = true }.turn(JSONObject(), host) as AgentResult.Failed
        assertEquals(AgentResult.Fallback.ERROR, result.fallback)
    }

    /** The core took "rather not" and broke: the request as it was must not be carried out now. */
    @Test fun afterASentenceOfTheUsersThePhoneDoesNotTakeOver() = runBlocking {
        val host = HostTurn(context, "de")
        val result = turns { host.interjections += "Doch lieber nicht" }.turn(JSONObject(), host) as AgentResult.Failed
        assertEquals(AgentResult.Fallback.ERROR, result.fallback)
    }

    /** The stopwatch is no entry, only a plain value the phone keeps: that counts as well. */
    @Test fun aStopwatchCommandIsNotCarriedOutAgain() = runBlocking {
        val host = HostTurn(context, "de")
        val phone = WatchedPhone(AndroidPhone(context, HostActions(context))) { host }
        val result = turns { phone.keep("stopwatch.started", null) }.turn(JSONObject(), host) as AgentResult.Failed
        assertEquals(AgentResult.Fallback.ERROR, result.fallback)
    }

    /** The model books an appointment in the [calendar], and [then] the next thing happens to it. */
    private fun books(calendar: (JSONObject) -> String?, then: () -> Unit = {}): Reply {
        CoreBridge.eventWriterForTests = calendar
        model.calls("calendar_event" to JSONObject().put("title", "Zahnarzt").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00"))
        model.decides("yes")
        then()
        assistant.say("Trag morgen um 15 Uhr den Zahnarzt in den Kalender ein")
        assertTrue(assistant.awaitingAnswer)
        return assistant.say("Ja")
    }

    /** The calendar refused, then the server is gone: Iris does not claim that a part of it was done. */
    @Test fun afterAnActionThatFailedNothingIsSaidToBeDone() {
        val reply = books({ null }) { model.isUnreachable() }
        assertFalse(reply.ok)
        assertEquals("Dein KI-Server ist gerade nicht erreichbar. $MAYBE", reply.text)
    }

    @Test fun afterAnActionThatWorkedItIsNamed() {
        val reply = books({ "Beispielkalender" }) { model.isUnreachable() }
        assertTrue(reply.text, reply.text.startsWith("Dein KI-Server ist gerade nicht erreichbar. Davor erledigt:"))
    }

    /** What worked before the question was shown with it. After the yes only the calendar was asked, and it refused: nothing is claimed for that. */
    @Test fun whatWorkedBeforeTheQuestionIsShownWithTheQuestion() {
        CoreBridge.eventWriterForTests = { null }
        model.calls(
            "list_add" to JSONObject().put("list", "Einkaufsliste").put("items", JSONArray(listOf("Brot"))),
            "calendar_event" to JSONObject().put("title", "Zahnarzt").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00"),
        )
        model.decides("yes"); model.isUnreachable()
        val question = assistant.say("Setz Brot auf die Einkaufsliste und trag morgen um 15 Uhr den Zahnarzt in den Kalender ein")
        assertEquals("Brot", (question.card as ChatCard.LocalItems).items.single().title)
        assertTrue(assistant.awaitingAnswer)
        assertEquals("Dein KI-Server ist gerade nicht erreichbar. $MAYBE", assistant.say("Ja").text)
        assertEquals(listOf("Brot"), store.all(EntryKind.LIST_ITEM).map { it.title })
    }

    /** The calendar throws while the core waits for it, with the core's locks held: a panic in the real core. */
    @Test fun afterAPanicBothThePhoneAndTheModelGoOn() {
        val reply = books({ error("the calendar is broken") })
        assertFalse(reply.ok)
        assertEquals("Bei mir ist dabei etwas schiefgegangen. $MAYBE", reply.text)

        model.isUnreachable()
        val timer = assistant.say("Timer für 5 Minuten")
        assertTrue(timer.text, timer.ok)
        assertEquals(1, store.all(EntryKind.TIMER).size)
        model.says("Paris.")
        assertEquals("Paris.", assistant.say("Was ist die Hauptstadt von Frankreich?").text)
    }

    /** The list was written before the calendar threw: here a part of the request is known to be done. */
    @Test fun whatWorkedBeforeThePanicIsSaid() {
        CoreChoice.setDestination(context, "calendar")
        try {
            CoreBridge.eventWriterForTests = { error("the calendar is broken") }
            model.calls(
                "list_add" to JSONObject().put("list", "Einkaufsliste").put("items", JSONArray(listOf("Brot"))),
                "reminder_create" to JSONObject().put("title", "Brot backen").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00"),
            )
            val reply = assistant.say("Setz Brot auf die Einkaufsliste und erinnere mich morgen um 15 Uhr ans Backen")
            assertEquals("Bei mir ist dabei etwas schiefgegangen. Ein Teil deiner Anfrage lief da schon, deshalb fange ich sie nicht noch einmal von vorn an.", reply.text)
            assertEquals(listOf("Brot"), store.all(EntryKind.LIST_ITEM).map { it.title })
        } finally { CoreChoice.setDestination(context, "local") }
    }

    private companion object {
        const val MAYBE = "Vielleicht ist ein Teil davon trotzdem erledigt. Sieh bitte kurz nach, bevor du es noch einmal sagst."
    }
}
