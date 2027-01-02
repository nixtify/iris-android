package app.iris.ui

import android.Manifest
import android.app.Application
import app.iris.core.CoreBridge
import app.iris.ui.ChatStage.Companion.NOTE
import app.iris.ui.preview.PanelPhase
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The ✓ and the ✕ of the panel, through the real core: they count at once, also while Iris still answers something else. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTickTest {
    private val stage = ChatStage()
    private val model get() = stage.model
    private val chat get() = stage.chat

    @Before fun setUp() = stage.open()
    @After fun tearDown() { CoreBridge.eventWriterForTests = null; stage.close() }

    @Test fun theTickCarriesItOutAndIrisSaysSo() = with(stage) {
        asksToDelete()
        assertEquals("the panel is the question, the chat has the request only", listOf("Lösch die Erinnerung mit dem Fahrradschloss"), texts)
        val answer = model.writes()
        chat.confirmQuestion(question!!.id)
        assertEquals("at once", PanelPhase.CONFIRMED, phase)
        until("it is done") { reminders().isEmpty() }
        until("the panel goes, Iris works on her answer") { panel == null && chat.lines.last().working }
        answer.write("Ist gelöscht."); answer.done(); quiet()
        assertEquals("Ist gelöscht.", texts.last())
        assertEquals(0, openInCore())
        // the next turn knows how it came to that
        model.says("Gern."); say("Danke")
        assertTrue(model.messages(), "(Mit einem Tipp bestätigt.)" in model.messages() && "Ist gelöscht." in model.messages())
    }

    /** The answer that runs goes on, the action waits for it, and a second tap does nothing. */
    @Test fun aTickDuringAnotherAnswerWaitsForItAndCountsOnce() = with(stage) {
        asksToDelete()
        val id = question!!.id
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        paris.write("Die Hauptstadt"); until("she answers") { texts.last() == "Die Hauptstadt" }
        model.says("Ist gelöscht.")
        chat.confirmQuestion(id); chat.confirmQuestion(id)
        assertEquals(PanelPhase.CONFIRMED, phase)
        goOn()
        assertEquals("not before the answer is over", listOf(NOTE), reminders())
        assertEquals(PanelPhase.CONFIRMED, phase)
        assertTrue(chat.lines.last().working)
        paris.write(" ist Paris."); paris.done()
        until("both are there") { texts.takeLast(2) == listOf("Die Hauptstadt ist Paris.", "Ist gelöscht.") }
        quiet()
        assertTrue(reminders().isEmpty()); assertNull(panel)
        assertEquals("asked for the note, for Paris, and once after the tick", 3, model.asked.size)
    }

    /** The user ends the running answer, but not what they agreed to. */
    @Test fun endingTheAnswerDoesNotEndTheTick() = with(stage) {
        asksToDelete()
        val arrived = CountDownLatch(1)
        model.hangs(arrived)
        chat.send("Was ist die Hauptstadt von Frankreich?")
        until("the model has it") { arrived.count == 0L }
        model.says("Ist gelöscht.")
        chat.confirmQuestion(question!!.id)
        chat.pauseInteraction()
        until("what came of the tick") { "Ist gelöscht." in texts && chat.lines.none { it.working } }
        assertTrue(reminders().isEmpty()); assertNull(panel)
    }

    /** What the user says next goes into the running answer, and what they agreed to is carried out after it. */
    @Test fun aNewSentenceDoesNotEndTheTick() = with(stage) {
        asksToDelete()
        val hold = busy()
        chat.confirmQuestion(question!!.id)
        chat.send("Und von Spanien?"); goOn()
        model.says("Madrid."); model.says("Ist gelöscht.")
        hold.countDown()
        until("both answers") { "Ist gelöscht." in texts && chat.lines.none { it.working } }
        assertEquals(listOf("Und von Spanien?", "Madrid.", "Ist gelöscht."), texts.takeLast(3))
        assertTrue("what she had written by then stays", chat.lines.any { "Paris." in it.said })
        assertTrue(reminders().isEmpty()); assertNull(panel)
    }

    /**
     * "Ja" is said into the work, and then comes the tick for the note. The model wants to enter an appointment, which nobody had seen when
     * the "ja" was said: it is asked about, and the "ja" does not mean it.
     */
    @Test fun aSentenceSaidBeforeAQuestionCannotAgreeToIt() = with(stage) {
        val entered = calendar()
        asksToDelete()
        val hold = busy()
        chat.send("Ja, mach das"); goOn()
        chat.confirmQuestion(question!!.id); goOn()
        model.calls(APPOINTMENT); model.says("Ist gelöscht.")
        hold.countDown()
        until("what came of the tick") { "Ist gelöscht." == texts.last() && chat.lines.none { it.working } }
        assertTrue("the note was agreed to", reminders().isEmpty())
        assertEquals("the appointment was not", emptyList<String>(), entered)
        assertEquals("it is asked about where the user sees it", "calendar.event" to 1, question?.action to openInCore())
    }

    /** The window closes while the tick still waits for its turn. Nobody hears what comes of it, so the model asks nothing that another window could agree to. */
    @Test fun aWindowThatClosesBehindItsTickLeavesNothingToAgreeTo() = with(stage) {
        val entered = calendar()
        val overlay = window("overlay")
        asksToDelete()
        val hold = busy()
        chat.confirmQuestion(question!!.id); goOn()
        window("chat") // in its place, which clears the old one
        goOn()
        model.says("Was meinst du?")
        overlay.send("Ja, mach das"); goOn()
        hold.countDown()
        until("the answer") { overlay.lines.none { it.working } }
        assertEquals("Was meinst du?", overlay.lines.last().text)
        assertTrue("it was agreed to", reminders().isEmpty())
        assertEquals(emptyList<String>() to 0, entered to openInCore())
    }

    /** The appointments that are entered. */
    private fun calendar(): List<String> = mutableListOf<String>().also { entered ->
        CoreBridge.eventWriterForTests = { entered += it.toString(); "1" }
        shadowOf(stage.context).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    }

    /** Iris is asked something and the model does not answer before the latch opens. */
    private fun busy(): CountDownLatch = CountDownLatch(1).also { hold ->
        val arrived = CountDownLatch(1)
        model.onRequest = { model.onRequest = {}; arrived.countDown(); hold.await(20, TimeUnit.SECONDS) }
        model.says("Paris.")
        chat.send("Was ist die Hauptstadt von Frankreich?")
        stage.until("the model has it") { arrived.count == 0L }
    }

    @Test fun theCrossClosesItWithoutAWord() = with(stage) {
        asksToDelete()
        val asked = model.asked.size
        chat.cancelQuestion(question!!.id)
        assertNull(panel)
        until("the core knows") { openInCore() == 0 }
        assertEquals(listOf(NOTE) to asked, reminders() to model.asked.size)
        assertFalse(assistant.awaitingAnswer)
    }

    @Test fun theCrossCountsDuringAnotherAnswerWhichGoesOn() = with(stage) {
        asksToDelete()
        val paris = model.writes()
        chat.send("Was ist die Hauptstadt von Frankreich?")
        paris.write("Die Hauptstadt"); until("she answers") { texts.last() == "Die Hauptstadt" }
        val id = question!!.id
        chat.cancelQuestion(id)
        assertNull(panel)
        chat.confirmQuestion(id)
        paris.write(" ist Paris."); paris.done(); quiet()
        assertEquals("Die Hauptstadt ist Paris.", texts.last())
        assertEquals(listOf(NOTE) to 0, reminders() to openInCore())
    }

    /** The sentence has done it already, and the panel stands there only until Iris has said so. The tick on it is no error and does nothing more. */
    @Test fun aTickForWhatIsDoneAlreadyGoesWithoutAWord() = with(stage) {
        asksToDelete()
        model.decides("yes", "reminder.delete")
        val answer = model.writes()
        chat.send("Ja, Erinnerung löschen")
        until("it is done") { reminders().isEmpty() }
        chat.confirmQuestion(question!!.id)
        assertEquals(PanelPhase.CONFIRMED, phase)
        answer.write("Ist gelöscht."); answer.done()
        until("the panel goes") { panel == null }
        quiet(); goOn()
        assertEquals(listOf("Ja, Erinnerung löschen", "Ist gelöscht."), texts.takeLast(2))
    }

    /** The tick comes while the model still reads the sentence that says the same: it happens once. */
    @Test fun aTickAndASentenceTogetherCountOnce() = with(stage) {
        asksToDelete()
        val goOn = CountDownLatch(1); val arrived = CountDownLatch(1)
        model.onRequest = { model.onRequest = {}; arrived.countDown(); goOn.await() }
        model.decides("yes", "reminder.delete"); model.says("Mache ich."); model.says("Ist gelöscht.")
        chat.send("Ja, Erinnerung löschen")
        until("the model has it") { arrived.count == 0L }
        chat.confirmQuestion(question!!.id)
        goOn.countDown()
        // nothing works for a moment between the end of the sentence's answer and the line about the tick
        until("the panel goes and both are told") { panel == null && texts.last() == "Ist gelöscht." }
        quiet(); goOn()
        assertEquals(listOf("Ja, Erinnerung löschen", "Mache ich.", "Ist gelöscht."), texts.takeLast(3))
        assertTrue(reminders().isEmpty())
        val done = model.asked.last().getJSONArray("messages").toString()
        assertEquals("one deletion was reported", 1, Regex("\\\\\"ok\\\\\":true").findAll(done).count())
    }

    /** Ten minutes are over. Nothing is done, and the panel says why until it is closed or something new is said. */
    @Test fun aTickThatComesTooLateDoesNothingAndSaysSo() = with(stage) {
        for (ends in listOf({ chat.cancelQuestion(question!!.id) }, { model.says("Gern."); say("Danke") })) {
            asksToDelete()
            elevenMinutesPass()
            val lines = texts
            chat.confirmQuestion(question!!.id)
            until("the panel says why") { phase == PanelPhase.EXPIRED }
            goOn()
            assertEquals("the chat says nothing", lines, texts)
            assertEquals(listOf(NOTE), reminders())
            chat.lookAgain()
            assertEquals("coming back does not take the reason away", PanelPhase.EXPIRED, phase)
            chat.confirmQuestion(question!!.id)
            assertEquals("a tick has no effect any more", PanelPhase.EXPIRED, phase)
            ends()
            assertNull(panel)
        }
    }

    @Test fun whatLapsedWhileTheAppWasAwayIsGone() = with(stage) {
        asksToDelete()
        chat.pauseInteraction(covered = true); chat.lookAgain()
        assertEquals("a moment away changes nothing", PanelPhase.ASKED, phase)
        elevenMinutesPass()
        chat.lookAgain(); goOn()
        assertNull(panel)
    }

    /** Whoever comes back after a restart finds no question, and a tick for the old one does nothing. */
    @Test fun afterARestartNothingIsOpen() = with(stage) {
        asksToDelete()
        val id = question!!.id
        CoreBridge.reset()
        chat.lookAgain(); goOn()
        assertNull(panel)
        val fresh = window("chat")
        assertNull(fresh.preview.value)
        fresh.confirmQuestion(id); goOn()
        assertEquals(listOf(NOTE), reminders())
    }

    /** The core was lost between the question and the tick. */
    @Test fun aTickForALostQuestionGoesWithoutAWord() = with(stage) {
        asksToDelete()
        CoreBridge.reset()
        val lines = texts
        chat.confirmQuestion(question!!.id)
        until("the panel goes") { panel == null }
        goOn()
        assertEquals(lines to listOf(NOTE), texts to reminders())
    }

    /** The action is done, only the model is gone: Iris says that, and does not offer to do it again. */
    @Test fun aTickWithoutTheModelStillCounts() = with(stage) {
        asksToDelete()
        model.isUnreachable()
        chat.confirmQuestion(question!!.id)
        until("an answer") { panel == null && chat.lines.none { it.working } && texts.size == 2 }
        assertTrue(reminders().isEmpty())
        assertNull(chat.lines.last().unanswered)
    }

    /** A window that is closed takes its question along, but not what was agreed to in it. */
    @Test fun closingTheWindowAfterTheTickStillCarriesItOut() = with(stage) {
        asksToDelete()
        model.says("Ist gelöscht.")
        chat.confirmQuestion(question!!.id)
        window("chat") // in its place, which clears the old one
        until("it is done") { reminders().isEmpty() }
    }

    private companion object {
        val APPOINTMENT = "calendar_event" to JSONObject().put("title", "Friseur").put("date", "${LocalDate.now().plusDays(1)}").put("time", "15:00")
    }
}
