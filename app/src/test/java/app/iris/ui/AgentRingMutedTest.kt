package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AgentSettings
import app.iris.agent.AiMode
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.ChatCard
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.local.MutedRings
import app.iris.local.Phone.alarms
import app.iris.local.Phone.allowNotifications
import app.iris.local.Phone.closeChannel
import app.iris.local.Phone.exactAlarms
import app.iris.local.Phone.muteChannel
import app.iris.local.Phone.openChannel
import app.iris.local.Phone.restrictBattery
import app.iris.local.Phone.takeSound
import app.iris.local.ReminderScheduler
import app.iris.local.RingFinding
import app.iris.local.RingOutcome
import java.time.LocalDate
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The user muted what a timer or a reminder rings with: it is set all the same, and Iris says once that it makes no sound. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentRingMutedTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    private val timers = "iris-timer-alarm"
    private val reminders = "iris-reminders"
    private val timer = "timer_set" to JSONObject().put("seconds", 300)
    private val reminder = "reminder_create" to JSONObject().put("title", "Pflanzen gießen").put("date", "${LocalDate.now().plusDays(1)}").put("time", "08:00")
    private val mutedTimer = setOf(RingFinding(EntryKind.TIMER, RingOutcome.SOUNDLESS))
    private val mutedReminder = setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SOUNDLESS))

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        allowNotifications(context); exactAlarms(true); restrictBattery(context, false)
        for (id in listOf(timers, reminders)) openChannel(context, id)
        MutedRings(context).look()
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() = model.disconnect()

    /** The findings of the card under the answer when the model makes these [calls], or null without a card. */
    private fun card(vararg calls: Pair<String, JSONObject>): Set<RingFinding>? {
        model.calls(*calls); model.says("Erledigt.")
        return ring("Beispielsatz für Iris")
    }
    private fun ring(sentence: String): Set<RingFinding>? = assistant.say(sentence).let { listOfNotNull(it.card) + it.moreCards }.filterIsInstance<ChatCard.Ring>().singleOrNull()?.findings

    @Test fun aMutedTimerIsSetAndTheCardComesOnceUntilItWasHeardAgain() {
        for (mute in listOf(::muteChannel, ::takeSound)) {
            mute(context, timers)
            assertEquals(mutedTimer, card(timer))
            model.results().last().let { assertTrue("the timer runs, so the model is told nothing else: $it", it.getBoolean("ok") && !it.has("will_ring")) }
            assertEquals("the user knows it now", null, card(timer))
            openChannel(context, timers)
            assertEquals(null, card(timer))
            mute(context, timers)
            assertEquals("it was heard in between", mutedTimer, card(timer))
            openChannel(context, timers); MutedRings(context).look()
        }
        assertEquals("all of them were set", 8, store.all(EntryKind.TIMER).size)
        assertEquals(8, alarms(context).size)
    }

    @Test fun aReminderHasASoundOfItsOwn() {
        muteChannel(context, reminders)
        assertEquals("timers are heard", null, card(timer))
        assertEquals(mutedReminder, card(reminder))
        assertEquals(null, card(reminder))
        muteChannel(context, timers)
        assertEquals("of the reminders the user was told", mutedTimer, card(timer, reminder))
    }

    /** Back from the settings the app plans again: that is when Iris sees that the sound is on. */
    @Test fun openingTheAppIsEnoughToSeeThatItIsHeardAgain() {
        muteChannel(context, timers)
        assertEquals(mutedTimer, card(timer))
        openChannel(context, timers)
        ReminderScheduler(context).replan()
        muteChannel(context, timers)
        assertEquals(mutedTimer, card(timer))
    }

    @Test fun switchedOffGoesBeforeMutedAndMutedBeforeLate() {
        restrictBattery(context); muteChannel(context, timers); closeChannel(context, reminders)
        assertEquals(setOf(RingFinding(EntryKind.REMINDER, RingOutcome.SILENT)), card(timer, reminder))
        assertEquals("not said yet, so it is said now", mutedTimer, card(timer))
        assertEquals(setOf(RingFinding(EntryKind.TIMER, RingOutcome.LATE)), card(timer))
    }

    @Test fun onlyWhatWillRingIsWorthTheCard() {
        assertEquals(null, card(timer))
        muteChannel(context, timers)
        assertEquals(null, card("timer_show" to JSONObject()))
        assertEquals(null, card("timer_pause" to JSONObject()))
        assertEquals("it runs again", mutedTimer, card("timer_resume" to JSONObject()))
        openChannel(context, timers); MutedRings(context).look(); muteChannel(context, timers)
        assertEquals(null, card("timer_cancel" to JSONObject()))
        assertEquals("set and stopped at once", null, card(timer, "timer_cancel" to JSONObject()))
        assertTrue(store.all(EntryKind.TIMER).isEmpty())
    }

    /** Without the model the core writes the sentence itself; the card is the same and comes once as well. */
    @Test fun thePhonesOwnAnswerHasTheCardToo() {
        AiMode.choose(context, AgentSettings.Mode.BALANCED)
        muteChannel(context, timers)
        assertEquals(mutedTimer, ring("Timer für 5 Minuten"))
        assertEquals(null, ring("Timer für 6 Minuten"))
        assertEquals(2, store.all(EntryKind.TIMER).size)
        assertFalse(model.asked.any { it.has("tools") })
    }
}
