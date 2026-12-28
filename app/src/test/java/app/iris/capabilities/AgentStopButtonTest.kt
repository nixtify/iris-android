package app.iris.capabilities

import android.app.Application
import app.iris.assistant.ChatCard
import app.iris.capabilities.WorkStage.Companion.BATTERY
import app.iris.capabilities.WorkStage.Companion.OPEN
import app.iris.capabilities.WorkStage.Companion.TIMER
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The user stops the work, with the button or in words, through the real core: nothing begins any more, and the chat says what is done. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentStopButtonTest {
    private val stage = WorkStage()
    private val model get() = stage.model
    private val chat get() = stage.chat

    @After fun tearDown() = stage.close()

    @Test fun theButtonIsThereOnceItTakesAMoment() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        chat.send("Wie voll ist der Akku?")
        assertFalse("not for something that is there at once", chat.stoppable)
        until("the button comes") { chat.stoppable }
        model.says("80 Prozent."); hold.countDown(); quiet()
        assertFalse(chat.stoppable)
    }

    @Test fun aHangingLookupEndsAtOnceAndNothingWasChanged() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.stop(); quiet()
        assertEquals("the lookup still hangs", 1L, hold.count)
        assertEquals("the model is not asked again", 1, model.asked.size)
        assertEquals("Gestoppt, nichts geändert" to emptyList<String>(), stopped()?.let { it.title to it.done + it.maybe })
        assertEquals("no card of the lookup", 1, cards().size)
        // the next turn knows of it
        model.says("Gern."); chat.send("Danke"); quiet()
        assertTrue(model.messages(), "(Gestoppt, nichts geändert)" in model.messages())
    }

    @Test fun aModelThatDoesNotAnswerIsLeft() = with(stage) {
        open()
        val arrived = CountDownLatch(1)
        model.hangs(arrived)
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        until("the model has it") { arrived.count == 0L }
        chat.stop(); quiet()
        assertEquals("Gestoppt, nichts geändert", stopped()?.title)
        assertEquals(1, model.asked.size)
    }

    /**
     * One answer of the model asks for an app and then a timer, and the user stops while the app opens: there is no timer, neither with
     * the core nor as an alarm on the phone, and only the app is named as done.
     */
    @Test fun whatTheCoreWouldDoNextIsNotDone() = with(stage) {
        open("app.open")
        model.calls(OPEN, TIMER)
        starts("Öffne die Galerie und stell einen Timer auf fünf Minuten", "app.open")
        chat.stop(); goOn()
        assertTrue("half an action is worse than a late answer", chat.lines.last().working)
        model.isUnreachable()
        hold.countDown(); quiet()
        assertEquals(0 to 0, timers())
        assertEquals("Gestoppt. Schon erledigt:" to listOf("App geöffnet"), stopped()?.let { it.title to it.done })
        assertEquals("no timer either after a while", 0 to 0, run { goOn(times = 60); timers() })
    }

    /** The other way round: the timer runs already, so it stays, and both the chat and the model name it. */
    @Test fun whatIsDoneStays() = with(stage) {
        open("app.open")
        model.calls(TIMER, OPEN)
        starts("Stell einen Timer auf fünf Minuten und öffne die Galerie", "app.open")
        assertEquals(1 to 1, timers())
        chat.stop(); goOn()
        model.isUnreachable()
        hold.countDown(); quiet()
        assertEquals(1 to 1, timers())
        assertEquals(listOf("Timer gestellt", "App geöffnet"), stopped()?.done)
        assertTrue("the timer has its card", cards().any { it is ChatCard.LocalItems })
        assertTrue("timer_set" in model.messages() || "timer.set" in model.messages())
    }

    /** Usually Iris says herself how far she got, and then the app does not. She is asked once and gets no tools for it. */
    @Test fun irisSaysWhatIsDone() = with(stage) {
        open("app.open")
        model.calls(OPEN, TIMER)
        starts("Öffne die Galerie und stell einen Timer auf fünf Minuten", "app.open")
        chat.stop()
        model.says("Die Galerie ist offen, der Timer steht noch nicht.")
        hold.countDown(); quiet()
        assertEquals("Iris: Die Galerie ist offen, der Timer steht noch nicht.", said().last())
        assertNull(stopped())
        assertEquals(2, model.asked.size)
        assertEquals(0, model.asked.last().optJSONArray("tools")?.length() ?: 0)
        assertEquals(0 to 0, timers())
    }

    /** A second tap ends what she says about it too, and the app names it. */
    @Test fun aSecondTapEndsHerWordsToo() = with(stage) {
        open()
        val arrived = CountDownLatch(1); val again = CountDownLatch(1)
        model.calls(TIMER); model.hangs(arrived)
        chat.send("Stell einen Timer auf fünf Minuten")
        until("the timer runs") { arrived.count == 0L }
        model.hangs(again)
        chat.stop()
        until("she is asked what is done") { again.count == 0L }
        assertTrue(chat.lines.last().working)
        chat.stop(); quiet()
        assertEquals(listOf("Timer gestellt"), stopped()?.done)
        assertEquals(3, model.asked.size)
    }

    @Test fun aSpokenStopIsAStop() = with(stage) {
        open("app.open")
        model.calls(OPEN, TIMER)
        starts("Öffne die Galerie und stell einen Timer auf fünf Minuten", "app.open")
        chat.send("Hör auf!")
        assertEquals("Hör auf!", said()[1])
        model.isUnreachable()
        hold.countDown(); quiet()
        assertEquals(0 to 0, timers())
        assertEquals(listOf("App geöffnet"), stopped()?.done)
        goOn(times = 60)
        assertEquals("it is no request of its own", 2, model.asked.size)
    }

    @Test fun aSpokenStopEndsALookupAtOnce() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.send("Stopp"); quiet()
        assertEquals(1L, hold.count)
        assertEquals("Gestoppt, nichts geändert", stopped()?.title)
    }

    /** What is said after a stop is a new request. It waits until the work is over and is not stopped with it. */
    @Test fun afterAStopTheNextLineIsANewRequest() = with(stage) {
        open("app.open")
        model.calls(OPEN)
        starts("Öffne die Galerie", "app.open")
        chat.stop(); goOn()
        model.says("Die Galerie ist offen."); model.says("Paris.")
        chat.send("Was ist die Hauptstadt von Frankreich?"); goOn()
        assertEquals(1, model.asked.size)
        hold.countDown()
        until("the answer") { said().last() == "Iris: Paris." }; quiet()
        assertEquals(listOf("Öffne die Galerie", "Iris: Die Galerie ist offen.", "Was ist die Hauptstadt von Frankreich?", "Iris: Paris."), said())
        assertEquals(3, model.asked.size)
    }

    /** Stopping before the model has the line, or where only the phone works, just ends it. */
    @Test fun whereOnlyThePhoneWorksItJustEnds() = with(stage) {
        open("battery.show"); model.disconnect()
        starts("Akkustand", "battery.show")
        chat.stop()
        until("the line goes") { said() == listOf("Akkustand") }
        assertFalse(chat.stoppable)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals(listOf("Akkustand"), said())
    }
}
