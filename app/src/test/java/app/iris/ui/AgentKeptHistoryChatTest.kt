package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.AiConsent
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.VoiceOutput
import app.iris.capabilities.HiltTestApp
import app.iris.core.CoreBridge
import app.iris.history.EarlierChat
import app.iris.history.KeptHistory
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.home.HomeViewModel
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import app.iris.voice.SpeechInput
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

/** The chat over the kept conversation: what it brings back after a restart stands beside the lines of now, not twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class AgentKeptHistoryChatTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val model = FakeModel(context)

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN)
        model.connect()
    }
    @After fun tearDown() = model.disconnect()

    private fun chat() = HomeViewModel(SpeechInput(context), Assistant(context), VoiceOutput(context), context, AppSettings(context), KeptHistory.of(context))

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(2) }
        assertTrue(what, done())
    }

    private fun HomeViewModel.say(text: String, answer: String) {
        model.says(answer)
        send(text)
        until("$text is answered") { lines.lastOrNull()?.let { it.text == answer && !it.working } == true }
    }

    private fun HomeViewModel.everything() = (earlier.lines + lines).map { it.text }

    private fun HomeViewModel.bringBack() {
        earlier.look()
        until("something earlier is offered") { earlier.canAsk }
        earlier.load()
        until("it has come") { earlier.state != EarlierChat.State.LOADING }
    }

    @Test fun afterARestartNothingStandsTwice() {
        chat().say("Sag eins", "Eins.")
        CoreBridge.reset()
        val chat = chat()
        chat.say("Sag zwei", "Zwei.")
        chat.bringBack()
        assertEquals(listOf("Sag eins", "Eins.", "Sag zwei", "Zwei."), chat.everything())
        // the same talk goes on
        assertNull(chat.lines.first().opens)
    }

    @Test fun anotherTalkBeginsUnderItsDivider() {
        chat().say("Sag eins", "Eins.")
        CoreBridge.reset()
        // another provider never gets the talk that was held with the first
        IrisCloudPreferences.setCustom(context, "https://zwei.example.org/v1", "example-model", null)
        AiConsent.give(context, CloudProviderId.CUSTOM)
        val chat = chat()
        chat.earlier.look()
        until("the first talk is found") { chat.earlier.canAsk }
        chat.say("Sag zwei", "Zwei.")
        until("the new talk is marked") { chat.lines.first().opens != null }
        assertNotNull(chat.lines.first().opens)
        chat.bringBack()
        assertEquals(listOf("Sag eins", "Eins.", "Sag zwei", "Zwei."), chat.everything())
    }

    @Test fun whatWasSaidWhileNothingWasKeptDoesNotHideWhatIsKept() {
        chat().apply { say("Sag eins", "Eins."); say("Sag zwei", "Zwei.") }
        CoreBridge.reset()
        KeptHistory.of(context).save(false)
        val chat = chat()
        chat.say("Sag drei", "Drei.")
        KeptHistory.of(context).save(true)
        chat.bringBack()
        assertEquals(listOf("Sag eins", "Eins.", "Sag zwei", "Zwei.", "Sag drei", "Drei."), chat.everything())
    }
}
