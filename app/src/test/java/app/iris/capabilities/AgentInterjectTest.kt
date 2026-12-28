package app.iris.capabilities

import android.app.Application
import app.iris.agent.AgentSettings
import app.iris.capabilities.WorkStage.Companion.BATTERY
import app.iris.capabilities.WorkStage.Companion.OPEN
import app.iris.capabilities.WorkStage.Companion.TIMER
import app.iris.local.EntryKind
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

/** What the user says while Iris works still counts in that work, through the real core. Nothing of it is lost and nothing is said twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentInterjectTest {
    private val stage = WorkStage()
    private val model get() = stage.model
    private val chat get() = stage.chat

    @After fun tearDown() = stage.close()

    @Test fun itStandsInTheChatAtOnceAndTheModelHearsItInTheSameTurn() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.draft = "Und sag es kurz"; chat.send(chat.draft)
        assertEquals("the ring goes below it", listOf("Wie voll ist der Akku?", "Und sag es kurz", "…"), said())
        assertEquals("", chat.draft)
        goOn()
        assertEquals("the lookup goes on", listOf("battery.show"), begun)
        model.says("80 Prozent.")
        hold.countDown(); quiet()
        assertEquals(listOf("Wie voll ist der Akku?", "Und sag es kurz", "Iris: 80 Prozent."), said())
        assertEquals("one turn", 2, model.asked.size)
        val messages = model.messages()
        assertTrue(messages, messages.indexOf("Akku?") in 0 until messages.indexOf("percent") && messages.indexOf("percent") < messages.indexOf("Und sag es kurz"))
        // and in this order the next turn knows it
        model.says("Gern."); chat.send("Danke"); quiet()
        val next = model.messages()
        assertTrue(next, listOf("Akku?", "Und sag es kurz", "80 Prozent.", "Danke").map(next::indexOf).let { it == it.sorted() && it.first() >= 0 })
    }

    /** What has not begun by then does not begin, because "no, wait" has to count. */
    @Test fun itHoldsBackWhatHasNotBegun() = with(stage) {
        open("app.open")
        model.calls(OPEN, TIMER)
        starts("Öffne die Galerie und stell einen Timer auf fünf Minuten", "app.open")
        chat.send("Den Timer doch nicht")
        model.says("Die Galerie ist offen.")
        hold.countDown(); quiet()
        assertEquals("Iris: Die Galerie ist offen.", said().last())
        assertEquals(0 to 0, timers())
    }

    /** She is in the middle of her answer: that stays above what the user says, and what she makes of it stands below. */
    @Test fun itStandsBetweenWhatWasWrittenAndWhatComesNow() = with(stage) {
        open()
        val pen = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        pen.write("Die Hauptstadt"); until("she writes") { said().last() == "Iris: Die Hauptstadt" }
        chat.send("Und von Spanien?")
        assertEquals(listOf("Was ist die Hauptstadt von Frankreich?", "Iris: Die Hauptstadt", "Und von Spanien?", "…"), said())
        pen.write(" ist Paris."); until("it goes on above") { said()[1] == "Iris: Die Hauptstadt ist Paris." }
        model.says("Madrid.")
        pen.done(); until("both") { said().last() == "Iris: Madrid." }; quiet()
        assertEquals(listOf("Was ist die Hauptstadt von Frankreich?", "Iris: Die Hauptstadt ist Paris.", "Und von Spanien?", "Iris: Madrid."), said())
        assertEquals(2, model.asked.size)
    }

    @Test fun severalStandInTheirOrder() = with(stage) {
        open("battery.show")
        model.calls(BATTERY)
        starts("Wie voll ist der Akku?", "battery.show")
        chat.send("Und sag es kurz"); chat.send("Auf Englisch")
        assertEquals(listOf("Wie voll ist der Akku?", "Und sag es kurz", "Auf Englisch", "…"), said())
        model.says("80 percent.")
        hold.countDown(); quiet()
        assertEquals("Iris: 80 percent.", said().last())
        val messages = model.messages()
        assertTrue(messages, messages.indexOf("Und sag es kurz") in 0 until messages.indexOf("Auf Englisch"))
        assertEquals(2, model.asked.size)
    }

    /** The model has just finished and its answer is not in the chat yet. The words are a request of their own then, once, and its answer comes first. */
    @Test fun wordsThatComeTooLateAreANormalRequestOnce() = with(stage) {
        open()
        model.says("Paris.")
        chat.send("Was ist die Hauptstadt von Frankreich?")
        until("the model was asked") { model.asked.size == 1 }
        // the main thread is busy, so the finished turn has not reached the chat
        Thread.sleep(1000)
        assertEquals("…", said().last())
        model.says("Madrid.")
        chat.send("Und von Spanien?")
        until("both answers") { said().last() == "Iris: Madrid." }; goOn(times = 60)
        assertEquals(listOf("Was ist die Hauptstadt von Frankreich?", "Iris: Paris.", "Und von Spanien?", "Iris: Madrid."), said())
        assertEquals(2, model.asked.size)
        assertEquals("once", 1, Regex("Und von Spanien").findAll(model.messages()).count())
    }

    /** The model breaks off after a sentence: the phone does not answer in its place, it would carry out what the sentence may have taken back. */
    @Test fun thePhoneDoesNotTakeOverAfterASentence() = with(stage) {
        open(); model.connect(AgentSettings.Mode.ONLY_AI)
        val pen = model.writes()
        chat.send("Setz Brot auf die Einkaufsliste")
        until("the model was asked") { model.asked.size == 1 }
        chat.send("Doch lieber nicht"); goOn()
        model.isUnreachable()
        pen.breaks(); quiet(); goOn(times = 60)
        assertEquals(emptyList<String>(), store.all(EntryKind.LIST_ITEM).map { it.title })
        assertEquals("the button sends both again", "Setz Brot auf die Einkaufsliste\nDoch lieber nicht", chat.lines.last().unanswered)
        assertEquals("nothing is sent by itself", 1, model.asked.size)
    }

    /** Nobody answered: the button sends all of it again, in one go. */
    @Test fun sendingAgainTakesAllOfIt() = with(stage) {
        open()
        val pen = model.writes()
        chat.send("Wer hat die Glühbirne erfunden und warum?")
        until("the model was asked") { model.asked.size == 1 }
        chat.send("Und wann?"); goOn()
        pen.breaks(); quiet(); goOn(times = 60)
        val line = chat.lines.last()
        assertEquals("Wer hat die Glühbirne erfunden und warum?\nUnd wann?", line.unanswered)
        assertEquals("nothing is sent by itself", 1, model.asked.size)
        model.says("Edison, 1879."); chat.sendAgain(line); quiet()
        assertEquals(listOf("Wer hat die Glühbirne erfunden und warum?", "Und wann?", "Iris: Edison, 1879."), said())
        assertTrue(model.messages().contains("Und wann?"))
    }

    /** Two lines right after each other, before the first is with the model: nothing of the first gets lost. */
    @Test fun aSecondLineRightAfterTheFirstBelongsToIt() = with(stage) {
        open()
        val arrived = CountDownLatch(1); val go = CountDownLatch(1)
        model.onRequest = { model.onRequest = {}; arrived.countDown(); go.await(20, TimeUnit.SECONDS) }
        model.says("Gut."); model.says("Gut.")
        chat.send("Setz Brot auf die Einkaufsliste"); chat.send("Und Milch")
        assertEquals(listOf("Setz Brot auf die Einkaufsliste", "Und Milch", "…"), said())
        until("the model was asked") { arrived.count == 0L }; goOn(); go.countDown(); quiet()
        val last = model.messages()
        assertTrue(last, "Brot" in last && "Und Milch" in last)
        assertFalse(chat.lines.any { it.working })
        assertNull(chat.lines.last().unanswered)
    }
}
