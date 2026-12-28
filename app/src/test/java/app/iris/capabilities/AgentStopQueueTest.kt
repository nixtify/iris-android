package app.iris.capabilities

import android.app.Application
import app.iris.capabilities.WorkStage.Companion.NOTE
import app.iris.capabilities.WorkStage.Companion.OPEN
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A stop means all that waits: a tick, and the words that were said before it. What comes after it is answered in the order it was said. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentStopQueueTest {
    private val stage = WorkStage()
    private val model get() = stage.model
    private val chat get() = stage.chat

    @After fun tearDown() = stage.close()

    @Test fun aStopInWordsAlsoStopsATickThatWaits() = with(stage) {
        shelf.clear(); due.add(NOTE); open("app.open")
        model.calls("reminder_delete" to due.named(NOTE))
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        until("the question") { chat.preview.value != null }; quiet()
        model.calls(OPEN)
        starts("Öffne die Galerie", "app.open")
        chat.confirmQuestion(chat.preview.value!!.question.id); goOn()
        chat.send("Stopp")
        model.says("Die Galerie ist offen.")
        hold.countDown(); quiet(); goOn(times = 60)
        assertEquals(setOf(NOTE), due.texts())
        assertNotNull("the question waits for a new tick", chat.preview.value)
    }

    @Test fun aSecondStopTakesBackWhatWasSaidAfterTheFirst() = with(stage) {
        open("app.open")
        model.calls(OPEN)
        starts("Öffne die Galerie", "app.open")
        chat.stop(); goOn()
        chat.send("Satz B"); chat.send("Satz C"); goOn()
        chat.stop()
        hold.countDown(); quiet(); goOn(times = 60)
        assertFalse(model.asked.toString(), model.asked.any { "Satz C" in it.toString() || "Satz B" in it.toString() })
    }

    /** The words may still be on their way to the model when the stop comes. */
    @Test fun aStopTakesBackWordsThatAreStillOnTheirWay() = with(stage) {
        open()
        val arrived = CountDownLatch(1); val go = CountDownLatch(1)
        model.onRequest = { model.onRequest = {}; arrived.countDown(); go.await(20, TimeUnit.SECONDS) }
        model.says("Gut.")
        chat.send("Setz Brot auf die Einkaufsliste"); chat.send("Satz B"); chat.send("Satz C")
        chat.stop()
        go.countDown(); quiet(); goOn(times = 60)
        assertFalse(model.asked.toString(), model.asked.any { "Satz C" in it.toString() || "Satz B" in it.toString() })
    }

    @Test fun wordsThatWaitStandInTheirOrderBelowTheAnswerThatRuns() = with(stage) {
        open("app.open")
        model.calls(OPEN)
        starts("Öffne die Galerie", "app.open")
        chat.stop(); goOn()
        chat.send("Satz B"); chat.send("Satz C"); goOn()
        assertEquals(listOf("Öffne die Galerie", "…", "Satz B", "Satz C"), said())
        model.says("Die Galerie ist offen."); model.says("Antwort B."); model.says("Antwort C.")
        hold.countDown()
        until("all answers") { said().last() == "Iris: Antwort C." }; quiet()
        assertEquals(listOf("Öffne die Galerie", "Iris: Die Galerie ist offen.", "Satz B", "Satz C", "Iris: Antwort B.", "Iris: Antwort C."), said())
    }
}
