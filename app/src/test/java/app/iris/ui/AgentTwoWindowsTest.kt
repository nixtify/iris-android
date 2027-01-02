package app.iris.ui

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.robolectric.shadows.ShadowLooper

/** The chat and the assistant window share one assistant: a question belongs to the window it was asked in and goes with it, not with the other. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentTwoWindowsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val shelf = app.iris.notes.NoteFixtures(context)
    private val due = app.iris.agent.Due(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant
    private lateinit var chat: Window
    private lateinit var overlay: Window

    private inner class Window {
        val view = HomeViewModel(SpeechInput(context), assistant, VoiceOutput(context), context, AppSettings(context))
        private val screen = ViewModelStore().apply { put("window", view) }
        fun close() = screen.clear()

        /** Sends [text] and returns the answer, or the question in the panel when there is no answer. The test's thread is the main thread, which has to go on working meanwhile. */
        fun say(text: String): String {
            view.send(text)
            val end = System.currentTimeMillis() + 20_000
            fun answer() = view.lines.last().takeIf { it.speaker == Speaker.IRIS && !it.working }?.text?.ifBlank { null } ?: view.preview.value?.takeIf { view.lines.none { it.working } && it.question.asked }?.question?.action
            while (answer() == null && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
            assertTrue(view.lines.map { it.text }.toString(), answer() != null)
            return answer()!!
        }

        /** The tap on the microphone while Iris listens: it ends this window's voice conversation. There is no recogniser here that could listen. */
        fun micOff() {
            @Suppress("UNCHECKED_CAST")
            val listening = HomeViewModel::class.java.getDeclaredField("_listening").apply { isAccessible = true }.get(view) as MutableStateFlow<Boolean>
            listening.value = true
            view.toggleListening { }
        }
    }

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; shelf.clear()
        due.add("Zahlencode Fahrradschloss")
        model.connect()
        assistant = Assistant(context)
        chat = Window(); overlay = Window()
    }
    @After fun tearDown() { chat.close(); overlay.close(); model.disconnect() }

    private fun reminders() = due.texts().toList()

    private fun Window.isAsked() {
        model.calls("reminder_delete" to due.named("Zahlencode Fahrradschloss"))
        assertEquals("reminder.delete", say("Lösch die Erinnerung mit dem Fahrradschloss"))
    }

    @Test fun closingTheOtherWindowLeavesTheQuestion() {
        chat.isAsked()
        chat.view.pauseInteraction()
        overlay.close()
        assertTrue(assistant.awaitingAnswer)
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        assertEquals("Ist gelöscht.", chat.say("Ja, Erinnerung löschen"))
        assertTrue(reminders().isEmpty())
    }

    /** Leaving for a moment keeps the question, which is still on the screen; when the window is gone, so is the question. */
    @Test fun closingTheWindowThatAskedEndsTheQuestion() {
        overlay.isAsked()
        overlay.view.pauseInteraction()
        assertTrue(assistant.awaitingAnswer)
        overlay.close()
        assertFalse(assistant.awaitingAnswer)
        model.says("Womit?")
        assertEquals("Womit?", chat.say("Ja, Erinnerung löschen"))
        assertEquals(listOf("Zahlencode Fahrradschloss"), reminders())
    }

    @Test fun theMicrophoneOffEndsTheQuestionOfItsOwnWindowOnly() {
        chat.isAsked()
        overlay.micOff()
        assertTrue(assistant.awaitingAnswer)
        chat.micOff()
        assertFalse(assistant.awaitingAnswer)
        model.says("Womit?")
        assertEquals("Womit?", chat.say("Ja, Erinnerung löschen"))
        assertEquals(listOf("Zahlencode Fahrradschloss"), reminders())
    }

    /** Talking about something else in the other window leaves the question, and closing that one does too. */
    @Test fun anotherRequestInTheOtherWindowLeavesTheQuestion() {
        chat.isAsked()
        model.says("Paris."); overlay.say("Was ist die Hauptstadt von Frankreich?")
        overlay.close()
        model.decides("yes", "reminder.delete"); model.says("Ist gelöscht.")
        assertEquals("Ist gelöscht.", chat.say("Ja, Erinnerung löschen"))
        assertTrue(reminders().isEmpty())
    }

    /** Asked in the other window, a new question takes the place of the first; closing the first window must not take the new one along. */
    @Test fun theQuestionMovesToTheWindowThatWentOn() {
        chat.isAsked()
        overlay.isAsked()
        chat.close()
        assertTrue(assistant.awaitingAnswer)
        overlay.close()
        assertFalse(assistant.awaitingAnswer)
    }
}
