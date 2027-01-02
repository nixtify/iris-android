package app.iris.ui

import android.Manifest
import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.iris.history.KeptHistory
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeCalendar
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import java.time.LocalDate
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
import org.robolectric.shadows.ShadowLooper

/** Only a question that was shown may be agreed to: when the line that would have asked it is over before, it is closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentUnseenQuestionTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private val tomorrow = LocalDate.now().plusDays(1)
    private val written = Collections.synchronizedList(mutableListOf<String>())
    private lateinit var assistant: Assistant
    private val screens = ViewModelStore()

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        due.add(NOTE)
        CoreBridge.eventWriterForTests = { written += it.toString(); "1" }
        shadowOf(context).grantPermissions(Manifest.permission.WRITE_CALENDAR)
        model.connect()
        assistant = Assistant(context)
    }
    @After fun tearDown() { screens.clear(); CoreBridge.eventWriterForTests = null; model.disconnect() }

    private fun window(name: String) = HomeViewModel(SpeechInput(context), assistant, VoiceOutput(context), context, AppSettings(context)).also { screens.put(name, it) }
    private fun open() = JSONArray(CoreBridge.openConfirmations() ?: "[]").length()
    /** [step]: how far the screen's clock moves on each look. */
    private fun until(what: String, step: Long = 20, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(step, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        assertTrue(what, done())
    }
    private fun HomeViewModel.answer(text: String): String {
        send(text)
        until("an answer to $text") { lines.none { it.working } }
        return lines.last().takeIf { it.speaker == Speaker.IRIS }?.text?.ifBlank { null } ?: preview.value!!.question.action
    }
    private fun wantsTheEvent() =
        model.calls("calendar_show" to JSONObject().put("date", "$tomorrow"), "calendar_event" to JSONObject().put("title", "Friseur").put("date", "$tomorrow").put("time", "15:00"))

    /** The model looks at the calendar and then wants to write to it. The user [ends] the line while the calendar is read. */
    private fun HomeViewModel.isEndedWhileItLooks(ends: () -> Unit) {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        val before = model.asked.size
        send("Schau, ob morgen um drei frei ist, und trag den Friseur ein")
        until("the calendar is read") { reading.count == 0L }
        ends()
        goOn.countDown()
        until("the model was asked") { model.asked.size > before }
    }

    /** The yes is a sentence like any other: the model is told of no question about the appointment, and nothing is written. */
    private fun HomeViewModel.aYesMeansNothing(stillOpen: Int = 0) {
        model.says("Was meinst du?")
        assertEquals("Was meinst du?", answer("Ja, mach das"))
        assertFalse(model.messages(), "Friseur\\\\\\\"" in model.messages())
        assertEquals(emptyList<String>() to stillOpen, written to open())
    }

    @Test fun shownItIsCarriedOutWithAPlainYes() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        val chat = window("chat")
        assertEquals("calendar.event", chat.answer("Schau, ob morgen um drei frei ist, und trag den Friseur ein"))
        model.decides("yes"); model.says("Eingetragen.")
        assertEquals("Eingetragen.", chat.answer("Ja, mach das"))
        assertEquals(1, written.size)
    }

    @Test fun aLineThatWasEndedAsksNothing() {
        val chat = window("chat")
        chat.isEndedWhileItLooks { chat.pauseInteraction(); assistant.cancelOpenQuestion(chat) }
        chat.aYesMeansNothing()
    }

    @Test fun norDoesOneThatWentOutOfSight() {
        val chat = window("chat")
        chat.isEndedWhileItLooks { chat.pauseInteraction(covered = true) }
        chat.aYesMeansNothing()
    }

    /** "Ja" follows at once, while the ended line still reads the calendar. */
    @Test fun norDoesOneThatTheNextLineEnds() {
        val chat = window("chat")
        chat.isEndedWhileItLooks { model.says("Was meinst du?"); chat.send("Ja") }
        until("an answer") { !chat.lines.last().working }
        assertEquals("Was meinst du?" to 0, chat.lines.last().text to open())
        assertEquals(emptyList<String>(), written)
    }

    /** The assistant window is closed before the answer: the chat never saw what it would have asked. */
    @Test fun norDoesAWindowThatIsGone() {
        val chat = window("chat")
        window("overlay").isEndedWhileItLooks { window("overlay") }   // a new one in its place clears the old one, as Android does
        chat.aYesMeansNothing()
    }

    /** The question on screen gives way to the new one in the core, which nobody saw. The yes to the old one must not carry out the new one. */
    @Test fun theQuestionOnScreenDoesNotTurnIntoAnotherOne() {
        val chat = window("chat")
        model.calls("reminder_delete" to due.named(NOTE))
        assertEquals("reminder.delete", chat.answer("Lösch die Erinnerung mit dem Fahrradschloss"))
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        chat.send("Schau, ob morgen um drei frei ist, und trag den Friseur ein")
        until("the new question is in the core") { "calendar.event" in CoreBridge.openConfirmations().orEmpty() }
        chat.pauseInteraction()
        chat.aYesMeansNothing()
        assertEquals(listOf(NOTE), due.texts().toList())
    }

    /** Where the user ends the line, nothing of it begins any more: the question on screen stays the one that is open. */
    @Test fun aLineTheUserEndsDoesNotReplaceTheQuestionOnScreen() {
        val chat = window("chat")
        model.calls("reminder_delete" to due.named(NOTE))
        assertEquals("reminder.delete", chat.answer("Lösch die Erinnerung mit dem Fahrradschloss"))
        chat.isEndedWhileItLooks { chat.pauseInteraction() }
        chat.aYesMeansNothing(stillOpen = 1)
        assertEquals("reminder.delete", chat.preview.value?.question?.action)
        assertEquals(listOf(NOTE), due.texts().toList())
    }

    /** The answer is there, but the chat still shows the ring for a moment. */
    @Test fun aQuestionThatWasNotDrawnYetIsClosed() {
        val chat = window("chat")
        model.calls("reminder_delete" to due.named(NOTE))
        chat.send("Lösch die Erinnerung mit dem Fahrradschloss")
        // the clock stands still meanwhile, so the ring is still up however long the turn takes
        until("the question is there", step = 0) { assistant.awaitingAnswer }
        assertTrue(chat.lines.last().working)
        chat.pauseInteraction()
        assertFalse(assistant.awaitingAnswer)
        assertEquals(0, open())
    }

    /** The ended line returns when the core let go, and by then its question is closed, not only when the next line begins. */
    @Test fun nothingIsOpenOnceTheEndedLineIsOver() {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        val line = CoroutineScope(Dispatchers.Default).launch { assistant.respond("Schau, ob morgen um drei frei ist, und trag den Friseur ein") }
        until("the calendar is read") { reading.count == 0L }
        line.cancel(); goOn.countDown()
        until("the line is over") { line.isCompleted }
        assertEquals(0, open())
    }

    /** The conversations are deleted while the line still runs: what it then asks is closed, because a yes would send them once more. */
    @Test fun nothingAsksAfterTheConversationsWereDeleted() {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        FakeCalendar({ reading.countDown(); goOn.await(20, TimeUnit.SECONDS) }, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        val line = CoroutineScope(Dispatchers.Default).launch { assistant.respond("Schau, ob morgen um drei frei ist, und trag den Friseur ein") }
        until("the calendar is read") { reading.count == 0L }
        assertTrue(runBlocking { KeptHistory.of(context).deleteAll() })
        goOn.countDown()
        until("the line is over") { line.isCompleted }
        assertEquals(0, open())
    }

    /** The line ends in the moment in which the turn is over and its question is noted. */
    @Test fun aQuestionThatComesTogetherWithTheEndIsClosed() {
        FakeCalendar({}, FakeCalendar.event("Zahnarzt", tomorrow, 9, 10)).install(context)
        wantsTheEvent()
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        val line = scope.async(Dispatchers.Default, kotlinx.coroutines.CoroutineStart.LAZY) { assistant.respond("Schau, ob morgen um drei frei ist, und trag den Friseur ein") }
        var looked = false
        scope.launch { assistant.status.collect { if (it != null) looked = true else if (looked) line.cancel() } }
        line.start()
        until("the line is over") { line.isCompleted }
        assertTrue("it was looked up", looked)
        assertTrue(line.isCancelled)
        assertFalse(assistant.awaitingAnswer)
        assertEquals(0, open())
        scope.cancel()
    }

    private companion object { const val NOTE = "Zahlencode Fahrradschloss" }
}
