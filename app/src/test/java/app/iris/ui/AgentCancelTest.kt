package app.iris.ui

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.agent.host.FakeCalendar
import app.iris.capabilities.HiltTestApp
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.voice.SpeechInput
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import com.anisync.android.presentation.home.Speaker
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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

/**
 * A new question after the user ended the last one, in the chat as the app runs it. The test's thread is the main thread: were it
 * blocked by a turn, no test here could go on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentCancelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)
    private lateinit var chat: HomeViewModel

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        model.connect()
        chat = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context))
    }
    @After fun tearDown() = model.disconnect()

    /** Lets the main thread work until [done]; false when that takes longer than twenty seconds. */
    private fun until(done: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(5) }
        return done()
    }
    private fun answered() = until { chat.lines.last().let { it.speaker == Speaker.IRIS && !it.working && it.text.isNotBlank() } }
    private fun shown() = chat.lines.map { it.text }

    @Test fun aNewQuestionEndsTheHangingRequestAndGetsItsAnswer() {
        val arrived = CountDownLatch(1)
        model.hangs(arrived); model.says("Paris.")
        chat.send("Erzähl mir eine lange Geschichte über Vulkane")
        assertTrue("the first request goes out", until { arrived.count == 0L })
        // the model does not answer, and the main thread still works
        assertTrue("only the ring, no word about the server", chat.lines.last().run { working && status == null && text.isEmpty() })
        val alive = AtomicBoolean()
        Handler(Looper.getMainLooper()).post { alive.set(true) }
        assertTrue(until(alive::get))

        chat.pauseInteraction(); chat.send("Was ist die Hauptstadt von Frankreich?")
        assertTrue(shown().toString(), answered())
        assertEquals(listOf("Erzähl mir eine lange Geschichte über Vulkane", "Was ist die Hauptstadt von Frankreich?", "Paris."), shown())
        assertFalse(chat.lines.any { it.working })
        // the cancelled turn asked nothing more, and the next one does not know it
        assertEquals(2, model.asked.size)
        assertFalse(model.messages().contains("Vulkane"))
    }

    @Test fun aRunningActionIsFinishedAndItsTurnIsNotGoneOnWith() {
        val reading = CountDownLatch(1); val goOn = CountDownLatch(1)
        val finished = AtomicBoolean()
        val tomorrow = LocalDate.now().plusDays(1)
        FakeCalendar({ reading.countDown(); finished.set(goOn.await(20, TimeUnit.SECONDS)) }, FakeCalendar.event("Zahnarzt", tomorrow, 15, 16)).install(context)
        model.calls("calendar_show" to JSONObject().put("date", "$tomorrow")); model.says("Paris.")
        chat.send("Was habe ich morgen vor?")
        assertTrue(until { reading.count == 0L })
        chat.pauseInteraction(); chat.send("Was ist die Hauptstadt von Frankreich?")
        ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS)
        assertTrue("the new turn waits for the action", model.asked.size == 1 && chat.lines.last().working)
        goOn.countDown()
        assertTrue(shown().toString(), answered())
        assertTrue(finished.get())
        assertEquals("Paris.", chat.lines.last().text)
        assertEquals(2, model.asked.size)
        assertTrue(model.messages(1).contains("Frankreich"))
    }
}
