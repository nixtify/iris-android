package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.openChannel
import app.iris.local.Phone.shown
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From the sentence to the sequence: the model starts it, moves it on and takes it back, and the phone has one timer with one alarm. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSequenceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        allowNotifications(context); exactAlarms(true); openChannel(context, "iris-timer-step")
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { openChannel(context, "iris-timer-step"); model.disconnect() }

    private fun step(name: String, seconds: Int, wait: Boolean = false) = JSONObject().put("name", name).put("seconds", seconds).put("wait", wait)
    private val cooking = "timer_sequence" to JSONObject().put("label", "Kochen").put("steps", JSONArray(listOf(step("Nudeln", 600, wait = true), step("Ziehen lassen", 300))))
    private fun timers(): List<LocalEntry> = store.all(EntryKind.TIMER)
    private fun cards(reply: Reply) = listOfNotNull(reply.card) + reply.moreCards
    private fun cook(): Reply { model.calls(cooking); model.says("Läuft."); return assistant.say("Timer erst zehn Minuten Nudeln, dann fünf Minuten ziehen lassen") }

    @Test fun aSequenceIsOneTimerOnOneCard() {
        val reply = cook()
        assertTrue("${model.results()}", model.results().single().getBoolean("ok"))
        val timer = timers().single()
        assertEquals("Kochen" to listOf("Nudeln", "Ziehen lassen"), timer.title to timer.sequence?.steps?.map { it.name })
        assertEquals(600_000L, timer.durationMs)
        assertEquals(1, alarms(context).size)
        assertEquals(listOf(timer.id), (cards(reply).single() as ChatCard.LocalItems).items.map { it.id })
    }

    @Test fun theNextStepBeginsOnAWord() {
        cook()
        model.calls("timer_skip" to JSONObject()); model.says("Weiter geht es.")
        assistant.say("Nächster Schritt")
        assertTrue("${model.results()}", model.results().last().getBoolean("ok"))
        assertEquals(1, timers().single().sequence?.at)
        assertEquals(1, alarms(context).size)
    }

    @Test fun undoingTakesAllOfItBack() {
        cook()
        model.calls("entry_undo" to JSONObject()); model.says("Ist weg.")
        assistant.say("Mach das rückgängig")
        assertTrue("${model.results()}", timers().isEmpty() && alarms(context).isEmpty() && shown(context).isEmpty())
    }

    @Test fun stepsNobodyWouldHearAreNotPromised() {
        closeChannel(context, "iris-timer-step")
        val reply = cook()
        assertTrue("${model.results()} ${cards(reply)}", cards(reply).any { it is ChatCard.Ring })
        val ring = cards(reply).filterIsInstance<ChatCard.Ring>().single()
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.NOT_SET, steps = true)), ring.findings)
        assertTrue(timers().isEmpty())
        model.calls("timer_set" to JSONObject().put("seconds", 300)); model.says("Läuft.")
        assertNull("a plain timer does not need the steps", cards(assistant.say("Dann nur fünf Minuten")).filterIsInstance<ChatCard.Ring>().singleOrNull())
        assertEquals(1, timers().size)
    }
}
